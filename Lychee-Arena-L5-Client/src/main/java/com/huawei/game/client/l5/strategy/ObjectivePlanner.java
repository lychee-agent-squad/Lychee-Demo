package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

import java.util.List;
import java.util.Map;

class ObjectivePlanner {
    private static final int UNREACHABLE = Integer.MAX_VALUE / 4;
    private final RouteEvaluator routeEvaluator;

    ObjectivePlanner(RouteEvaluator routeEvaluator) {
        this.routeEvaluator = routeEvaluator;
    }

    String chooseTarget(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                        WindowObjectiveMemory windowMemory) {
        if (self.isVerified()
                && (self.getTaskScore() >= taskScoreTarget(config)
                || snapshot.getRound() >= config.hardDeliveryClosureRound)) {
            return config.terminalNodeId;
        }
        if (!self.isVerified() && shouldForceDeliveryTarget(snapshot, self, config)) {
            return config.gateNodeId;
        }
        String fallback = self.isVerified() ? config.terminalNodeId : config.gateNodeId;
        int directCost = routeEvaluator.weightedCost(snapshot, self.getCurrentNodeId(), fallback, true, true, config);
        if (directCost >= UNREACHABLE) {
            directCost = routeEvaluator.weightedCost(snapshot, self.getCurrentNodeId(), fallback, false, false, config);
        }

        Candidate taskTarget = bestTaskTarget(snapshot, self, config, directCost, fallback, windowMemory);
        if (self.getTaskScore() <= 0 && taskTarget != null) {
            return taskTarget.nodeId;
        }
        Candidate best = new Candidate(fallback, 0);
        best = better(best, taskTarget);
        best = better(best, bestResourceTarget(snapshot, self, config, directCost, fallback, windowMemory));
        return best.nodeId;
    }

    private boolean shouldForceDeliveryTarget(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        return self.getTaskScore() >= taskScoreTarget(config)
                || snapshot.getRound() >= config.hardDeliveryClosureRound
                || snapshot.getRound() >= config.latestTaskRound;
    }

    String chooseScoreTaskTarget(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                 WindowObjectiveMemory windowMemory) {
        Candidate candidate = bestScoreMilestoneTaskTarget(snapshot, self, config, windowMemory);
        return candidate == null ? null : candidate.nodeId;
    }

    private Candidate bestTaskTarget(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                     int directCost, String fallback, WindowObjectiveMemory windowMemory) {
        if (snapshot.isRushPhase()) {
            return null;
        }
        Candidate best = null;
        for (JSONObject task : snapshot.getTasks()) {
            if (!taskIsOpenForSelf(task, self)) {
                continue;
            }
            if (windowMemory != null && windowMemory.shouldAvoidTask(task.getString("taskId"))) {
                continue;
            }
            if (shouldSkipNonPreferredRouteBucket(snapshot, self, config, windowMemory, task)) {
                continue;
            }
            String nodeId = task.getString("nodeId");
            if (nodeId == null || nodeId.equals(self.getCurrentNodeId())) {
                continue;
            }
            if (isBacktrackingTask(snapshot, self, nodeId, fallback, config)) {
                continue;
            }
            int toObjective = routeEvaluator.weightedCost(snapshot, self.getCurrentNodeId(), nodeId, true, true, config);
            int objectiveToGate = routeEvaluator.weightedCost(snapshot, nodeId, fallback, true, true, config);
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
                    - detour * Math.max(0, config.objectiveDetourPenalty)
                    - opponentRacePenalty(snapshot, self, task, nodeId, toObjective, config);
            best = better(best, positive(nodeId, value));
        }
        return best;
    }

