package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

import java.util.List;

class MainConvoyPlanner {
    private static final int DELIVERY_CLOSURE_HOP_LIMIT = 2;
    private static final int DELIVERY_SAFETY_BUFFER_ROUNDS = 45;
    private static final int CURRENT_TASK_DELIVERY_SAFETY_BUFFER_ROUNDS = 20;
    private static final int CURRENT_TASK_ESTIMATE_TOLERANCE_ROUNDS = 45;
    private static final int UNREACHABLE = Integer.MAX_VALUE / 4;

    private final ResourcePlanner resourcePlanner;
    private final TaskPlanner taskPlanner;
    private final ProcessPlanner processPlanner;
    private final RushPlanner rushPlanner;
    private final GuardPlanner guardPlanner;
    private final RoutePlanner routePlanner;
    private final RouteEvaluator routeEvaluator = new RouteEvaluator();

    MainConvoyPlanner(ResourcePlanner resourcePlanner, TaskPlanner taskPlanner, ProcessPlanner processPlanner,
                      RushPlanner rushPlanner, GuardPlanner guardPlanner, RoutePlanner routePlanner) {
        this.resourcePlanner = resourcePlanner;
        this.taskPlanner = taskPlanner;
        this.processPlanner = processPlanner;
        this.rushPlanner = rushPlanner;
        this.guardPlanner = guardPlanner;
        this.routePlanner = routePlanner;
    }

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                       WindowObjectiveMemory windowMemory) {
        if (self == null || self.isRetired() || self.isDelivered()) {
            return ActionCommand.waitAction();
        }
        if (self.isBusy()) {
            return ActionCommand.waitAction();
        }
        if (hasText(self.getNextNodeId())) {
            return continueMovingAction(snapshot, self, config);
        }
        if (config.gateNodeId.equals(self.getCurrentNodeId()) && !self.isVerified()) {
            ActionCommand scoreTaskRoute = routeForMoreTaskScore(snapshot, self, config, windowMemory);
            if (scoreTaskRoute != null) {
                return scoreTaskRoute;
            }
            return gateVerifyAction(snapshot, self, config);
        }
        if (config.terminalNodeId.equals(self.getCurrentNodeId()) && self.isVerified()) {
            return ActionCommand.deliver();
        }

        ActionCommand safeCurrentTask = safeCurrentTaskDuringDeliveryClosure(snapshot, self, config, windowMemory);
        if (safeCurrentTask != null) {
            return safeCurrentTask;
        }

        ActionCommand urgentDelivery = urgentDeliveryClosureAction(snapshot, self, config);
        if (urgentDelivery != null) {
            return urgentDelivery;
        }

        ActionCommand taskStartResource = resourcePlanner.claimTaskStartResourceAtCurrentNode(snapshot, self, windowMemory);
        if (taskStartResource != null) {
            return taskStartResource;
        }

        ActionCommand timedTask = taskPlanner.planTimedAtCurrentNode(snapshot, self, config, windowMemory);
        if (timedTask != null) {
            return timedTask;
        }

        ActionCommand task = taskPlanner.planAtCurrentNode(snapshot, self, config, windowMemory);
        if (task != null) {
            return task;
        }

        ActionCommand heldResource = resourcePlanner.planHeldResource(snapshot, self, config);
        if (heldResource != null) {
            return heldResource;
        }

        ActionCommand freshnessResource = resourcePlanner.claimFreshnessResourceAtCurrentNode(
                snapshot, self, config, windowMemory);
        if (freshnessResource != null) {
            return freshnessResource;
        }

        ActionCommand speedResource = resourcePlanner.claimSpeedResourceAtCurrentNode(snapshot, self, config, windowMemory);
        if (speedResource != null) {
            return speedResource;
        }

        ActionCommand process = processPlanner.plan(snapshot, self, config);
        if (process != null) {
            return process;
        }

        ActionCommand scoreTaskRoute = routeForMoreTaskScore(snapshot, self, config, windowMemory);
        if (scoreTaskRoute != null) {
            return scoreTaskRoute;
        }

        ActionCommand windowCostResource = resourcePlanner.claimWindowCostResourceForUpcomingContest(
                snapshot, self, config, windowMemory);
        if (windowCostResource != null) {
            return windowCostResource;
        }

        ActionCommand closureBoost = rushPlanner.planClosureBoost(snapshot, self, config);
        if (closureBoost != null) {
            return closureBoost;
        }

        ActionCommand lateGameClosure = lateGameClosureAction(snapshot, self, config, windowMemory);
        if (lateGameClosure != null) {
            return lateGameClosure;
        }

        ActionCommand deliveryClosure = deliveryClosureAction(snapshot, self, config, windowMemory);
        if (deliveryClosure != null) {
            return deliveryClosure;
        }

        ActionCommand resource = resourcePlanner.plan(snapshot, self, config, windowMemory);
        if (resource != null) {
            return resource;
        }

        ActionCommand rush = rushPlanner.plan(snapshot, self, config);
        if (rush != null) {
            return rush;
        }

        String target = routePlanner.chooseTarget(snapshot, self, config, windowMemory);
        String nextHop = routePlanner.nextHop(snapshot, self.getCurrentNodeId(), target, config);
        ActionCommand requiredProcess = requiredProcessBeforeMove(snapshot, self, config, nextHop);
        if (requiredProcess != null) {
            return requiredProcess;
        }

        ActionCommand guard = snapshot.isRushPhase() && !snapshot.hasActiveEnemyGuard(nextHop)
                ? null
                : guardPlanner.plan(snapshot, self, config, nextHop);
        if (guard != null) {
            return guard;
        }

        if (nextHop != null) {
            if (snapshot.isObstacle(nextHop)) {
                return ActionCommand.clear(nextHop);
            }
            return ActionCommand.move(nextHop);
        }
        return ActionCommand.waitAction();
    }

    private ActionCommand requiredProcessBeforeMove(GameSnapshot snapshot, PlayerState self,
                                                    L5StrategyConfig config, String nextHop) {
        if (nextHop == null) {
            return null;
        }
        JSONObject current = snapshot.node(self.getCurrentNodeId());
        String processType = current == null ? null : current.getString("processType");
        if (!hasText(processType) || "VERIFY".equals(processType)) {
            return null;
        }
        processType = processType.trim().toUpperCase();
        if (processPlanner.hasSubmittedOrCompletedProcess(self.getCurrentNodeId(), processType)) {
            return null;
        }
        if ("BOARD".equals(processType)) {
            return ActionCommand.dock(self.getCurrentNodeId());
        }
        if (config.dockProcessTypes.contains(processType) || config.normalProcessTypes.contains(processType)) {
            return ActionCommand.process(self.getCurrentNodeId());
        }
        return null;
    }

    private ActionCommand continueMovingAction(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        String nextNodeId = self.getNextNodeId();
        if (snapshot.hasActiveEnemyGuard(nextNodeId)) {
            ActionCommand guard = guardPlanner.plan(snapshot, self, config, nextNodeId);
            if (guard != null) {
                return guard;
            }
        }
        if (snapshot.isObstacle(nextNodeId)) {
            return ActionCommand.clear(nextNodeId);
        }
        return ActionCommand.move(nextNodeId);
    }

    private ActionCommand lateGameClosureAction(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                                WindowObjectiveMemory windowMemory) {
        if (!shouldStartDeliveryClosure(snapshot, self, config, windowMemory)) {
            return null;
        }
        String target = self.isVerified() ? config.terminalNodeId : config.gateNodeId;
        String nextHop = routePlanner.nextHop(snapshot, self.getCurrentNodeId(), target, config);
        if (nextHop == null) {
            return null;
        }
        ActionCommand guard = snapshot.isRushPhase() && !snapshot.hasActiveEnemyGuard(nextHop)
                ? null
                : guardPlanner.plan(snapshot, self, config, nextHop);
        if (guard != null) {
            return guard;
        }
        if (snapshot.isObstacle(nextHop)) {
            return ActionCommand.clear(nextHop);
        }
        return ActionCommand.move(nextHop);
    }

    private ActionCommand urgentDeliveryClosureAction(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (!mustPrioritizeDelivery(snapshot, self, config)) {
            return null;
        }
        ActionCommand process = processPlanner.plan(snapshot, self, config);
        if (process != null) {
            return process;
        }
        ActionCommand speed = urgentSpeedResource(self);
        if (speed != null) {
            return speed;
        }
        String target = self.isVerified() ? config.terminalNodeId : config.gateNodeId;
        String nextHop = routePlanner.nextHop(snapshot, self.getCurrentNodeId(), target, config);
        if (nextHop == null) {
            return null;
        }
        if (snapshot.isObstacle(nextHop)) {
            return ActionCommand.clear(nextHop);
        }
        return ActionCommand.move(nextHop);
    }

    private ActionCommand safeCurrentTaskDuringDeliveryClosure(GameSnapshot snapshot, PlayerState self,
                                                               L5StrategyConfig config,
                                                               WindowObjectiveMemory windowMemory) {
        if (!mustPrioritizeDelivery(snapshot, self, config)) {
            return null;
        }
        JSONObject task = bestOpenCurrentTask(snapshot, self, windowMemory);
        if (task == null || !canSafelyTakeCurrentTaskBeforeDelivery(snapshot, self, config, task)) {
            return null;
        }
        ActionCommand taskStartResource = resourcePlanner.claimTaskStartResourceAtCurrentNode(snapshot, self, windowMemory);
        if (taskStartResource != null) {
            return taskStartResource;
        }
        return ActionCommand.claimTask(task.getString("taskId"));
    }

    private boolean canSafelyTakeCurrentTaskBeforeDelivery(GameSnapshot snapshot, PlayerState self,
                                                           L5StrategyConfig config, JSONObject task) {
        int estimate = estimateRemainingDeliveryRounds(snapshot, self, config);
        if (estimate >= UNREACHABLE) {
            return false;
        }
        int taskCost = taskActionRounds(task) + taskStartResourceCost(self, task);
        if (!canCompleteTaskBeforeExpire(snapshot, task, taskCost)) {
            return false;
        }
        int remaining = Math.max(0, snapshot.getDurationRound() - snapshot.getRound());
        return estimate + taskCost + currentTaskDeliverySafetyBuffer(self, config, task)
                <= remaining + currentTaskEstimateTolerance(self, config, task);
    }

    private int currentTaskDeliverySafetyBuffer(PlayerState self, L5StrategyConfig config, JSONObject task) {
        int taskScore = task == null ? 0 : task.getIntValue("score");
        if (self.getTaskScore() < taskScoreTarget(config) && taskScore >= 30) {
            return CURRENT_TASK_DELIVERY_SAFETY_BUFFER_ROUNDS;
        }
        return DELIVERY_SAFETY_BUFFER_ROUNDS;
    }

    private int currentTaskEstimateTolerance(PlayerState self, L5StrategyConfig config, JSONObject task) {
        int taskScore = task == null ? 0 : task.getIntValue("score");
        if (self.getTaskScore() < taskScoreTarget(config) && taskScore >= 30) {
            return CURRENT_TASK_ESTIMATE_TOLERANCE_ROUNDS;
        }
        return 0;
    }

    private JSONObject bestOpenCurrentTask(GameSnapshot snapshot, PlayerState self, WindowObjectiveMemory windowMemory) {
        JSONObject best = null;
        for (JSONObject task : snapshot.getTasks()) {
            if (!isOpenCurrentTask(task, self, windowMemory)) {
                continue;
            }
            if (best == null || task.getIntValue("score") > best.getIntValue("score")) {
                best = task;
            }
        }
        return best;
    }

    private boolean isOpenCurrentTask(JSONObject task, PlayerState self, WindowObjectiveMemory windowMemory) {
        return task != null
                && self.getCurrentNodeId().equals(task.getString("nodeId"))
                && (!task.containsKey("active") || task.getBooleanValue("active"))
                && !task.getBooleanValue("completed")
                && !task.getBooleanValue("failed")
                && (task.getIntValue("ownerPlayerId") == 0
                || task.getIntValue("ownerPlayerId") == self.getPlayerId())
                && (task.getDoubleValue("requiredFreshness") <= 0.0D
                || self.getFreshness() >= task.getDoubleValue("requiredFreshness"))
                && !"RUSH_VERIFY_GATE".equals(task.getString("processType"))
                && !"DELIVER_FRESHNESS_CHECK".equals(task.getString("processType"))
                && (windowMemory == null || !windowMemory.shouldAvoidTask(task.getString("taskId")));
    }

    private int taskStartResourceCost(PlayerState self, JSONObject task) {
        if (!requiresHorseResource(task)
                || self.hasResource("FAST_HORSE")
                || self.hasResource("SHORT_HORSE")) {
            return 0;
        }
        return 2;
    }

    private boolean canCompleteTaskBeforeExpire(GameSnapshot snapshot, JSONObject task, int costRounds) {
        int expireRound = task == null ? 0 : task.getIntValue("expireRound");
        return expireRound <= 0 || snapshot.getRound() + Math.max(1, costRounds) < expireRound;
    }

    private int taskActionRounds(JSONObject task) {
        int configured = task == null ? 0 : Math.max(task.getIntValue("processRound"),
                Math.max(task.getIntValue("processRounds"), task.getIntValue("durationRounds")));
        return Math.max(1, configured);
    }

    private boolean requiresHorseResource(JSONObject task) {
        if (task == null) {
            return false;
        }
        return "T06".equals(task.getString("taskTemplateId"))
                || "WIN_HORSE_WINDOW".equals(task.getString("processType"));
    }

    private boolean mustPrioritizeDelivery(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (!hasText(config.gateNodeId) || !hasText(config.terminalNodeId)) {
            return false;
        }
        if (snapshot.getRound() >= config.latestTaskRound) {
            return true;
        }
        int estimate = estimateRemainingDeliveryRounds(snapshot, self, config);
        if (estimate >= UNREACHABLE) {
            return false;
        }
        int remaining = Math.max(0, snapshot.getDurationRound() - snapshot.getRound());
        return estimate + DELIVERY_SAFETY_BUFFER_ROUNDS >= remaining;
    }

    private int estimateRemainingDeliveryRounds(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (self.isVerified()) {
            return estimatePathCost(snapshot, self.getCurrentNodeId(), config.terminalNodeId, config, false) + 1;
        }
        int toGate = estimatePathCost(snapshot, self.getCurrentNodeId(), config.gateNodeId, config, true);
        int gateToTerminal = estimatePathCost(snapshot, config.gateNodeId, config.terminalNodeId, config, false);
        if (toGate >= UNREACHABLE || gateToTerminal >= UNREACHABLE) {
            return UNREACHABLE;
        }
        return toGate + gateToTerminal + 1;
    }

    private int estimatePathCost(GameSnapshot snapshot, String fromNodeId, String targetNodeId,
                                 L5StrategyConfig config, boolean includeGateVerify) {
        List<String> path = routeEvaluator.weightedPath(snapshot, fromNodeId, targetNodeId, true, true, config);
        if (path.isEmpty()) {
            path = routeEvaluator.weightedPath(snapshot, fromNodeId, targetNodeId, true, false, config);
        }
        if (path.isEmpty()) {
            path = routeEvaluator.weightedPath(snapshot, fromNodeId, targetNodeId, false, false, config);
        }
        if (path.isEmpty()) {
            return UNREACHABLE;
        }
        int cost = routeEvaluator.pathCost(snapshot, path, config);
        if (cost >= UNREACHABLE) {
            return UNREACHABLE;
        }
        return cost + pathProcessCost(snapshot, path, config, includeGateVerify);
    }

    private int pathProcessCost(GameSnapshot snapshot, List<String> path, L5StrategyConfig config,
                                boolean includeGateVerify) {
        int cost = 0;
        for (int i = 0; i < path.size(); i++) {
            String nodeId = path.get(i);
            JSONObject node = snapshot.node(nodeId);
            if (node == null) {
                continue;
            }
            String processType = node.getString("processType");
            if (!hasText(processType)) {
                continue;
            }
            if ("VERIFY".equals(processType)) {
                if (includeGateVerify && nodeId.equals(config.gateNodeId)) {
                    cost += Math.max(1, node.getIntValue("processRound"));
                }
                continue;
            }
            if (config.normalProcessTypes.contains(processType) || config.dockProcessTypes.contains(processType)) {
                cost += Math.max(1, node.getIntValue("processRound"));
            }
        }
        return cost;
    }

    private ActionCommand urgentSpeedResource(PlayerState self) {
        if (self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED")) {
            return null;
        }
        if (self.hasResource("FAST_HORSE")) {
            return ActionCommand.useResource("FAST_HORSE");
        }
        if (self.hasResource("SHORT_HORSE")) {
            return ActionCommand.useResource("SHORT_HORSE");
        }
        return null;
    }

    private ActionCommand deliveryClosureAction(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                                WindowObjectiveMemory windowMemory) {
        if (!shouldCloseDeliveryLoop(snapshot, self, config, windowMemory)) {
            return null;
        }
        String target = self.isVerified() ? config.terminalNodeId : config.gateNodeId;
        String nextHop = routePlanner.nextHop(snapshot, self.getCurrentNodeId(), target, config);
        if (nextHop == null) {
            return null;
        }
        if (snapshot.isObstacle(nextHop)) {
            return ActionCommand.clear(nextHop);
        }
        return ActionCommand.move(nextHop);
    }

    private boolean shouldCloseDeliveryLoop(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                            WindowObjectiveMemory windowMemory) {
        if (!shouldStartDeliveryClosure(snapshot, self, config, windowMemory)) {
            return false;
        }
        String target = self.isVerified() ? config.terminalNodeId : config.gateNodeId;
        int distance = snapshot.hopDistance(self.getCurrentNodeId(), target);
        return distance > 0 && distance <= DELIVERY_CLOSURE_HOP_LIMIT;
    }

    private boolean shouldStartDeliveryClosure(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                               WindowObjectiveMemory windowMemory) {
        if (snapshot.getRound() >= config.hardDeliveryClosureRound) {
            return true;
        }
        if (shouldDelayFinishForTaskScore(snapshot, self, config, windowMemory)) {
            return false;
        }
        return snapshot.isRushPhase() || snapshot.getRound() >= config.deliveryClosureRound;
    }

    private boolean shouldDelayFinishForTaskScore(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                                  WindowObjectiveMemory windowMemory) {
        if (self.getTaskScore() >= taskScoreTarget(config)
                || snapshot.getRound() >= config.latestTaskRound) {
            return false;
        }
        if (self.getTaskScore() >= config.strongTaskScoreClosureThreshold
                && snapshot.getRound() >= config.strongTaskScoreClosureRound) {
            return false;
        }
        return self.getTaskScore() < taskScoreTarget(config)
                && snapshot.getRound() < config.hardDeliveryClosureRound
                && routePlanner.chooseScoreTaskTarget(snapshot, self, config, windowMemory) != null;
    }

    private int taskScoreTarget(L5StrategyConfig config) {
        return Math.max(config.minTaskScoreBeforeDeliveryClosure, config.targetTaskScoreBeforeDelivery);
    }

    private ActionCommand routeForMoreTaskScore(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                                WindowObjectiveMemory windowMemory) {
        if (!shouldDelayFinishForTaskScore(snapshot, self, config, windowMemory)) {
            return null;
        }
        String target = routePlanner.chooseScoreTaskTarget(snapshot, self, config, windowMemory);
        String nextHop = routePlanner.nextHop(snapshot, self.getCurrentNodeId(), target, config);
        if (nextHop == null) {
            return null;
        }
        if (snapshot.isObstacle(nextHop)) {
            return ActionCommand.clear(nextHop);
        }
        return ActionCommand.move(nextHop);
    }

    private ActionCommand gateVerifyAction(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (shouldWaitForGateVerify(snapshot, self, config)) {
            return ActionCommand.waitAction();
        }
        ActionCommand verify = ActionCommand.verifyGate(config.gateNodeId);
        if (rushPlanner.shouldBindBreakOrder(snapshot, self, config, "VERIFY_GATE")) {
            verify.withRushTactic("BREAK_ORDER");
        }
        return verify;
    }

    private boolean shouldWaitForGateVerify(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null
                || opponent.isVerified()
                || opponent.isDelivered()
                || opponent.isRetired()
                || !config.gateNodeId.equals(opponent.getCurrentNodeId())) {
            return false;
        }
        if (opponentOwnsGateVerifyProcess(opponent, config.gateNodeId)) {
            return true;
        }
        String opponentState = opponent.getState();
        if (opponentState == null
                || "IDLE".equals(opponentState)
                || "WAITING".equals(opponentState)
                || "RESTING".equals(opponentState)) {
            return !isOwnGateVerifySlot(snapshot, self, opponent, config.gateNodeId);
        }
        return false;
    }

    private boolean opponentOwnsGateVerifyProcess(PlayerState opponent, String gateNodeId) {
        JSONObject process = opponent.getCurrentProcess();
        if (process != null
                && gateNodeId.equals(process.getString("targetNodeId"))
                && "VERIFY_GATE".equalsIgnoreCase(process.getString("processType"))) {
            return true;
        }
        return "VERIFYING".equals(opponent.getState()) || "PROCESSING".equals(opponent.getState());
    }

    private boolean isOwnGateVerifySlot(GameSnapshot snapshot, PlayerState self,
                                        PlayerState opponent, String gateNodeId) {
        String objectKey = "GATE:" + gateNodeId + ":VERIFY_GATE";
        int ownSlot = retrySlot(snapshot, objectKey, self.getPlayerId());
        if (opponent != null
                && opponent.getPlayerId() != self.getPlayerId()
                && ownSlot == retrySlot(snapshot, objectKey, opponent.getPlayerId())) {
            int baseSlot = Math.floorMod(stableHash(snapshot.getMatchId() + ":" + objectKey), 3);
            long ownRank = unsignedHash(snapshot.getMatchId() + ":" + objectKey + ":" + self.getPlayerId());
            long opponentRank = unsignedHash(snapshot.getMatchId() + ":" + objectKey + ":" + opponent.getPlayerId());
            ownSlot = Math.floorMod(baseSlot + (Long.compareUnsigned(ownRank, opponentRank) <= 0 ? 0 : 1), 3);
        }
        return Math.floorMod(snapshot.getRound(), 3) == ownSlot;
    }

    private int retrySlot(GameSnapshot snapshot, String objectKey, int playerId) {
        return Math.floorMod(stableHash(snapshot.getMatchId() + ":" + objectKey + ":" + playerId), 3);
    }

    private long unsignedHash(String value) {
        return Integer.toUnsignedLong(stableHash(value));
    }

    private int stableHash(String value) {
        int hash = 17;
        if (value == null) {
            return hash;
        }
        for (int i = 0; i < value.length(); i++) {
            hash = 31 * hash + value.charAt(i);
        }
        return hash;
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
