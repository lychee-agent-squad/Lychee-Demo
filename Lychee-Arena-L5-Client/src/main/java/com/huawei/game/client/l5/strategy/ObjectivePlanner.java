package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

import java.util.List;
import java.util.Map;

class ObjectivePlanner {
    private static final int UNREACHABLE = Integer.MAX_VALUE / 4;
    private static final int DELIVERY_COMPLETION_BUFFER_ROUNDS = 60;
    private static final int GATE_AND_DELIVER_ROUND_ESTIMATE = 8;
    private final RouteEvaluator routeEvaluator;

    ObjectivePlanner(RouteEvaluator routeEvaluator) {
        this.routeEvaluator = routeEvaluator;
    }

    String chooseTarget(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                        WindowObjectiveMemory windowMemory) {
        if (self.isVerified()
                && (self.getTaskScore() >= deliveryClosureScore(config)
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
            if (isBacktrackingObjective(snapshot, self, nodeId, fallback, config)) {
                continue;
            }
            int toObjective = routeEvaluator.weightedCost(snapshot, self.getCurrentNodeId(), nodeId, true, true, config);
            int objectiveToGate = routeEvaluator.weightedCost(snapshot, nodeId, fallback, true, true, config);
            if (toObjective >= UNREACHABLE || objectiveToGate >= UNREACHABLE || directCost >= UNREACHABLE) {
                continue;
            }
            int actionRounds = taskActionRounds(task);
            if (!canStillDeliverAfterObjective(snapshot, self, config, nodeId, toObjective + actionRounds)) {
                continue;
            }
            if (willExpireBeforeCompletion(snapshot, task, toObjective, config)) {
                continue;
            }
            if (!canPrepareRequiredResource(snapshot, self, task, nodeId, toObjective, config)) {
                continue;
            }
            int detour = Math.max(0, toObjective + objectiveToGate - directCost);
            if (detour > config.maxObjectiveDetourCost) {
                continue;
            }
            int value = task.getIntValue("score") * Math.max(1, config.taskScoreWeight)
                    + scoreMilestoneBonus(self, task, config)
                    + urgencyBonus(snapshot, task, toObjective, config)
                    + routeBucketBias(task, self, config, detour, directCost)
                    + routeEfficiencyBonus(detour, directCost)
                    + opponentCommitBonus(snapshot, self, task, nodeId, toObjective, config)
                    + taskNodeResourceBonus(snapshot, self, config, nodeId, windowMemory)
                    - detour * Math.max(0, config.objectiveDetourPenalty)
                    - opponentRacePenalty(snapshot, self, task, nodeId, toObjective, config, windowMemory);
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
            if (isBacktrackingObjective(snapshot, self, nodeId, fallback, config)) {
                continue;
            }
            int toObjective = routeEvaluator.weightedCost(snapshot, self.getCurrentNodeId(), nodeId, true, true, config);
            int objectiveToGate = routeEvaluator.weightedCost(snapshot, nodeId, fallback, true, true, config);
            if (toObjective >= UNREACHABLE || objectiveToGate >= UNREACHABLE) {
                continue;
            }
            int actionRounds = taskActionRounds(task);
            if (!canStillDeliverAfterObjective(snapshot, self, config, nodeId, toObjective + actionRounds)) {
                continue;
            }
            if (willExpireBeforeCompletion(snapshot, task, toObjective, config)) {
                continue;
            }
            if (!canPrepareRequiredResource(snapshot, self, task, nodeId, toObjective, config)) {
                continue;
            }
            int detour = directCost >= UNREACHABLE
                    ? toObjective + objectiveToGate
                    : Math.max(0, toObjective + objectiveToGate - directCost);
            int value = task.getIntValue("score") * Math.max(1, config.taskScoreWeight)
                    + scoreMilestoneBonus(self, task, config)
                    + urgencyBonus(snapshot, task, toObjective, config)
                    + routeBucketBias(task, self, config, detour, directCost)
                    + routeEfficiencyBonus(detour, directCost)
                    + opponentCommitBonus(snapshot, self, task, nodeId, toObjective, config)
                    + taskNodeResourceBonus(snapshot, self, config, nodeId, windowMemory)
                    - detour * Math.max(0, config.objectiveDetourPenalty)
                    - Math.max(0, toObjective)
                    - opponentRacePenalty(snapshot, self, task, nodeId, toObjective, config, windowMemory);
            best = better(best, positive(nodeId, value));
        }
        return best;
    }

    private int opponentCommitBonus(GameSnapshot snapshot, PlayerState self, JSONObject task, String nodeId,
                                    int selfCost, L5StrategyConfig config) {
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null
                || task == null
                || nodeId == null
                || opponent.isDelivered()
                || opponent.isRetired()
                || config.preferredTaskRouteBuckets == null
                || config.preferredTaskRouteBuckets.isEmpty()
                || config.preferredRouteBucketBonus <= 0
                || task.getIntValue("ownerPlayerId") != 0
                || isPreferredRouteBucket(task, config)
                || snapshot.getRound() >= 220
                || selfCost >= UNREACHABLE
                || selfCost > Math.max(120, config.maxObjectiveDetourCost / 4)) {
            return 0;
        }
        if (!nodeId.equals(opponent.getCurrentNodeId()) && !nodeId.equals(opponent.getNextNodeId())) {
            return 0;
        }
        int taskValue = task.getIntValue("score") * Math.max(1, config.taskScoreWeight);
        return taskValue + Math.max(3200, config.preferredRouteBucketBonus * 4);
    }