    private Candidate bestScoreMilestoneTaskTarget(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                                   WindowObjectiveMemory windowMemory) {
        if (snapshot.isRushPhase() || self.isVerified()) {
            return null;
        }
        String fallback = config.gateNodeId;
        int directCost = routeEvaluator.weightedCost(snapshot, self.getCurrentNodeId(), fallback, true, true, config);
        if (directCost >= UNREACHABLE) {
            directCost = routeEvaluator.weightedCost(snapshot, self.getCurrentNodeId(), fallback, false, false, config);
        }
        Candidate best = null;
        for (JSONObject task : snapshot.getTasks()) {
            if (!taskIsOpenForSelf(task, self)) {
                continue;
            }
            if (windowMemory != null && windowMemory.shouldAvoidTask(task.getString("taskId"))) {
                continue;
            }
            if (shouldSkipNonPreferredRouteBucket(snapshot, self, config, windowMemory, task)) {
                continue;
            }
            String nodeId = task.getString("nodeId");
            if (nodeId == null || nodeId.equals(self.getCurrentNodeId())) {
                continue;
            }
            if (isBacktrackingTask(snapshot, self, nodeId, fallback, config)) {
                continue;
            }
            int toObjective = routeEvaluator.weightedCost(snapshot, self.getCurrentNodeId(), nodeId, true, true, config);
            int objectiveToGate = routeEvaluator.weightedCost(snapshot, nodeId, fallback, true, true, config);
            if (toObjective >= UNREACHABLE || objectiveToGate >= UNREACHABLE) {
                continue;
            }
            if (willExpireBeforeCompletion(snapshot, task, toObjective, config)) {
                continue;
            }
            int detour = directCost >= UNREACHABLE
                    ? toObjective + objectiveToGate
                    : Math.max(0, toObjective + objectiveToGate - directCost);
            int milestoneBonus = self.getTaskScore() + task.getIntValue("score") >= taskScoreTarget(config)
                    ? config.taskScoreWeight * 8
                    : 0;
            int value = task.getIntValue("score") * Math.max(1, config.taskScoreWeight)
                    + milestoneBonus
                    + routeBucketBias(task, self, config)
                    - detour * Math.max(0, config.objectiveDetourPenalty)
                    - Math.max(0, toObjective)
                    - opponentRacePenalty(snapshot, self, task, nodeId, toObjective, config);
            best = better(best, positive(nodeId, value));
        }
        return best;
    }

