package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

import java.util.Objects;

class ResourcePlanner {
    private static final int URGENT_TASK_WINDOW_ROUNDS = 120;

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                       WindowObjectiveMemory windowMemory) {
        ActionCommand heldResource = planHeldResource(snapshot, self, config);
        if (heldResource != null) {
            return heldResource;
        }
        return claimBestResourceAtCurrentNode(snapshot, self, config, windowMemory);
    }

    ActionCommand planHeldResource(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (self.hasResource("ICE_BOX") && self.getFreshness() < config.iceBoxFreshnessThreshold) {
            return ActionCommand.useResource("ICE_BOX");
        }
        boolean holdHorseForTaskStart = shouldHoldHorseForReachableTaskStart(snapshot, self, config);
        if (!holdHorseForTaskStart && !self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED")) {
            if (self.hasResource("FAST_HORSE")) {
                return ActionCommand.useResource("FAST_HORSE");
            }
            if (self.hasResource("SHORT_HORSE")) {
                return ActionCommand.useResource("SHORT_HORSE");
            }
        }
        if (self.hasResource("INTEL")) {
            String target = chooseIntelTarget(snapshot, self, config);
            if (target != null) {
                return ActionCommand.useResource("INTEL", target);
            }
        }
        return null;
    }

    ActionCommand claimSpeedResourceAtCurrentNode(GameSnapshot snapshot, PlayerState self,
                                                  L5StrategyConfig config,
                                                  WindowObjectiveMemory windowMemory) {
        JSONObject node = snapshot.node(self.getCurrentNodeId());
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        if (stock == null || stock.isEmpty()
                || self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED")
                || self.hasResource("FAST_HORSE")
                || self.hasResource("SHORT_HORSE")) {
            return null;
        }
        if (hasWindowCostResource(self) && hasReachableWindowTask(snapshot, self, config)) {
            return null;
        }
        if (shouldSkipSpeedResourceForMainlineTaskRace(snapshot, self, config)) {
            return null;
        }
        if (stock.getIntValue("FAST_HORSE") > 0
                && (windowMemory == null || !windowMemory.shouldAvoidResource(self.getCurrentNodeId(), "FAST_HORSE"))) {
            return ActionCommand.claimResource(self.getCurrentNodeId(), "FAST_HORSE");
        }
        if (stock.getIntValue("SHORT_HORSE") > 0
                && (windowMemory == null || !windowMemory.shouldAvoidResource(self.getCurrentNodeId(), "SHORT_HORSE"))) {
            return ActionCommand.claimResource(self.getCurrentNodeId(), "SHORT_HORSE");
        }
        return null;
    }

    private boolean shouldHoldHorseForReachableTaskStart(GameSnapshot snapshot, PlayerState self,
                                                         L5StrategyConfig config) {
        if (self.getTaskScore() >= 50
                || self.getTaskScore() >= config.minTaskScoreBeforeDeliveryClosure
                || (!self.hasResource("FAST_HORSE") && !self.hasResource("SHORT_HORSE"))) {
            return false;
        }
        for (JSONObject task : snapshot.getTasks()) {
            if (!isReachableOpenHorseTask(snapshot, self, task)) {
                continue;
            }
            int distance = snapshot.hopDistance(self.getCurrentNodeId(), task.getString("nodeId"));
            int expireRound = task.getIntValue("expireRound");
            int estimatedActionRound = snapshot.getRound() + Math.max(0, distance) + 1 + taskActionRounds(task);
            if (expireRound <= 0 || estimatedActionRound + Math.max(0, config.taskExpireSafetyRounds) < expireRound) {
                return true;
            }
        }
        return false;
    }

    private boolean isReachableOpenHorseTask(GameSnapshot snapshot, PlayerState self, JSONObject task) {
        if (task == null
                || !task.getBooleanValue("active")
                || task.getBooleanValue("completed")
                || task.getBooleanValue("failed")
                || (!"T06".equals(task.getString("taskTemplateId"))
                && !"WIN_HORSE_WINDOW".equals(task.getString("processType")))) {
            return false;
        }
        String nodeId = task.getString("nodeId");
        if (nodeId == null || nodeId.equals(self.getCurrentNodeId())) {
            return false;
        }
        return snapshot.hopDistance(self.getCurrentNodeId(), nodeId) != Integer.MAX_VALUE;
    }

    private int taskActionRounds(JSONObject task) {
        int configured = task == null ? 0 : Math.max(task.getIntValue("processRound"),
                Math.max(task.getIntValue("processRounds"), task.getIntValue("durationRounds")));
        return Math.max(1, configured);
    }

    ActionCommand claimTaskStartResourceAtCurrentNode(GameSnapshot snapshot, PlayerState self,
                                                      WindowObjectiveMemory windowMemory) {
        if (self.hasResource("FAST_HORSE") || self.hasResource("SHORT_HORSE")) {
            return null;
        }
        if (!hasOpenHorseTaskAtCurrentNode(snapshot, self)) {
            return null;
        }
        JSONObject node = snapshot.node(self.getCurrentNodeId());
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        if (stock == null || stock.isEmpty()) {
            return null;
        }
        if (stock.getIntValue("FAST_HORSE") > 0
                && (windowMemory == null || !windowMemory.shouldAvoidResource(self.getCurrentNodeId(), "FAST_HORSE"))) {
            return ActionCommand.claimResource(self.getCurrentNodeId(), "FAST_HORSE");
        }
        if (stock.getIntValue("SHORT_HORSE") > 0
                && (windowMemory == null || !windowMemory.shouldAvoidResource(self.getCurrentNodeId(), "SHORT_HORSE"))) {
            return ActionCommand.claimResource(self.getCurrentNodeId(), "SHORT_HORSE");
        }
        return null;
    }

    ActionCommand claimWindowCostResourceForUpcomingContest(GameSnapshot snapshot, PlayerState self,
                                                            L5StrategyConfig config,
                                                            WindowObjectiveMemory windowMemory) {
        if (hasWindowCostResource(self)
                || self.getTaskScore() >= config.minTaskScoreBeforeDeliveryClosure
                || snapshot.getRound() >= config.hardDeliveryClosureRound) {
            return null;
        }
        String currentNodeId = self.getCurrentNodeId();
        if (windowMemory != null
                && windowMemory.hasResourceDrawAtNode(currentNodeId)
                && hasUrgentReachableTask(snapshot, self)) {
            return null;
        }
        if (shouldRushEarlyS07HorseTask(snapshot, self)) {
            return null;
        }
        if (!hasReachableWindowTask(snapshot, self, config)) {
            return null;
        }
        JSONObject node = snapshot.node(currentNodeId);
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        if (stock == null || stock.isEmpty()) {
            return null;
        }
        if (shouldSkipPermitForMainlineSpeedRace(snapshot, self)) {
            return null;
        }
        if (shouldPreferSpeedForDockDetour(snapshot, self, stock)) {
            return null;
        }
        if (stock.getIntValue("PASS_TOKEN") > 0
                && (windowMemory == null || !windowMemory.shouldAvoidResource(currentNodeId, "PASS_TOKEN"))) {
            return ActionCommand.claimResource(currentNodeId, "PASS_TOKEN");
        }
        if (stock.getIntValue("OFFICIAL_PERMIT") > 0
                && (windowMemory == null || !windowMemory.shouldAvoidResource(currentNodeId, "OFFICIAL_PERMIT"))) {
            return ActionCommand.claimResource(currentNodeId, "OFFICIAL_PERMIT");
        }
        return null;
    }

    private boolean shouldRushEarlyS07HorseTask(GameSnapshot snapshot, PlayerState self) {
        if (!"S03".equals(self.getCurrentNodeId())
                || self.getTaskScore() > 0
                || snapshot.getRound() < 100
                || snapshot.getRound() > 130) {
            return false;
        }
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || !"S07".equals(task.getString("nodeId"))
                    || !"T06".equals(task.getString("taskTemplateId"))
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")
                    || !task.getBooleanValue("active")) {
                continue;
            }
            return snapshot.hopDistance(self.getCurrentNodeId(), "S07") != Integer.MAX_VALUE;
        }
        return false;
    }

    private boolean shouldSkipPermitForMainlineSpeedRace(GameSnapshot snapshot, PlayerState self) {
        if (!"S09".equals(self.getCurrentNodeId())
                || self.getTaskScore() < 30
                || self.getTaskScore() >= 60
                || (!self.hasResource("FAST_HORSE")
                && !self.hasResource("SHORT_HORSE")
                && !self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED"))) {
            return false;
        }
        return hasOpenTaskAtNode(snapshot, "S11");
    }

    private boolean shouldPreferSpeedForDockDetour(GameSnapshot snapshot, PlayerState self, JSONObject stock) {
        if (!"S09".equals(self.getCurrentNodeId())
                || self.getTaskScore() < 30
                || self.getTaskScore() >= 60
                || stock.getIntValue("FAST_HORSE") <= 0
                || self.hasResource("FAST_HORSE")
                || self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED")) {
            return false;
        }
        return hasOpenDockTaskAtS05(snapshot);
    }

    private boolean hasOpenTaskAtNode(GameSnapshot snapshot, String nodeId) {
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || !nodeId.equals(task.getString("nodeId"))
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")
                    || !task.getBooleanValue("active")) {
                continue;
            }
            return true;
        }
        return false;
    }

    private boolean hasOpenDockTaskAtS05(GameSnapshot snapshot) {
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || !"S05".equals(task.getString("nodeId"))
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")
                    || !task.getBooleanValue("active")) {
                continue;
            }
            if ("T08".equals(task.getString("taskTemplateId"))
                    || "WIN_DOCK_WINDOW".equals(task.getString("processType"))
                    || "CLAIM_TASK".equals(task.getString("processType"))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasWindowCostResource(PlayerState self) {
        return self.hasResource("PASS_TOKEN") || self.hasResource("OFFICIAL_PERMIT");
    }

    private boolean hasReachableWindowTask(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        for (JSONObject task : snapshot.getTasks()) {
            if (!isReachableOpenTaskForWindowPreparation(snapshot, self, task)) {
                continue;
            }
            int distance = snapshot.hopDistance(self.getCurrentNodeId(), task.getString("nodeId"));
            int expireRound = task.getIntValue("expireRound");
            int estimatedActionRound = snapshot.getRound() + Math.max(0, distance) + 1 + taskActionRounds(task);
            if (expireRound <= 0
                    || estimatedActionRound + Math.max(0, config.taskExpireSafetyRounds) < expireRound) {
                return true;
            }
        }
        return false;
    }

    private boolean isReachableOpenTaskForWindowPreparation(GameSnapshot snapshot, PlayerState self, JSONObject task) {
        if (task == null
                || !task.getBooleanValue("active")
                || task.getBooleanValue("completed")
                || task.getBooleanValue("failed")
                || task.getIntValue("score") < 20
                || self.getCurrentNodeId().equals(task.getString("nodeId"))
                || (task.getIntValue("ownerPlayerId") != 0
                && task.getIntValue("ownerPlayerId") != self.getPlayerId())) {
            return false;
        }
        String nodeId = task.getString("nodeId");
        if (nodeId == null || snapshot.hopDistance(self.getCurrentNodeId(), nodeId) == Integer.MAX_VALUE) {
            return false;
        }
        JSONObject node = snapshot.node(nodeId);
        return node == null || node.getBooleanValue("canWindow") || isLikelyWindowTask(task);
    }

    private boolean isLikelyWindowTask(JSONObject task) {
        String templateId = task.getString("taskTemplateId");
        String processType = task.getString("processType");
        return "T06".equals(templateId)
                || "WIN_HORSE_WINDOW".equals(processType)
                || "WIN_DOCK_WINDOW".equals(processType)
                || "PASS_NODE".equals(processType)
                || "STATION_PROCESS".equals(processType)
                || "CLAIM_TASK".equals(processType);
    }

    private String chooseIntelTarget(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        JSONObject bestTask = null;
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || !task.getBooleanValue("active")
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")
                    || self.getCurrentNodeId().equals(task.getString("nodeId"))) {
                continue;
            }
            if (bestTask == null || task.getIntValue("score") > bestTask.getIntValue("score")) {
                bestTask = task;
            }
        }
        if (bestTask != null && hasText(bestTask.getString("nodeId"))) {
            return bestTask.getString("nodeId");
        }
        if (!config.gateNodeId.equals(self.getCurrentNodeId()) && snapshot.isNode(config.gateNodeId)) {
            return config.gateNodeId;
        }
        for (String target : config.squadScoutTargets) {
            if (!target.equals(self.getCurrentNodeId()) && snapshot.isNode(target)) {
                return target;
            }
        }
        return null;
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private boolean hasOpenHorseTaskAtCurrentNode(GameSnapshot snapshot, PlayerState self) {
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || !Objects.equals(self.getCurrentNodeId(), task.getString("nodeId"))
                    || !task.getBooleanValue("active")
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")) {
                continue;
            }
            if ("T06".equals(task.getString("taskTemplateId"))
                    || "WIN_HORSE_WINDOW".equals(task.getString("processType"))) {
                return true;
            }
        }
        return false;
    }

    private ActionCommand claimBestResourceAtCurrentNode(GameSnapshot snapshot, PlayerState self,
                                                        L5StrategyConfig config,
                                                        WindowObjectiveMemory windowMemory) {
        if (config.terminalNodeId.equals(self.getCurrentNodeId())) {
            return null;
        }
        if (windowMemory != null
                && windowMemory.hasResourceDrawAtNode(self.getCurrentNodeId())
                && hasUrgentReachableTask(snapshot, self)) {
            return null;
        }
        JSONObject node = snapshot.node(self.getCurrentNodeId());
        if (node == null) {
            return null;
        }
        JSONObject stock = node.getJSONObject("resourceStock");
        if (stock == null || stock.isEmpty()) {
            return null;
        }
        for (String resourceType : config.resourcePriority) {
            if (stock.getIntValue(resourceType) <= 0) {
                continue;
            }
            if (shouldSkipLowValueResourceForTaskScore(snapshot, self, config, resourceType)) {
                continue;
            }
            if (isSpeedResource(resourceType) && shouldSkipSpeedResourceForMainlineTaskRace(snapshot, self, config)) {
                continue;
            }
            if (shouldPreserveHorseForWindowTask(snapshot, self, resourceType)) {
                continue;
            }
            if (windowMemory != null && windowMemory.shouldAvoidResource(self.getCurrentNodeId(), resourceType)) {
                continue;
            }
            if (self.hasResource(resourceType)
                    && ("FAST_HORSE".equals(resourceType)
                    || "SHORT_HORSE".equals(resourceType)
                    || "ICE_BOX".equals(resourceType))) {
                continue;
            }
            return ActionCommand.claimResource(self.getCurrentNodeId(), resourceType);
        }
        return null;
    }

    private boolean shouldSkipLowValueResourceForTaskScore(GameSnapshot snapshot, PlayerState self,
                                                           L5StrategyConfig config, String resourceType) {
        if (!"INTEL".equals(resourceType) && !"BOAT_RIGHT".equals(resourceType)) {
            return false;
        }
        return self.getTaskScore() < config.minTaskScoreBeforeDeliveryClosure
                && snapshot.getRound() < config.hardDeliveryClosureRound
                && hasUrgentReachableTask(snapshot, self);
    }

    private boolean hasUrgentReachableTask(GameSnapshot snapshot, PlayerState self) {
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || !task.getBooleanValue("active")
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")
                    || self.getCurrentNodeId().equals(task.getString("nodeId"))) {
                continue;
            }
            int expireRound = task.getIntValue("expireRound");
            if (expireRound <= 0) {
                continue;
            }
            int distance = snapshot.hopDistance(self.getCurrentNodeId(), task.getString("nodeId"));
            if (distance == Integer.MAX_VALUE) {
                continue;
            }
            int estimatedActionRound = snapshot.getRound() + distance + 1;
            int remaining = expireRound - estimatedActionRound;
            if (remaining > 0 && remaining <= URGENT_TASK_WINDOW_ROUNDS) {
                return true;
            }
        }
        return false;
    }

    private boolean shouldSkipSpeedResourceForMainlineTaskRace(GameSnapshot snapshot, PlayerState self,
                                                               L5StrategyConfig config) {
        if (!"S09".equals(self.getCurrentNodeId())
                || self.getTaskScore() >= config.minTaskScoreBeforeDeliveryClosure
                || !hasOpenTaskAtNode(snapshot, "S11")) {
            return false;
        }
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null || opponent.isDelivered() || opponent.isRetired()) {
            return false;
        }
        String opponentNode = opponent.getCurrentNodeId();
        String opponentNext = opponent.getNextNodeId();
        return "S09".equals(opponentNode)
                || "S10".equals(opponentNode)
                || "S11".equals(opponentNode)
                || "S10".equals(opponentNext)
                || "S11".equals(opponentNext);
    }

    private boolean isSpeedResource(String resourceType) {
        return "FAST_HORSE".equals(resourceType) || "SHORT_HORSE".equals(resourceType);
    }

    private boolean shouldPreserveHorseForWindowTask(GameSnapshot snapshot, PlayerState self, String resourceType) {
        if (!"FAST_HORSE".equals(resourceType) && !"SHORT_HORSE".equals(resourceType)) {
            return false;
        }
        if (snapshot.getRound() < 60 || snapshot.getRound() >= 180) {
            return false;
        }
        String nodeId = self.getCurrentNodeId();
        return "S04".equals(nodeId) || "S07".equals(nodeId) || "S09".equals(nodeId);
    }
}