    private int opponentRacePenalty(GameSnapshot snapshot, PlayerState self, JSONObject task,
                                    String taskNodeId, int selfCost, L5StrategyConfig config,
                                    WindowObjectiveMemory windowMemory) {
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null
                || self == null
                || task == null
                || taskNodeId == null
                || opponent.isDelivered()
                || opponent.isRetired()
                || task.getIntValue("ownerPlayerId") != 0) {
            return 0;
        }
        int opponentCost = opponentCostToTask(snapshot, opponent, taskNodeId, config);
        if (opponentCost >= UNREACHABLE) {
            return 0;
        }
        int taskValue = task.getIntValue("score") * Math.max(1, config.taskScoreWeight);
        int routeBias = routeBucketBias(task, self, config);
        int resourceContestValue = taskNodeResourceBonus(snapshot, self, config, taskNodeId, windowMemory);
        int contestValue = routeBias + resourceContestValue;
        if (opponentHasCurrentProcessLead(snapshot, self, opponent)
                && currentProcessLikelyRequiredForRoute(snapshot, self, taskNodeId, config)) {
            return taskValue + contestValue + Math.max(1000, config.preferredRouteBucketBonus);
        }
        if (hasMainlineRaceSpeedAdvantage(snapshot, self, taskNodeId)) {
            return 0;
        }
        int raceGap = selfCost - opponentCost;
        if (shouldContestPreferredEarlyTask(snapshot, self, task, taskNodeId, selfCost, config)) {
            return 0;
        }
        if (opponentCost <= 0) {
            if (shouldContestEfficientEarlyRoute(snapshot, self, task, selfCost, routeBias, config)) {
                return Math.max(0, taskValue / 5 - routeBias / 4);
            }
            return taskValue + contestValue + 300;
        }
        if (raceGap > 0) {
            return raceGap * Math.max(8, config.objectiveDetourPenalty + 6)
                    + taskValue / 2
                    + contestValue / 2;
        }
        if (raceGap == 0 && isMainLineContestNode(taskNodeId)) {
            if (routeBias > 0 && resourceContestValue > 0) {
                return taskValue + contestValue + 300;
            }
            return taskValue / 4;
        }
        return 0;
    }

    private boolean shouldContestPreferredEarlyTask(GameSnapshot snapshot, PlayerState self, JSONObject task,
                                                    String taskNodeId, int selfCost, L5StrategyConfig config) {
        PlayerState opponent = snapshot.getOpponent();
        return task != null
                && isPreferredRouteBucket(task, config)
                && (opponent == null || !taskNodeId.equals(opponent.getCurrentNodeId()))
                && self.getTaskScore() < config.preferredRouteTaskScoreThreshold
                && snapshot.getRound() < 220
                && selfCost < UNREACHABLE
                && selfCost <= Math.max(80, config.maxObjectiveDetourCost / 6);
    }

    private int taskNodeResourceBonus(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                      String nodeId, WindowObjectiveMemory windowMemory) {
        JSONObject node = snapshot.node(nodeId);
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        if (stock == null || stock.isEmpty()) {
            return 0;
        }
        int resourceValue = bestTaskNodeResourceValue(snapshot, stock, self, config, nodeId, windowMemory);
        if (resourceValue <= 0) {
            return 0;
        }
        return resourceValue * Math.max(6, config.taskScoreWeight / 4);
    }

    private int bestTaskNodeResourceValue(GameSnapshot snapshot, JSONObject stock, PlayerState self,
                                          L5StrategyConfig config, String nodeId,
                                          WindowObjectiveMemory windowMemory) {
        int best = 0;
        for (String resourceType : config.resourcePriority) {
            if (stock.getIntValue(resourceType) <= 0 || alreadyHasExclusiveResource(self, resourceType)) {
                continue;
            }
            if (windowMemory != null && windowMemory.shouldAvoidResource(nodeId, resourceType)) {
                continue;
            }
            int value = dynamicResourceValue(snapshot, self, config, resourceType, nodeId);
            best = Math.max(best, value);
        }
        return best;
    }

    private int urgencyBonus(GameSnapshot snapshot, JSONObject task, int travelCost, L5StrategyConfig config) {
        int expireRound = task == null ? 0 : task.getIntValue("expireRound");
        if (expireRound <= 0 || task.getIntValue("score") < 20) {
            return 0;
        }
        int remaining = expireRound - snapshot.getRound() - Math.max(1, travelCost) - taskActionRounds(task);
        if (remaining <= 0) {
            return 0;
        }
        int urgencyWindow = 180;
        int pressure = Math.max(0, urgencyWindow - remaining);
        return pressure * Math.max(4, config.taskScoreWeight / 2);
    }

    private boolean hasMainlineRaceSpeedAdvantage(GameSnapshot snapshot, PlayerState self, String taskNodeId) {
        if (self.hasResource("FAST_HORSE")
                || self.hasResource("SHORT_HORSE")
                || self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED")) {
            return true;
        }
        JSONObject node = snapshot.node(self.getCurrentNodeId());
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        return stock != null
                && (stock.getIntValue("FAST_HORSE") > 0 || stock.getIntValue("SHORT_HORSE") > 0);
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

    private boolean canPrepareRequiredResource(GameSnapshot snapshot, PlayerState self, JSONObject task,
                                               String taskNodeId, int selfCost, L5StrategyConfig config) {
        if (!requiresHorseResource(task)
                || self.hasResource("FAST_HORSE")
                || self.hasResource("SHORT_HORSE")) {
            return true;
        }
        JSONObject node = snapshot.node(taskNodeId);
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        if (stock == null || stock.getIntValue("FAST_HORSE") <= 0 && stock.getIntValue("SHORT_HORSE") <= 0) {
            return false;
        }
        PlayerState opponent = snapshot.getOpponent();
        if (opponent != null && !opponent.isDelivered() && !opponent.isRetired()) {
            int opponentCost = opponentCostToTask(snapshot, opponent, taskNodeId, config);
            if (opponentCost != UNREACHABLE && opponentCost <= selfCost + 5) {
                return false;
            }
        }
        int expireRound = task.getIntValue("expireRound");
        if (expireRound <= 0) {
            return true;
        }
        int claimRound = Math.max(2, node.getIntValue("claimRound"));
        return snapshot.getRound() + Math.max(1, selfCost) + claimRound
                + taskActionRounds(task) + Math.max(0, config.taskExpireSafetyRounds) < expireRound;
    }

    private boolean requiresHorseResource(JSONObject task) {
        if (task == null) {
            return false;
        }
        return "T06".equals(task.getString("taskTemplateId"))
                || "WIN_HORSE_WINDOW".equals(task.getString("processType"));
    }

    private boolean opponentHasCurrentProcessLead(GameSnapshot snapshot, PlayerState self, PlayerState opponent) {
        return opponent != null
                && self != null
                && self.getCurrentNodeId() != null
                && self.getCurrentNodeId().equals(opponent.getCurrentNodeId())
                && ("PROCESSING".equals(opponent.getState()) || "VERIFYING".equals(opponent.getState()));
    }

    private boolean currentProcessLikelyRequiredForRoute(GameSnapshot snapshot, PlayerState self,
                                                          String targetNodeId, L5StrategyConfig config) {
        List<String> path = routeEvaluator.weightedPath(snapshot, self.getCurrentNodeId(), targetNodeId,
                true, true, config);
        if (path.size() <= 1) {
            return false;
        }
        String nextHop = path.get(1);
        JSONObject current = snapshot.node(self.getCurrentNodeId());
        String processType = current == null ? null : current.getString("processType");
        if (processType == null || processType.trim().isEmpty() || "VERIFY".equals(processType)) {
            return false;
        }
        JSONObject next = snapshot.node(nextHop);
        String nextNodeType = next == null ? "" : String.valueOf(next.getString("nodeType")).trim().toUpperCase();
        String edgeRouteType = edgeRouteType(snapshot, self.getCurrentNodeId(), nextHop);
        if ("TRANSFER".equals(processType)) {
            return true;
        }
        if ("BOARD".equals(processType)) {
            return true;
        }
        return true;
    }

    private String edgeRouteType(GameSnapshot snapshot, String fromNodeId, String toNodeId) {
        for (GameSnapshot.EdgeInfo edge : snapshot.edgesFrom(fromNodeId)) {
            if (toNodeId.equals(edge.getToNodeId())) {
                String routeType = edge.getRouteType();
                return routeType == null ? "" : routeType.trim().toUpperCase();
            }
        }
        return "";
    }

    private boolean isMainLineContestNode(String nodeId) {
        return nodeId != null && !nodeId.trim().isEmpty();
    }

    private boolean isBacktrackingObjective(GameSnapshot snapshot, PlayerState self, String objectiveNodeId,
                                            String fallback, L5StrategyConfig config) {
        String currentNodeId = self == null ? null : self.getCurrentNodeId();
        if (currentNodeId == null
                || objectiveNodeId == null
                || currentNodeId.equals(objectiveNodeId)) {
            return false;
        }
        List<String> path = routeEvaluator.weightedPath(snapshot, objectiveNodeId, fallback, true, true, config);
        if (path.isEmpty()) {
            path = routeEvaluator.weightedPath(snapshot, objectiveNodeId, fallback, true, false, config);
        }
        if (path.contains(currentNodeId)) {
            return shouldLockForwardProgress(snapshot, self, config);
        }
        int currentToFallback = routeEvaluator.weightedCost(snapshot, currentNodeId, fallback, true, true, config);
        if (currentToFallback >= UNREACHABLE) {
            currentToFallback = routeEvaluator.weightedCost(snapshot, currentNodeId, fallback, false, false, config);
        }
        int objectiveToFallback = routeEvaluator.weightedCost(snapshot, objectiveNodeId, fallback, true, true, config);
        if (objectiveToFallback >= UNREACHABLE) {
            objectiveToFallback = routeEvaluator.weightedCost(snapshot, objectiveNodeId, fallback, false, false, config);
        }
        if (currentToFallback >= UNREACHABLE || objectiveToFallback >= UNREACHABLE) {
            return false;
        }
        if (firstHopMovesAwayFromDelivery(snapshot, currentNodeId, objectiveNodeId, fallback,
                currentToFallback, config)) {
            return shouldLockForwardProgress(snapshot, self, config);
        }
        boolean objectiveIsBehindByMapCost = objectiveToFallback > currentToFallback
                + Math.max(10, config.maxObjectiveDetourCost / 5);
        return objectiveIsBehindByMapCost && shouldLockForwardProgress(snapshot, self, config);
    }

    private boolean firstHopMovesAwayFromDelivery(GameSnapshot snapshot, String currentNodeId, String objectiveNodeId,
                                                  String fallback, int currentToFallback,
                                                  L5StrategyConfig config) {
        List<String> objectivePath = routeEvaluator.weightedPath(snapshot, currentNodeId, objectiveNodeId,
                true, true, config);
        if (objectivePath.isEmpty()) {
            objectivePath = routeEvaluator.weightedPath(snapshot, currentNodeId, objectiveNodeId, true, false, config);
        }
        if (objectivePath.size() <= 1) {
            return false;
        }
        String firstHop = objectivePath.get(1);
        int firstHopToFallback = routeEvaluator.weightedCost(snapshot, firstHop, fallback, true, true, config);
        if (firstHopToFallback >= UNREACHABLE) {
            firstHopToFallback = routeEvaluator.weightedCost(snapshot, firstHop, fallback, false, false, config);
        }
        if (firstHopToFallback >= UNREACHABLE) {
            return false;
        }
        int tolerance = Math.max(8, config.maxObjectiveDetourCost / 20);
        return firstHopToFallback > currentToFallback + tolerance;
    }

    private boolean shouldLockForwardProgress(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        return self.getTaskScore() > 0
                || snapshot.getRound() >= config.deliveryClosureRound
                || snapshot.getRound() >= config.latestTaskRound;
    }

    private Candidate bestResourceTarget(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                         int directCost, String fallback, WindowObjectiveMemory windowMemory) {
        Candidate best = null;
        for (Map.Entry<String, JSONObject> entry : snapshot.getNodes().entrySet()) {
            String nodeId = entry.getKey();
            if (nodeId == null || nodeId.equals(self.getCurrentNodeId()) || config.terminalNodeId.equals(nodeId)) {
                continue;
            }
            if (isBacktrackingObjective(snapshot, self, nodeId, fallback, config)) {
                continue;
            }
            JSONObject stock = entry.getValue().getJSONObject("resourceStock");
            if (stock == null || stock.isEmpty()) {
                continue;
            }
            int resourceValue = bestResourceValue(snapshot, stock, self, config, nodeId, windowMemory);
            if (resourceValue <= 0) {
                continue;
            }
            int toObjective = routeEvaluator.weightedCost(snapshot, self.getCurrentNodeId(), nodeId, true, true, config);
            int objectiveToGate = routeEvaluator.weightedCost(snapshot, nodeId, fallback, true, true, config);
            if (toObjective >= UNREACHABLE || objectiveToGate >= UNREACHABLE || directCost >= UNREACHABLE) {
                continue;
            }
            if (!canStillDeliverAfterObjective(snapshot, self, config, nodeId,
                    toObjective + Math.max(2, entry.getValue().getIntValue("claimRound")))) {
                continue;
            }
            int detour = Math.max(0, toObjective + objectiveToGate - directCost);
            if (detour > config.maxObjectiveDetourCost) {
                continue;
            }
            int value = resourceValue
                    + resourceRouteSavingsValue(snapshot, self, nodeId, config)
                    - detour * Math.max(0, config.objectiveDetourPenalty)
                    - opponentResourceRacePenalty(snapshot, self, nodeId, toObjective, resourceValue, config);
            best = better(best, positive(nodeId, value));
        }
        return best;
    }

    private int opponentResourceRacePenalty(GameSnapshot snapshot, PlayerState self, String nodeId, int selfCost,
                                            int resourceValue, L5StrategyConfig config) {
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null
                || self == null
                || nodeId == null
                || opponent.isDelivered()
                || opponent.isRetired()) {
            return 0;
        }
        if (hasMainlineRaceSpeedAdvantage(snapshot, self, nodeId)) {
            return 0;
        }
        int opponentCost = opponentCostToTask(snapshot, opponent, nodeId, config);
        if (opponentCost >= UNREACHABLE) {
            return 0;
        }
        int raceGap = selfCost - opponentCost;
        if (opponentCost <= 0) {
            return Math.max(resourceValue + 300, resourceValue * 2);
        }
        if (raceGap == 0 && hasPreferredOpenTaskAtNode(snapshot, self, config, nodeId)) {
            return Math.max(resourceValue + 300, resourceValue * 2);
        }
        if (raceGap > 0) {
            return resourceValue + raceGap * Math.max(8, config.objectiveDetourPenalty + 6);
        }
        return 0;
    }

    private boolean hasPreferredOpenTaskAtNode(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                               String nodeId) {
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || !nodeId.equals(task.getString("nodeId"))
                    || !taskIsOpenForSelf(task, self)) {
                continue;
            }
            if (isPreferredRouteBucket(task, config)) {
                return true;
            }
        }
        return false;
    }

    private int bestResourceValue(GameSnapshot snapshot, JSONObject stock, PlayerState self,
                                  L5StrategyConfig config, String nodeId,
                                  WindowObjectiveMemory windowMemory) {
        int best = 0;
        for (String resourceType : config.resourcePriority) {
            if (stock.getIntValue(resourceType) <= 0 || alreadyHasExclusiveResource(self, resourceType)) {
                continue;
            }
            if (windowMemory != null && windowMemory.shouldAvoidResource(nodeId, resourceType)) {
                continue;
            }
            best = Math.max(best, dynamicResourceValue(snapshot, self, config, resourceType, nodeId));
        }
        return best;
    }

    private int dynamicResourceValue(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                     String resourceType, String nodeId) {
        int value = config.resourceValue.getOrDefault(resourceType, 0);
        if ("FAST_HORSE".equals(resourceType)) {
            return value + speedResourceValue(snapshot, self, nodeId, config, 2);
        }
        if ("SHORT_HORSE".equals(resourceType)) {
            return value + speedResourceValue(snapshot, self, nodeId, config, 3);
        }
        if ("ICE_BOX".equals(resourceType)) {
            return value * 4 + freshnessProtectionValue(snapshot, self, nodeId, config);
        }
        if ("BOAT_RIGHT".equals(resourceType)
                && routeUsesType(snapshot, nodeId, config.gateNodeId, config, "WATER")) {
            return value + 70;
        }
        if (("PASS_TOKEN".equals(resourceType) || "OFFICIAL_PERMIT".equals(resourceType))
                && routeHasProcess(snapshot, nodeId, config.gateNodeId, config, "PASS")) {
            return value + 60;
        }
        return value;
    }

    private int speedResourceValue(GameSnapshot snapshot, PlayerState self, String nodeId,
                                   L5StrategyConfig config, int divisor) {
        if (snapshot == null
                || self == null
                || self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED")) {
            return 0;
        }
        int remainingRoute = fullDeliveryCostFromNode(snapshot, self, config, nodeId);
        if (remainingRoute >= UNREACHABLE) {
            return 0;
        }
        int value = remainingRoute / Math.max(1, divisor);
        int remainingRounds = Math.max(0, snapshot.getDurationRound() - snapshot.getRound());
        if (remainingRoute + DELIVERY_COMPLETION_BUFFER_ROUNDS >= remainingRounds) {
            value += 120;
        }
        return value;
    }

    private int freshnessProtectionValue(GameSnapshot snapshot, PlayerState self, String nodeId,
                                         L5StrategyConfig config) {
        if (snapshot == null || self == null || self.hasResource("ICE_BOX")) {
            return 0;
        }
        int remainingRoute = fullDeliveryCostFromNode(snapshot, self, config, nodeId);
        if (remainingRoute >= UNREACHABLE) {
            return 0;
        }
        int freshnessPressure = (int) Math.max(0.0D, config.iceBoxFreshnessThreshold - self.getFreshness());
        return freshnessPressure * 8 + Math.min(120, remainingRoute / 5);
    }

    private int resourceRouteSavingsValue(GameSnapshot snapshot, PlayerState self, String nodeId,
                                          L5StrategyConfig config) {
        JSONObject node = snapshot.node(nodeId);
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        if (stock == null || stock.isEmpty()) {
            return 0;
        }
        if (stock.getIntValue("FAST_HORSE") > 0 || stock.getIntValue("SHORT_HORSE") > 0) {
            return speedResourceValue(snapshot, self, nodeId, config, 4);
        }
        if (stock.getIntValue("ICE_BOX") > 0) {
            return freshnessProtectionValue(snapshot, self, nodeId, config) / 2;
        }
        return 0;
    }

    private boolean shouldContestEfficientEarlyRoute(GameSnapshot snapshot, PlayerState self, JSONObject task,
                                                     int selfCost, int routeBias, L5StrategyConfig config) {
        return task != null
                && self != null
                && routeBias > 0
                && self.getTaskScore() < Math.max(60, config.preferredRouteTaskScoreThreshold)
                && snapshot.getRound() < 180
                && selfCost < UNREACHABLE
                && selfCost <= Math.max(120, config.maxObjectiveDetourCost / 4);
    }

    private boolean routeUsesType(GameSnapshot snapshot, String fromNodeId, String targetNodeId,
                                  L5StrategyConfig config, String routeType) {
        if (snapshot == null) {
            return false;
        }
        List<String> path = routeEvaluator.weightedPath(snapshot, fromNodeId, targetNodeId, true, true, config);
        if (path.isEmpty()) {
            return false;
        }
        for (int i = 0; i < path.size() - 1; i++) {
            if (routeType.equals(edgeRouteType(snapshot, path.get(i), path.get(i + 1)))) {
                return true;
            }
        }
        return false;
    }

    private boolean routeHasProcess(GameSnapshot snapshot, String fromNodeId, String targetNodeId,
                                    L5StrategyConfig config, String processKeyword) {
        if (snapshot == null) {
            return false;
        }
        List<String> path = routeEvaluator.weightedPath(snapshot, fromNodeId, targetNodeId, true, true, config);
        if (path.isEmpty()) {
            return false;
        }
        for (String pathNode : path) {
            JSONObject node = snapshot.node(pathNode);
            String processType = node == null ? "" : node.getString("processType");
            if (processType != null && processType.toUpperCase().contains(processKeyword)) {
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

    private boolean willExpireBeforeCompletion(GameSnapshot snapshot, JSONObject task, int travelCost,
                                               L5StrategyConfig config) {
        int expireRound = task.getIntValue("expireRound");
        if (expireRound <= 0) {
            return false;
        }
        int estimatedActionRound = snapshot.getRound() + Math.max(1, travelCost) + taskActionRounds(task);
        return estimatedActionRound + Math.max(0, config.taskExpireSafetyRounds) >= expireRound;
    }

    private boolean canStillDeliverAfterObjective(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                                  String objectiveNodeId, int objectiveCost) {
        int remaining = Math.max(0, snapshot.getDurationRound() - snapshot.getRound());
        int afterObjective = fullDeliveryCostFromNode(snapshot, self, config, objectiveNodeId);
        if (afterObjective >= UNREACHABLE) {
            return false;
        }
        return objectiveCost + afterObjective + DELIVERY_COMPLETION_BUFFER_ROUNDS <= remaining;
    }

    private int fullDeliveryCostFromNode(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                         String nodeId) {
        if (self.isVerified()) {
            int toTerminal = routeEvaluator.weightedCost(snapshot, nodeId, config.terminalNodeId, true, true, config);
            return toTerminal >= UNREACHABLE ? UNREACHABLE : toTerminal + 1;
        }
        int toGate = routeEvaluator.weightedCost(snapshot, nodeId, config.gateNodeId, true, true, config);
        int gateToTerminal = routeEvaluator.weightedCost(snapshot, config.gateNodeId,
                config.terminalNodeId, true, true, config);
        if (toGate >= UNREACHABLE || gateToTerminal >= UNREACHABLE) {
            return UNREACHABLE;
        }
        return toGate + gateToTerminal + GATE_AND_DELIVER_ROUND_ESTIMATE;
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
        return false;
    }

    private int scoreMilestoneBonus(PlayerState self, JSONObject task, L5StrategyConfig config) {
        int score = task == null ? 0 : task.getIntValue("score");
        int before = self == null ? 0 : self.getTaskScore();
        int after = before + score;
        int bonus = 0;
        if (before < config.preferredRouteTaskScoreThreshold && after >= config.preferredRouteTaskScoreThreshold) {
            bonus += Math.max(1, config.taskScoreWeight) * 12;
        }
        if (before < taskScoreTarget(config) && after >= taskScoreTarget(config)) {
            bonus += Math.max(1, config.taskScoreWeight) * 16;
        }
        return bonus;
    }

    private int routeBucketBias(JSONObject task, PlayerState self, L5StrategyConfig config,
                                int detour, int directCost) {
        int base = routeBucketBias(task, self, config);
        if (base <= 0) {
            return 0;
        }
        int competitiveDetour = Math.max(30, directCost / 3);
        if (detour <= competitiveDetour) {
            return base;
        }
        return Math.max(0, base - detour * 3);
    }

    private int routeEfficiencyBonus(int detour, int directCost) {
        int competitiveWindow = Math.max(40, directCost / 2);
        return Math.max(0, competitiveWindow - Math.max(0, detour));
    }

    private int routeBucketBias(JSONObject task, PlayerState self, L5StrategyConfig config) {
        int preferredBias = shouldPreferRouteBucket(self, config) && isPreferredRouteBucket(task, config)
                ? Math.max(0, config.preferredRouteBucketBonus)
                : 0;
        return preferredBias + routeBucketEfficiencyBias(task, config);
    }

    private int routeBucketEfficiencyBias(JSONObject task, L5StrategyConfig config) {
        String routeBucket = task == null ? null : task.getString("routeBucket");
        if (routeBucket == null || routeBucket.trim().isEmpty() || config.routeTypeCostPercent == null) {
            return 0;
        }
        Integer roadCost = config.routeTypeCostPercent.get("ROAD");
        Integer bucketCost = config.routeTypeCostPercent.get(routeBucket.trim().toUpperCase());
        if (roadCost == null || bucketCost == null) {
            return 0;
        }
        int advantage = roadCost - bucketCost;
        if (advantage <= 0) {
            return 0;
        }
        return advantage * Math.max(16, config.taskScoreWeight * 4);
    }

    private boolean shouldPreferRouteBucket(PlayerState self, L5StrategyConfig config) {
        return config.preferredTaskRouteBuckets != null
                && !config.preferredTaskRouteBuckets.isEmpty()
                && self.getTaskScore() < config.preferredRouteTaskScoreThreshold;
    }

    private int taskScoreTarget(L5StrategyConfig config) {
        return Math.max(0, config.targetTaskScoreBeforeDelivery);
    }

    private int deliveryClosureScore(L5StrategyConfig config) {
        return Math.max(0, config.minTaskScoreBeforeDeliveryClosure);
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

