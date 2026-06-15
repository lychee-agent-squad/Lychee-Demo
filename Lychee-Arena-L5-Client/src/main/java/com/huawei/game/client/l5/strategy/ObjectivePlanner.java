package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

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
                && (self.getTaskScore() >= config.minTaskScoreBeforeDeliveryClosure
                || snapshot.getRound() >= config.hardDeliveryClosureRound)) {
            return config.terminalNodeId;
        }
        String fallback = self.isVerified() ? config.terminalNodeId : config.gateNodeId;
        int directCost = routeEvaluator.weightedCost(snapshot, self.getCurrentNodeId(), fallback, true, true, config);
        if (directCost >= UNREACHABLE) {
            directCost = routeEvaluator.weightedCost(snapshot, self.getCurrentNodeId(), fallback, false, false, config);
        }

        Candidate best = new Candidate(fallback, 0);
        best = better(best, bestTaskTarget(snapshot, self, config, directCost, fallback, windowMemory));
        best = better(best, bestResourceTarget(snapshot, self, config, directCost, fallback, windowMemory));
        return best.nodeId;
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
            String nodeId = task.getString("nodeId");
            if (nodeId == null || nodeId.equals(self.getCurrentNodeId())) {
                continue;
            }
            int toObjective = routeEvaluator.weightedCost(snapshot, self.getCurrentNodeId(), nodeId, true, true, config);
            int objectiveToGate = routeEvaluator.weightedCost(snapshot, nodeId, fallback, true, true, config);
            if (toObjective >= UNREACHABLE || objectiveToGate >= UNREACHABLE || directCost >= UNREACHABLE) {
                continue;
            }
            if (willExpireBeforeArrival(snapshot, task, toObjective, config)) {
                continue;
            }
            int detour = Math.max(0, toObjective + objectiveToGate - directCost);
            if (detour > config.maxObjectiveDetourCost) {
                continue;
            }
            int value = task.getIntValue("score") * Math.max(1, config.taskScoreWeight)
                    - detour * Math.max(0, config.objectiveDetourPenalty);
            best = better(best, positive(nodeId, value));
        }
        return best;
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

    private boolean willExpireBeforeArrival(GameSnapshot snapshot, JSONObject task, int travelCost,
                                            L5StrategyConfig config) {
        int expireRound = task.getIntValue("expireRound");
        if (expireRound <= 0) {
            return false;
        }
        int estimatedArrivalRound = snapshot.getRound() + Math.max(1, travelCost / 10);
        return estimatedArrivalRound + Math.max(0, config.taskExpireSafetyRounds) >= expireRound;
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
        return !processType.startsWith("WIN_")
                && !"RUSH_VERIFY_GATE".equals(processType)
                && !"DELIVER_FRESHNESS_CHECK".equals(processType);
    }

    private boolean isActionableObjectiveTask(JSONObject task) {
        return isDirectClaimTask(task) || isWindowTriggerTask(task);
    }

    private boolean isWindowTriggerTask(JSONObject task) {
        String processType = task == null ? null : task.getString("processType");
        return processType != null && processType.startsWith("WIN_");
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
