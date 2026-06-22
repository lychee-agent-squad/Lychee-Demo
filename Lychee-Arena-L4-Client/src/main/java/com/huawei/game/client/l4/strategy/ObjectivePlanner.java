package com.huawei.game.client.l4.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l4.config.L4StrategyConfig;
import com.huawei.game.client.l4.model.GameSnapshot;
import com.huawei.game.client.l4.model.PlayerState;

import java.util.List;
import java.util.Map;

class ObjectivePlanner {
    private static final int UNREACHABLE = Integer.MAX_VALUE / 4;
    private final RouteEvaluator routeEvaluator;

    ObjectivePlanner(RouteEvaluator routeEvaluator) {
        this.routeEvaluator = routeEvaluator;
    }

    String chooseTarget(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                        WindowObjectiveMemory windowMemory) {
        if (self.isVerified()) {
            return config.terminalNodeId;
        }
        if (shouldForceDeliveryTarget(snapshot, self, config)) {
            return config.gateNodeId;
        }
        String fallback = config.gateNodeId;
        int directCost = reachableCost(snapshot, self.getCurrentNodeId(), fallback, config);
        Candidate best = new Candidate(fallback, 0);
        best = better(best, bestTaskTarget(snapshot, self, config, directCost, fallback, windowMemory));
        best = better(best, bestResourceTarget(snapshot, self, config, directCost, fallback, windowMemory));
        return best.nodeId;
    }

    private boolean shouldForceDeliveryTarget(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config) {
        return self.getTaskScore() >= taskScoreTarget(config)
                || snapshot.getRound() >= config.hardDeliveryClosureRound
                || snapshot.getRound() >= config.latestTaskRound;
    }

    String chooseScoreTaskTarget(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                                 WindowObjectiveMemory windowMemory) {
        Candidate candidate = bestScoreMilestoneTaskTarget(snapshot, self, config, windowMemory);
        return candidate == null ? null : candidate.nodeId;
    }

    private Candidate bestTaskTarget(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                                     int directCost, String fallback, WindowObjectiveMemory windowMemory) {
        if (snapshot.isRushPhase()) {
            return null;
        }
        Candidate best = null;
        for (JSONObject task : snapshot.getTasks()) {
            if (!taskIsOpenForSelf(task, self) || isWindowMemoryAvoided(windowMemory, task)) {
                continue;
            }
            if (shouldSkipNonPreferredRouteBucket(snapshot, self, config, windowMemory, task)) {
                continue;
            }
            String nodeId = task.getString("nodeId");
            if (!hasText(nodeId) || nodeId.equals(self.getCurrentNodeId())) {
                continue;
            }
            if (isBacktrackingTask(snapshot, self, nodeId, fallback, config)) {
                continue;
            }
            int toObjective = reachableCost(snapshot, self.getCurrentNodeId(), nodeId, config);
            int objectiveToGate = reachableCost(snapshot, nodeId, fallback, config);
            if (toObjective >= UNREACHABLE || objectiveToGate >= UNREACHABLE || directCost >= UNREACHABLE) {
                continue;
            }
            if (willExpireBeforeCompletion(snapshot, task, toObjective, config)) {
                continue;
            }
            int detour = Math.max(0, toObjective + objectiveToGate - directCost);
            if (detour > config.maxObjectiveDetourCost) {
                continue;
            }
            int value = task.getIntValue("score") * Math.max(1, config.taskScoreWeight)
                    + routeBucketBias(task, self, config)
                    - detour * Math.max(0, config.objectiveDetourPenalty);
            best = better(best, positive(nodeId, value));
        }
        return best;
    }

    private Candidate bestScoreMilestoneTaskTarget(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                                                   WindowObjectiveMemory windowMemory) {
        if (snapshot.isRushPhase() || self.isVerified()
                || self.getTaskScore() >= taskScoreTarget(config)
                || snapshot.getRound() >= config.hardDeliveryClosureRound) {
            return null;
        }
        String fallback = config.gateNodeId;
        int directCost = reachableCost(snapshot, self.getCurrentNodeId(), fallback, config);
        Candidate best = null;
        for (JSONObject task : snapshot.getTasks()) {
            if (!taskIsOpenForSelf(task, self) || isWindowMemoryAvoided(windowMemory, task)) {
                continue;
            }
            if (shouldSkipNonPreferredRouteBucket(snapshot, self, config, windowMemory, task)) {
                continue;
            }
            String nodeId = task.getString("nodeId");
            if (!hasText(nodeId) || nodeId.equals(self.getCurrentNodeId())) {
                continue;
            }
            if (isBacktrackingTask(snapshot, self, nodeId, fallback, config)) {
                continue;
            }
            int toObjective = reachableCost(snapshot, self.getCurrentNodeId(), nodeId, config);
            int objectiveToGate = reachableCost(snapshot, nodeId, fallback, config);
            if (toObjective >= UNREACHABLE || objectiveToGate >= UNREACHABLE) {
                continue;
            }
            if (willExpireBeforeCompletion(snapshot, task, toObjective, config)) {
                continue;
            }
            int detour = directCost >= UNREACHABLE
                    ? toObjective + objectiveToGate
                    : Math.max(0, toObjective + objectiveToGate - directCost);
            int milestoneBonus = self.getTaskScore() + task.getIntValue("score")
                    >= taskScoreTarget(config) ? config.taskScoreWeight * 8 : 0;
            int value = task.getIntValue("score") * Math.max(1, config.taskScoreWeight)
                    + milestoneBonus
                    + routeBucketBias(task, self, config)
                    - detour * Math.max(0, config.objectiveDetourPenalty)
                    - Math.max(0, toObjective);
            best = better(best, positive(nodeId, value));
        }
        return best;
    }