    private int opponentRacePenalty(GameSnapshot snapshot, PlayerState self, JSONObject task,
                                    String taskNodeId, int selfCost, L5StrategyConfig config) {
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null
                || self == null
                || task == null
                || taskNodeId == null
                || self.getTaskScore() < 30
                || opponent.isDelivered()
                || opponent.isRetired()
                || task.getIntValue("ownerPlayerId") != 0) {
            return 0;
        }
        int opponentCost = opponentCostToTask(snapshot, opponent, taskNodeId, config);
        if (opponentCost >= UNREACHABLE) {
            return 0;
        }
        if (hasMainlineRaceSpeedAdvantage(snapshot, self, taskNodeId)) {
            return 0;
        }
        int raceGap = selfCost - opponentCost;
        if (raceGap > 0) {
            return raceGap * Math.max(2, config.objectiveDetourPenalty + 1)
                    + task.getIntValue("score") * Math.max(1, config.taskScoreWeight) / 3;
        }
        if (raceGap == 0 && isMainLineContestNode(taskNodeId)) {
            return task.getIntValue("score") * Math.max(1, config.taskScoreWeight) / 4;
        }
        return 0;
    }

    private boolean hasMainlineRaceSpeedAdvantage(GameSnapshot snapshot, PlayerState self, String taskNodeId) {
        if (!"S09".equals(self.getCurrentNodeId()) || !"S11".equals(taskNodeId)) {
            return false;
        }
        if (self.hasResource("FAST_HORSE")
                || self.hasResource("SHORT_HORSE")
                || self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED")) {
            return true;
        }
        JSONObject node = snapshot.node(self.getCurrentNodeId());
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        return stock != null && stock.getIntValue("FAST_HORSE") > 0;
    }

    private int opponentCostToTask(GameSnapshot snapshot, PlayerState opponent,
                                   String taskNodeId, L5StrategyConfig config) {
        int currentCost = routeEvaluator.weightedCost(snapshot, opponent.getCurrentNodeId(), taskNodeId,
                true, true, config);
        String nextNodeId = opponent.getNextNodeId();
        if (nextNodeId == null || nextNodeId.trim().isEmpty()) {
            return currentCost;
        }
        int nextCost = routeEvaluator.weightedCost(snapshot, nextNodeId, taskNodeId, true, true, config);
        return Math.min(currentCost, nextCost);
    }

    private boolean isMainLineContestNode(String nodeId) {
        int rank = mainLineRank(nodeId);
        return rank >= mainLineRank("S07") && rank <= mainLineRank("S13");
    }

    private boolean isBacktrackingTask(GameSnapshot snapshot, PlayerState self, String taskNodeId,
                                       String fallback, L5StrategyConfig config) {
        String currentNodeId = self == null ? null : self.getCurrentNodeId();
        if (currentNodeId == null
                || taskNodeId == null
                || currentNodeId.equals(taskNodeId)) {
            return false;
        }
        if (isBehindMainLine(currentNodeId, taskNodeId) && mainLineRank(currentNodeId) >= mainLineRank("S10")) {
            return true;
        }
        if (self.getTaskScore() >= 50 && isBehindMainLine(currentNodeId, taskNodeId)) {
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

    private Candidate bestResourceTarget(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                         int directCost, String fallback, WindowObjectiveMemory windowMemory) {
        Candidate best = null;
        for (Map.Entry<String, JSONObject> entry : snapshot.getNodes().entrySet()) {
            String nodeId = entry.getKey();
            if (nodeId == null || nodeId.equals(self.getCurrentNodeId()) || config.terminalNodeId.equals(nodeId)) {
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
            int toObjective = routeEvaluator.weightedCost(snapshot, self.getCurrentNodeId(), nodeId, true, true, config);
            int objectiveToGate = routeEvaluator.weightedCost(snapshot, nodeId, fallback, true, true, config);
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

    private int bestResourceValue(JSONObject stock, PlayerState self, L5StrategyConfig config,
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

    private boolean alreadyHasExclusiveResource(PlayerState self, String resourceType) {
        return self.hasResource(resourceType)
                && ("FAST_HORSE".equals(resourceType)
                || "SHORT_HORSE".equals(resourceType)
                || "ICE_BOX".equals(resourceType));
    }

    private boolean willExpireBeforeCompletion(GameSnapshot snapshot, JSONObject task, int travelCost,
                                               L5StrategyConfig config) {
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

    private boolean isDirectClaimTask(JSONObject task) {
        String processType = task == null ? null : task.getString("processType");
        if (processType == null || processType.trim().isEmpty()) {
            return true;
        }
        return !"RUSH_VERIFY_GATE".equals(processType)
                && !"DELIVER_FRESHNESS_CHECK".equals(processType);
    }

    private boolean isActionableObjectiveTask(JSONObject task) {
        return isDirectClaimTask(task);
    }

    private boolean shouldSkipNonPreferredRouteBucket(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                                      WindowObjectiveMemory windowMemory, JSONObject task) {
        if (!shouldPreferRouteBucket(self, config) || isPreferredRouteBucket(task, config)) {
            return false;
        }
        for (JSONObject candidate : snapshot.getTasks()) {
            if (taskIsOpenForSelf(candidate, self)
                    && (windowMemory == null || !windowMemory.shouldAvoidTask(candidate.getString("taskId")))
                    && isPreferredRouteBucket(candidate, config)) {
                return true;
            }
        }
        return false;
    }

    private int routeBucketBias(JSONObject task, PlayerState self, L5StrategyConfig config) {
        return shouldPreferRouteBucket(self, config) && isPreferredRouteBucket(task, config)
                ? Math.max(0, config.preferredRouteBucketBonus)
                : 0;
    }

    private boolean shouldPreferRouteBucket(PlayerState self, L5StrategyConfig config) {
        return config.preferredTaskRouteBuckets != null
                && !config.preferredTaskRouteBuckets.isEmpty()
                && self.getTaskScore() < config.preferredRouteTaskScoreThreshold;
    }

    private int taskScoreTarget(L5StrategyConfig config) {
        return Math.max(config.minTaskScoreBeforeDeliveryClosure, config.targetTaskScoreBeforeDelivery);
    }

    private boolean isPreferredRouteBucket(JSONObject task, L5StrategyConfig config) {
        String routeBucket = task == null ? null : task.getString("routeBucket");
        if (routeBucket == null || routeBucket.trim().isEmpty() || config.preferredTaskRouteBuckets == null) {
            return false;
        }
        for (String preferred : config.preferredTaskRouteBuckets) {
            if (routeBucket.equalsIgnoreCase(preferred)) {
                return true;
            }
        }
        return false;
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

    private static class Candidate {
        private final String nodeId;
        private final int score;

        private Candidate(String nodeId, int score) {
            this.nodeId = nodeId;
            this.score = score;
        }
    }
}
