package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

class ChampionRoadPlanner {
    private final RoutePlanner routePlanner = new RoutePlanner(new TaskPlanner());
    private final Set<String> completedProcesses = new HashSet<>();
    private final Map<String, Integer> submittedProcessRounds = new HashMap<>();
    private static final int SCORE_RECOVERY_TARGET = 90;
    private static final int SCORE_RECOVERY_CUTOFF_ROUND = 335;

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                       WindowObjectiveMemory windowMemory) {
        if (self == null || self.isRetired() || self.isDelivered()) {
            return ActionCommand.waitAction();
        }
        rememberCompletedProcesses(snapshot, self);
        if (self.isBusy()) {
            return ActionCommand.waitAction();
        }
        if (hasText(self.getNextNodeId())) {
            return continueMoving(snapshot, self);
        }
        if (config.terminalNodeId.equals(self.getCurrentNodeId()) && self.isVerified()) {
            return ActionCommand.deliver();
        }
        if (config.gateNodeId.equals(self.getCurrentNodeId()) && !self.isVerified()) {
            ActionCommand verify = ActionCommand.verifyGate(config.gateNodeId);
            if (self.isBreakOrderReady()) {
                verify.withRushTactic("BREAK_ORDER");
            }
            return verify;
        }

        ActionCommand currentTask = claimBestCurrentTask(snapshot, self, config);
        if (currentTask != null) {
            return currentTask;
        }
        ActionCommand resourceUse = useHeldTempoResource(snapshot, self, config);
        if (resourceUse != null) {
            return resourceUse;
        }
        ActionCommand rush = rushForDelivery(snapshot, self);
        if (rush != null) {
            return rush;
        }
        ActionCommand adaptiveTaskRoute = routeForAdaptiveScore(snapshot, self, config, windowMemory);
        if (adaptiveTaskRoute != null) {
            return adaptiveTaskRoute;
        }

        String current = self.getCurrentNodeId();
        if ("S02".equals(current) && self.getTaskScore() <= 0) {
            if (!completedProcesses.contains(processKey(self, "S02", "TRANSFER"))) {
                submittedProcessRounds.put(processKey(self, "S02", "TRANSFER"), snapshot.getRound());
                return ActionCommand.process("S02");
            }
            return moveToward(snapshot, self, "S04", config);
        }
        if ("S04".equals(current)) {
            ActionCommand action = waterTaskBoardAndHorse(snapshot, self, windowMemory);
            return action == null ? moveToward(snapshot, self, "S05", config) : action;
        }
        if ("S05".equals(current)) {
            ActionCommand process = processOnce(snapshot, self, "S05", "WATER_TRANSFER");
            if (process != null) {
                return process;
            }
            String scoreTarget = scoreRecoveryTarget(snapshot, self);
            return moveToward(snapshot, self, scoreTarget == null ? "S09" : scoreTarget, config);
        }
        if ("S03".equals(current)) {
            ActionCommand action = roadTaskAndIceBox(snapshot, self, windowMemory);
            return action == null ? moveToward(snapshot, self, "S07", config) : action;
        }
        if ("S07".equals(current)) {
            ActionCommand action = roadTaskAndHorse(snapshot, self, windowMemory);
            if (action != null) {
                return action;
            }
            if (shouldRecoverScore(snapshot, self) && hasOpenScoreTaskAt(snapshot, self, "S08")) {
                return moveToward(snapshot, self, "S08", config);
            }
            return moveToward(snapshot, self, "S09", config);
        }
        if ("S08".equals(current)) {
            return moveToward(snapshot, self, "S10", config);
        }
        if ("S09".equals(current)) {
            ActionCommand action = fastHorseAtS09(snapshot, self, windowMemory);
            return action == null ? moveDirect(snapshot, self, "S10") : action;
        }
        if ("S10".equals(current)) {
            if (shouldRecoverScore(snapshot, self) && hasOpenScoreTaskAt(snapshot, self, "S08")) {
                return moveDirect(snapshot, self, "S08");
            }
            return moveDirect(snapshot, self, "S11");
        }
        if ("S11".equals(current)) {
            ActionCommand process = processOnce(snapshot, self, "S11", "PASS_TRANSFER");
            return process == null ? moveDirect(snapshot, self, "S12") : process;
        }
        if ("S12".equals(current)) {
            return moveDirect(snapshot, self, "S13");
        }
        if ("S13".equals(current)) {
            ActionCommand process = processOnce(snapshot, self, "S13", "PALACE_TRANSFER");
            return process == null ? moveDirect(snapshot, self, config.gateNodeId) : process;
        }

        if (!self.isVerified()) {
            String target = self.getTaskScore() < 30 ? "S04"
                    : self.getTaskScore() < taskScoreTarget(config) ? "S09" : config.gateNodeId;
            return moveToward(snapshot, self, target, config);
        }
        return moveToward(snapshot, self, config.terminalNodeId, config);
    }

    private ActionCommand claimBestCurrentTask(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (self.isVerified()) {
            return null;
        }
        JSONObject best = null;
        for (JSONObject task : snapshot.getTasks()) {
            if (!isOpenTaskForSelf(snapshot, self, task)
                    || !canStartTaskFromCurrent(snapshot, self, task)
                    || !isDirectClaimTask(task)
                    || isImplicitFastHorseTaskBlocked(task, self)
                    || !hasRequiredFreshness(task, self)
                    || !hasRequiredResources(task, self)) {
                continue;
            }
            int owner = task.getIntValue("ownerPlayerId");
            if (owner != 0 && owner != self.getPlayerId()) {
                continue;
            }
            if (best == null || task.getIntValue("score") > best.getIntValue("score")) {
                best = task;
            }
        }
        return best == null ? null : ActionCommand.claimTask(best.getString("taskId"));
    }

    private boolean isImplicitFastHorseTaskBlocked(JSONObject task, PlayerState self) {
        return "S09".equals(task.getString("nodeId"))
                && "CLAIM_TASK".equals(task.getString("processType"))
                && !self.hasResource("FAST_HORSE");
    }

    private boolean canStartTaskFromCurrent(GameSnapshot snapshot, PlayerState self, JSONObject task) {
        String nodeId = task.getString("nodeId");
        if (self.getCurrentNodeId().equals(nodeId)) {
            return true;
        }
        if (!"CLEAR_OBSTACLE".equals(task.getString("processType"))) {
            return false;
        }
        JSONObject node = snapshot.node(nodeId);
        return node != null && node.getBooleanValue("hasObstacle")
                && snapshot.neighbors(self.getCurrentNodeId()).contains(nodeId);
    }

    private boolean hasRequiredFreshness(JSONObject task, PlayerState self) {
        double required = task == null ? 0.0D : task.getDoubleValue("requiredFreshness");
        return required <= 0.0D || self.getFreshness() >= required;
    }

    private boolean hasRequiredResources(JSONObject task, PlayerState self) {
        com.alibaba.fastjson.JSONArray required = task == null ? null : task.getJSONArray("requiredResourceTypes");
        if (required == null || required.isEmpty()) {
            return true;
        }
        for (int i = 0; i < required.size(); i++) {
            if (self.hasResource(required.getString(i))) {
                return true;
            }
        }
        return false;
    }

    private boolean isDirectClaimTask(JSONObject task) {
        String processType = task == null ? null : task.getString("processType");
        return processType == null
                || processType.trim().isEmpty()
                || (!"RUSH_VERIFY_GATE".equals(processType)
                && !"DELIVER_FRESHNESS_CHECK".equals(processType));
    }

    private ActionCommand roadTaskAndIceBox(GameSnapshot snapshot, PlayerState self,
                                            WindowObjectiveMemory windowMemory) {
        if (self.getTaskScore() < 30) {
            JSONObject task = openTaskAt(snapshot, self, "S03");
            if (task != null) {
                return ActionCommand.claimTask(task.getString("taskId"));
            }
        }
        if (!self.hasResource("ICE_BOX")
                && !resourceAvoided(windowMemory, "S03", "ICE_BOX")
                && stock(snapshot, "S03", "ICE_BOX") > 0) {
            return ActionCommand.claimResource("S03", "ICE_BOX");
        }
        return null;
    }

    private ActionCommand waterTaskBoardAndHorse(GameSnapshot snapshot, PlayerState self,
                                                 WindowObjectiveMemory windowMemory) {
        ActionCommand process = processOnce(snapshot, self, "S04", "BOARD");
        if (process != null) {
            return process;
        }
        if (!hasSpeed(self)
                && !self.hasResource("SHORT_HORSE")
                && !resourceAvoided(windowMemory, "S04", "SHORT_HORSE")
                && stock(snapshot, "S04", "SHORT_HORSE") > 0) {
            return ActionCommand.claimResource("S04", "SHORT_HORSE");
        }
        return null;
    }

    private ActionCommand roadTaskAndHorse(GameSnapshot snapshot, PlayerState self,
                                           WindowObjectiveMemory windowMemory) {
        if (self.getTaskScore() < 60) {
            JSONObject task = openTaskAt(snapshot, self, "S07");
            if (task != null) {
                return ActionCommand.claimTask(task.getString("taskId"));
            }
        }
        if (!hasSpeed(self)
                && !self.hasResource("SHORT_HORSE")
                && !resourceAvoided(windowMemory, "S07", "SHORT_HORSE")
                && stock(snapshot, "S07", "SHORT_HORSE") > 0) {
            return ActionCommand.claimResource("S07", "SHORT_HORSE");
        }
        return null;
    }

    private ActionCommand fastHorseAtS09(GameSnapshot snapshot, PlayerState self,
                                         WindowObjectiveMemory windowMemory) {
        if (!hasSpeed(self)
                && !self.hasResource("FAST_HORSE")
                && !resourceAvoided(windowMemory, "S09", "FAST_HORSE")
                && stock(snapshot, "S09", "FAST_HORSE") > 0) {
            return ActionCommand.claimResource("S09", "FAST_HORSE");
        }
        return null;
    }

    private ActionCommand useHeldTempoResource(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (self.hasResource("ICE_BOX") && self.getFreshness() <= 96.0D) {
            return ActionCommand.useResource("ICE_BOX");
        }
        if (!hasSpeed(self)) {
            if (self.hasResource("FAST_HORSE")) {
                return ActionCommand.useResource("FAST_HORSE");
            }
            if (self.hasResource("SHORT_HORSE")
                    && (self.getTaskScore() >= taskScoreTarget(config) || snapshot.getRound() >= 150)) {
                return ActionCommand.useResource("SHORT_HORSE");
            }
        }
        return null;
    }

    private ActionCommand rushForDelivery(GameSnapshot snapshot, PlayerState self) {
        if (!snapshot.isRushPhase()
                || self.getRushTacticUsedCount() > 0
                || hasSpeed(self)
                || self.getGoodFruit() < 3
                || self.getFreshness() < 62.0D) {
            return null;
        }
        return ActionCommand.rushSpeed();
    }

    private ActionCommand continueMoving(GameSnapshot snapshot, PlayerState self) {
        String next = self.getNextNodeId();
        if (snapshot.hasActiveEnemyGuard(next)) {
            return breakGuard(next, self);
        }
        if (snapshot.isObstacle(next)) {
            return ActionCommand.clear(next);
        }
        return ActionCommand.move(next);
    }

    private ActionCommand moveToward(GameSnapshot snapshot, PlayerState self, String target, L5StrategyConfig config) {
        if (!hasText(target) || target.equals(self.getCurrentNodeId())) {
            return null;
        }
        String next = routePlanner.nextHop(snapshot, self.getCurrentNodeId(), target, config);
        if (!hasText(next)) {
            return null;
        }
        if (snapshot.hasActiveEnemyGuard(next)) {
            return breakGuard(next, self);
        }
        if (snapshot.isObstacle(next)) {
            return ActionCommand.clear(next);
        }
        return ActionCommand.move(next);
    }

    private ActionCommand routeForAdaptiveScore(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                                WindowObjectiveMemory windowMemory) {
        if (!shouldRecoverScore(snapshot, self) || snapshot.getRound() >= config.latestTaskRound) {
            return null;
        }
        String target = routePlanner.chooseScoreTaskTarget(snapshot, self, config, windowMemory);
        if (!hasText(target) || target.equals(self.getCurrentNodeId())) {
            return null;
        }
        return moveToward(snapshot, self, target, config);
    }

    private ActionCommand moveDirect(GameSnapshot snapshot, PlayerState self, String next) {
        if (!hasText(next) || next.equals(self.getCurrentNodeId())) {
            return null;
        }
        if (snapshot.hasActiveEnemyGuard(next)) {
            return breakGuard(next, self);
        }
        if (snapshot.isObstacle(next)) {
            return ActionCommand.clear(next);
        }
        return ActionCommand.move(next);
    }

    private ActionCommand processOnce(GameSnapshot snapshot, PlayerState self, String nodeId, String processType) {
        String key = processKey(self, nodeId, processType);
        if (completedProcesses.contains(key)) {
            return null;
        }
        submittedProcessRounds.put(key, snapshot.getRound());
        return ActionCommand.process(nodeId);
    }

    private ActionCommand breakGuard(String next, PlayerState self) {
        int bad = Math.min(2, self.getBadFruit());
        int good = Math.min(2, Math.max(0, self.getGoodFruit() - 1));
        if (good > 0 || bad > 0) {
            return ActionCommand.breakGuard(next, good, bad);
        }
        return ActionCommand.forcedPass(next);
    }

    private JSONObject openTaskAt(GameSnapshot snapshot, PlayerState self, String nodeId) {
        for (JSONObject task : snapshot.getTasks()) {
            if (!nodeId.equals(task.getString("nodeId"))
                    || !isOpenTaskForSelf(snapshot, self, task)) {
                continue;
            }
            return task;
        }
        return null;
    }

    private String scoreRecoveryTarget(GameSnapshot snapshot, PlayerState self) {
        if (!shouldRecoverScore(snapshot, self)) {
            return null;
        }
        if (hasOpenScoreTaskAt(snapshot, self, "S07")) {
            return "S07";
        }
        if (hasOpenScoreTaskAt(snapshot, self, "S08")) {
            return "S08";
        }
        return null;
    }

    private boolean shouldRecoverScore(GameSnapshot snapshot, PlayerState self) {
        return !self.isVerified()
                && self.getTaskScore() < SCORE_RECOVERY_TARGET
                && snapshot.getRound() < SCORE_RECOVERY_CUTOFF_ROUND;
    }

    private boolean hasOpenScoreTaskAt(GameSnapshot snapshot, PlayerState self, String nodeId) {
        JSONObject task = openTaskAt(snapshot, self, nodeId);
        return task != null && task.getIntValue("score") >= 15;
    }

    private boolean isOpenTaskForSelf(GameSnapshot snapshot, PlayerState self, JSONObject task) {
        if (task == null
                || task.getBooleanValue("completed")
                || task.getBooleanValue("failed")
                || !task.getBooleanValue("active")) {
            return false;
        }
        int expireRound = task.getIntValue("expireRound");
        if (expireRound > 0 && snapshot.getRound() >= expireRound) {
            return false;
        }
        int owner = task.getIntValue("ownerPlayerId");
        return owner == 0 || owner == self.getPlayerId();
    }

    private void rememberCompletedProcesses(GameSnapshot snapshot, PlayerState self) {
        for (JSONObject event : snapshot.getEvents()) {
            if (event == null || !"PROCESS_COMPLETE".equals(event.getString("type"))) {
                continue;
            }
            JSONObject payload = event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != self.getPlayerId()) {
                continue;
            }
            String nodeId = payload.getString("targetNodeId");
            String processType = payload.getString("processType");
            if (hasText(nodeId) && hasText(processType)) {
                completedProcesses.add(processKey(self, nodeId, processType));
            }
        }
        submittedProcessRounds.entrySet().removeIf(entry -> snapshot.getRound() > entry.getValue() + 80);
    }

    private String processKey(PlayerState self, String nodeId, String processType) {
        return self.getPlayerId() + ":" + nodeId + ":" + processType;
    }

    private int stock(GameSnapshot snapshot, String nodeId, String resourceType) {
        JSONObject node = snapshot.node(nodeId);
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        return stock == null ? 0 : stock.getIntValue(resourceType);
    }

    private boolean resourceAvoided(WindowObjectiveMemory windowMemory, String nodeId, String resourceType) {
        return windowMemory != null && windowMemory.shouldAvoidResource(nodeId, resourceType);
    }

    private boolean hasSpeed(PlayerState self) {
        return self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED");
    }

    private int taskScoreTarget(L5StrategyConfig config) {
        return Math.max(config.minTaskScoreBeforeDeliveryClosure, config.targetTaskScoreBeforeDelivery);
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