    private Candidate bestResourceTarget(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                                         int directCost, String fallback, WindowObjectiveMemory windowMemory) {
        Candidate best = null;
        for (Map.Entry<String, JSONObject> entry : snapshot.getNodes().entrySet()) {
            String nodeId = entry.getKey();
            if (!hasText(nodeId) || nodeId.equals(self.getCurrentNodeId()) || config.terminalNodeId.equals(nodeId)) {
                continue;
            }
            JSONObject stock = entry.getValue().getJSONObject("resourceStock");
            if (stock == null || stock.isEmpty()) {
                continue;
            }
            int resourceValue = bestResourceValue(stock, self, config, nodeId, windowMemory);
            if (resourceValue <= 0) {
                continue;
            }
            int toObjective = reachableCost(snapshot, self.getCurrentNodeId(), nodeId, config);
            int objectiveToGate = reachableCost(snapshot, nodeId, fallback, config);
            if (toObjective >= UNREACHABLE || objectiveToGate >= UNREACHABLE || directCost >= UNREACHABLE) {
                continue;
            }
            int detour = Math.max(0, toObjective + objectiveToGate - directCost);
            if (detour > config.maxObjectiveDetourCost) {
                continue;
            }
            int value = resourceValue - detour * Math.max(0, config.objectiveDetourPenalty);
            best = better(best, positive(nodeId, value));
        }
        return best;
    }

    private int bestResourceValue(JSONObject stock, PlayerState self, L4StrategyConfig config,
                                  String nodeId, WindowObjectiveMemory windowMemory) {
        int best = 0;
        for (String resourceType : config.resourcePriority) {
            if (stock.getIntValue(resourceType) <= 0 || alreadyHasExclusiveResource(self, resourceType)) {
                continue;
            }
            if (windowMemory != null && windowMemory.shouldAvoidResource(nodeId, resourceType)) {
                continue;
            }
            best = Math.max(best, config.resourceValue.getOrDefault(resourceType, 0));
        }
        return best;
    }

    private int reachableCost(GameSnapshot snapshot, String fromNodeId, String targetNodeId, L4StrategyConfig config) {
        int cost = routeEvaluator.weightedCost(snapshot, fromNodeId, targetNodeId, true, true, config);
        return cost >= UNREACHABLE
                ? routeEvaluator.weightedCost(snapshot, fromNodeId, targetNodeId, false, false, config)
                : cost;
    }

    private boolean isBacktrackingTask(GameSnapshot snapshot, PlayerState self, String taskNodeId,
                                       String fallback, L4StrategyConfig config) {
        String currentNodeId = self == null ? null : self.getCurrentNodeId();
        if (!hasText(currentNodeId) || !hasText(taskNodeId) || currentNodeId.equals(taskNodeId)) {
            return false;
        }
        if (isBehindMainLine(currentNodeId, taskNodeId)) {
            return true;
        }
        if (snapshot.getRound() < Math.max(0, config.rushMinRound - 30)) {
            return false;
        }
        List<String> path = routeEvaluator.weightedPath(snapshot, taskNodeId, fallback, true, true, config);
        if (path.isEmpty()) {
            path = routeEvaluator.weightedPath(snapshot, taskNodeId, fallback, true, false, config);
        }
        return path.contains(currentNodeId);
    }

    private boolean isBehindMainLine(String currentNodeId, String taskNodeId) {
        int currentRank = mainLineRank(currentNodeId);
        int taskRank = mainLineRank(taskNodeId);
        return currentRank >= mainLineRank("S07") && taskRank >= 0 && taskRank < currentRank;
    }

    private int mainLineRank(String nodeId) {
        if ("S01".equals(nodeId)) {
            return 0;
        }
        if ("S02".equals(nodeId)) {
            return 1;
        }
        if ("S03".equals(nodeId)) {
            return 2;
        }
        if ("S04".equals(nodeId) || "S05".equals(nodeId)) {
            return 3;
        }
        if ("S07".equals(nodeId)) {
            return 4;
        }
        if ("S09".equals(nodeId)) {
            return 5;
        }
        if ("S10".equals(nodeId)) {
            return 6;
        }
        if ("S11".equals(nodeId)) {
            return 7;
        }
        if ("S12".equals(nodeId)) {
            return 8;
        }
        if ("S13".equals(nodeId)) {
            return 9;
        }
        if ("S14".equals(nodeId)) {
            return 10;
        }
        if ("S15".equals(nodeId)) {
            return 11;
        }
        return -1;
    }

    private boolean willExpireBeforeCompletion(GameSnapshot snapshot, JSONObject task, int travelCost,
                                               L4StrategyConfig config) {
        int expireRound = task.getIntValue("expireRound");
        if (expireRound <= 0) {
            return false;
        }
        int estimatedActionRound = snapshot.getRound() + Math.max(1, travelCost) + taskActionRounds(task);
        return estimatedActionRound + Math.max(0, config.taskExpireSafetyRounds) >= expireRound;
    }

    private int taskActionRounds(JSONObject task) {
        int configured = task == null ? 0 : Math.max(task.getIntValue("processRound"),
                Math.max(task.getIntValue("processRounds"), task.getIntValue("durationRounds")));
        return Math.max(1, configured);
    }

    private boolean taskIsOpenForSelf(JSONObject task, PlayerState self) {
        return task != null
                && (!task.containsKey("active") || task.getBooleanValue("active"))
                && !task.getBooleanValue("completed")
                && !task.getBooleanValue("failed")
                && (task.getIntValue("ownerPlayerId") == 0
                || task.getIntValue("ownerPlayerId") == self.getPlayerId())
                && (task.getDoubleValue("requiredFreshness") <= 0.0D
                || self.getFreshness() >= task.getDoubleValue("requiredFreshness"))
                && isActionableObjectiveTask(task);
    }

    private boolean isActionableObjectiveTask(JSONObject task) {
        String processType = task == null ? null : task.getString("processType");
        return processType == null || processType.trim().isEmpty()
                || (!"RUSH_VERIFY_GATE".equals(processType)
                && !"DELIVER_FRESHNESS_CHECK".equals(processType));
    }

    private boolean isWindowMemoryAvoided(WindowObjectiveMemory windowMemory, JSONObject task) {
        return windowMemory != null && windowMemory.shouldAvoidTask(task.getString("taskId"));
    }

    private boolean shouldSkipNonPreferredRouteBucket(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                                                      WindowObjectiveMemory windowMemory, JSONObject task) {
        if (!shouldPreferRouteBucket(self, config) || isPreferredRouteBucket(task, config)) {
            return false;
        }
        for (JSONObject candidate : snapshot.getTasks()) {
            if (taskIsOpenForSelf(candidate, self)
                    && !isWindowMemoryAvoided(windowMemory, candidate)
                    && isPreferredRouteBucket(candidate, config)) {
                return true;
            }
        }
        return false;
    }

    private int routeBucketBias(JSONObject task, PlayerState self, L4StrategyConfig config) {
        return shouldPreferRouteBucket(self, config) && isPreferredRouteBucket(task, config)
                ? Math.max(0, config.preferredRouteBucketBonus)
                : 0;
    }

    private boolean shouldPreferRouteBucket(PlayerState self, L4StrategyConfig config) {
        return config.preferredTaskRouteBuckets != null
                && !config.preferredTaskRouteBuckets.isEmpty()
                && self.getTaskScore() < config.preferredRouteTaskScoreThreshold;
    }

    private int taskScoreTarget(L4StrategyConfig config) {
        return Math.max(config.minTaskScoreBeforeDeliveryClosure, config.targetTaskScoreBeforeDelivery);
    }

    private boolean isPreferredRouteBucket(JSONObject task, L4StrategyConfig config) {
        String routeBucket = task == null ? null : task.getString("routeBucket");
        if (!hasText(routeBucket) || config.preferredTaskRouteBuckets == null) {
            return false;
        }
        for (String preferred : config.preferredTaskRouteBuckets) {
            if (routeBucket.equalsIgnoreCase(preferred)) {
                return true;
            }
        }
        return false;
    }

    private boolean alreadyHasExclusiveResource(PlayerState self, String resourceType) {
        return self.hasResource(resourceType)
                && ("FAST_HORSE".equals(resourceType)
                || "SHORT_HORSE".equals(resourceType)
                || "ICE_BOX".equals(resourceType));
    }

    private Candidate positive(String nodeId, int score) {
        return score > 0 ? new Candidate(nodeId, score) : null;
    }

    private Candidate better(Candidate current, Candidate candidate) {
        if (candidate == null) {
            return current;
        }
        if (current == null || candidate.score > current.score) {
            return candidate;
        }
        return current;
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static class Candidate {
        private final String nodeId;
        private final int score;

        private Candidate(String nodeId, int score) {
            this.nodeId = nodeId;
            this.score = score;
        }
    }
}
