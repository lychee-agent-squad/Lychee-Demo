package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;

class ResourcePlanner {
    private static final int URGENT_TASK_WINDOW_ROUNDS = 120;
    private static final int INTEL_MAX_TARGET_DISTANCE = 15;

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                       WindowObjectiveMemory windowMemory) {
        ActionCommand heldResource = planHeldResource(snapshot, self, config);
        if (heldResource != null) {
            return heldResource;
        }
        return claimBestResourceAtCurrentNode(snapshot, self, config, windowMemory);
    }

    ActionCommand planHeldResource(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (self.hasResource("ICE_BOX") && shouldUseIceBoxNow(snapshot, self, config)) {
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
            if (!shouldUseIntel(snapshot, self, config)) {
                return null;
            }
            String target = chooseIntelTarget(snapshot, self, config);
            if (target != null) {
                return ActionCommand.useResource("INTEL", target);
            }
        }
        return null;
    }

    private boolean shouldUseIceBoxNow(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        double tempoSafeThreshold = Math.min(config.iceBoxFreshnessThreshold, 88.0D);
        if (self.getFreshness() <= tempoSafeThreshold) {
            return true;
        }
        if (snapshot.getRound() >= config.hardDeliveryClosureRound
                && self.getFreshness() < config.iceBoxFreshnessThreshold) {
            return true;
        }
        if (snapshot.getDurationRound() > 0
                && snapshot.getDurationRound() - snapshot.getRound() <= 90
                && self.getFreshness() < config.iceBoxFreshnessThreshold) {
            return true;
        }
        return hasActiveHotWeather(snapshot)
                && self.getFreshness() <= Math.min(config.iceBoxFreshnessThreshold, 92.0D);
    }

    private boolean hasActiveHotWeather(GameSnapshot snapshot) {
        for (JSONObject weather : snapshot.getActiveWeather()) {
            String type = upper(weather == null ? null : weather.getString("type"));
            String region = upper(weather == null ? null : weather.getString("region"));
            if ("HOT".equals(type) || "HOT".equals(region)) {
                return true;
            }
        }
        return false;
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
        if (self.getTaskScore() >= deliveryClosureScore(config)
                && hasReachableDeliveryPath(snapshot, self, config)
                && hasNearbyOpponentAtCurrentResource(snapshot, self)) {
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

    ActionCommand claimFreshnessResourceAtCurrentNode(GameSnapshot snapshot, PlayerState self,
                                                      L5StrategyConfig config,
                                                      WindowObjectiveMemory windowMemory) {
        if (self.hasResource("ICE_BOX")
                || self.getFreshness() >= config.iceBoxFreshnessThreshold
                || snapshot.getRound() >= config.hardDeliveryClosureRound) {
            return null;
        }
        if (shouldSkipEarlyFreshnessContestForTaskTempo(snapshot, self, config)) {
            return null;
        }
        JSONObject node = snapshot.node(self.getCurrentNodeId());
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        if (stock == null
                || stock.getIntValue("ICE_BOX") <= 0
                || (windowMemory != null && windowMemory.shouldAvoidResource(self.getCurrentNodeId(), "ICE_BOX"))) {
            return null;
        }
        return ActionCommand.claimResource(self.getCurrentNodeId(), "ICE_BOX");
    }

    private boolean shouldHoldHorseForReachableTaskStart(GameSnapshot snapshot, PlayerState self,
                                                         L5StrategyConfig config) {
        if (self.getTaskScore() >= taskScoreTarget(config)
                || (!self.hasResource("FAST_HORSE") && !self.hasResource("SHORT_HORSE"))) {
            return false;
        }
        for (JSONObject task : snapshot.getTasks()) {
            if (!isReachableOpenHorseTask(snapshot, self, task)) {
                continue;
            }
            int distance = shortestRouteDistance(snapshot, self.getCurrentNodeId(), task.getString("nodeId"));
            if (distance == Integer.MAX_VALUE || distance > Math.max(45, config.maxObjectiveDetourCost / 8)) {
                continue;
            }
            int expireRound = task.getIntValue("expireRound");
            int estimatedActionRound = snapshot.getRound() + Math.max(0, distance) + taskActionRounds(task);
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
                || self.getTaskScore() >= deliveryClosureScore(config)
                || snapshot.getRound() >= config.hardDeliveryClosureRound) {
            return null;
        }
        String currentNodeId = self.getCurrentNodeId();
        if (windowMemory != null
                && windowMemory.hasResourceDrawAtNode(currentNodeId)
                && hasUrgentReachableTask(snapshot, self)) {
            return null;
        }
        if (shouldRushEarlyHorseTask(snapshot, self)) {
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

    private boolean shouldRushEarlyHorseTask(GameSnapshot snapshot, PlayerState self) {
        if (self.getTaskScore() > 0
                || snapshot.getRound() < 100
                || snapshot.getRound() > 160) {
            return false;
        }
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || !"T06".equals(task.getString("taskTemplateId"))
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")
                    || !task.getBooleanValue("active")) {
                continue;
            }
            int distance = snapshot.hopDistance(self.getCurrentNodeId(), task.getString("nodeId"));
            return distance != Integer.MAX_VALUE && distance <= 2;
        }
        return false;
    }

    private boolean shouldSkipPermitForMainlineSpeedRace(GameSnapshot snapshot, PlayerState self) {
        if (self.getTaskScore() < 30
                || self.getTaskScore() >= 60
                || (!self.hasResource("FAST_HORSE")
                && !self.hasResource("SHORT_HORSE")
                && !self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED"))) {
            return false;
        }
        return hasReachableOpenTaskWithScore(snapshot, self, 20, 2);
    }

    private boolean shouldPreferSpeedForDockDetour(GameSnapshot snapshot, PlayerState self, JSONObject stock) {
        if (self.getTaskScore() < 30
                || self.getTaskScore() >= 60
                || stock.getIntValue("FAST_HORSE") <= 0
                || self.hasResource("FAST_HORSE")
                || self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED")) {
            return false;
        }
        return hasOpenDockTaskNear(snapshot, self, 3);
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

    private boolean hasOpenDockTaskNear(GameSnapshot snapshot, PlayerState self, int maxHops) {
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")
                    || !task.getBooleanValue("active")) {
                continue;
            }
            int distance = snapshot.hopDistance(self.getCurrentNodeId(), task.getString("nodeId"));
            if (distance == Integer.MAX_VALUE || distance > maxHops) {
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

    private boolean shouldSkipEarlyFreshnessContestForTaskTempo(GameSnapshot snapshot, PlayerState self,
                                                                L5StrategyConfig config) {
        if (self.getTaskScore() >= 30 || snapshot.getRound() >= 180) {
            return false;
        }
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null
                || opponent.isDelivered()
                || opponent.isRetired()
                || (!self.getCurrentNodeId().equals(opponent.getCurrentNodeId())
                && !self.getCurrentNodeId().equals(opponent.getNextNodeId()))) {
            return false;
        }
        return hasReachableOpenTaskWithScore(snapshot, self, 20, 2);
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
            String nodeId = bestTask.getString("nodeId");
            if (isSafeIntelTarget(snapshot, self, nodeId)) {
                return nodeId;
            }
        }
        if (!config.gateNodeId.equals(self.getCurrentNodeId())
                && snapshot.isNode(config.gateNodeId)
                && isSafeIntelTarget(snapshot, self, config.gateNodeId)) {
            return config.gateNodeId;
        }
        for (String target : config.squadScoutTargets) {
            if (!target.equals(self.getCurrentNodeId())
                    && snapshot.isNode(target)
                    && isSafeIntelTarget(snapshot, self, target)) {
                return target;
            }
        }
        return null;
    }

    private boolean shouldUseIntel(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        return self.getTaskScore() < taskScoreTarget(config)
                && snapshot.getRound() < config.latestTaskRound;
    }

    private boolean isSafeIntelTarget(GameSnapshot snapshot, PlayerState self, String targetNodeId) {
        return hasText(targetNodeId)
                && !targetNodeId.equals(self.getCurrentNodeId())
                && snapshot.isNode(targetNodeId)
                && shortestRouteDistance(snapshot, self.getCurrentNodeId(), targetNodeId) <= INTEL_MAX_TARGET_DISTANCE;
    }

    private int shortestRouteDistance(GameSnapshot snapshot, String fromNodeId, String targetNodeId) {
        if (!hasText(fromNodeId) || !hasText(targetNodeId)) {
            return Integer.MAX_VALUE;
        }
        PriorityQueue<NodeDistance> queue = new PriorityQueue<>(Comparator.comparingInt(item -> item.distance));
        Map<String, Integer> best = new HashMap<>();
        queue.add(new NodeDistance(fromNodeId, 0));
        best.put(fromNodeId, 0);
        while (!queue.isEmpty()) {
            NodeDistance current = queue.poll();
            if (current.distance > best.getOrDefault(current.nodeId, Integer.MAX_VALUE)) {
                continue;
            }
            if (current.nodeId.equals(targetNodeId)) {
                return current.distance;
            }
            for (GameSnapshot.EdgeInfo edge : snapshot.edgesFrom(current.nodeId)) {
                int nextDistance = current.distance + Math.max(1, edge.getDistance());
                if (nextDistance >= best.getOrDefault(edge.getToNodeId(), Integer.MAX_VALUE)) {
                    continue;
                }
                best.put(edge.getToNodeId(), nextDistance);
                queue.add(new NodeDistance(edge.getToNodeId(), nextDistance));
            }
        }
        return Integer.MAX_VALUE;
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
            if (shouldSkipResourceForDeliveryClosure(snapshot, self, config, resourceType)) {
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
        if (self.getTaskScore() > 0
                && snapshot.getRound() < config.hardDeliveryClosureRound
                && hasReachableDeliveryPath(snapshot, self, config)) {
            return true;
        }
        return self.getTaskScore() < taskScoreTarget(config)
                && snapshot.getRound() < config.hardDeliveryClosureRound
                && hasUrgentReachableTask(snapshot, self);
    }

    private boolean hasReachableDeliveryPath(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        String target = self.isVerified() ? config.terminalNodeId : config.gateNodeId;
        return target != null
                && !target.equals(self.getCurrentNodeId())
                && snapshot.hopDistance(self.getCurrentNodeId(), target) != Integer.MAX_VALUE;
    }

    private boolean hasNearbyOpponentAtCurrentResource(GameSnapshot snapshot, PlayerState self) {
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null || opponent.isDelivered() || opponent.isRetired()) {
            return false;
        }
        String current = self.getCurrentNodeId();
        return current != null
                && (current.equals(opponent.getCurrentNodeId()) || current.equals(opponent.getNextNodeId()));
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
        if (hasReachableOpenHorseTask(snapshot, self)) {
            return false;
        }
        if (snapshot.getRound() < config.hardDeliveryClosureRound
                && self.getTaskScore() < taskScoreTarget(config)
                && hasLocalSpeedResource(snapshot, self)) {
            return false;
        }
        if (self.getTaskScore() >= taskScoreTarget(config)
                || !hasReachableOpenTaskWithScore(snapshot, self, 20, 2)) {
            return false;
        }
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null || opponent.isDelivered() || opponent.isRetired()) {
            return false;
        }
        for (JSONObject task : snapshot.getTasks()) {
            if (!isOpenTaskWithMinimumScore(task, 20)) {
                continue;
            }
            String nodeId = task.getString("nodeId");
            int selfDistance = snapshot.hopDistance(self.getCurrentNodeId(), nodeId);
            if (selfDistance == Integer.MAX_VALUE || selfDistance > 2) {
                continue;
            }
            int opponentDistance = snapshot.hopDistance(opponent.getCurrentNodeId(), nodeId);
            String opponentNext = opponent.getNextNodeId();
            if (opponentNext != null && !opponentNext.trim().isEmpty()) {
                opponentDistance = Math.min(opponentDistance, snapshot.hopDistance(opponentNext, nodeId));
            }
            if (opponentDistance != Integer.MAX_VALUE && opponentDistance <= selfDistance + 1) {
                return true;
            }
        }
        return false;
    }

    private boolean hasLocalSpeedResource(GameSnapshot snapshot, PlayerState self) {
        JSONObject node = snapshot.node(self.getCurrentNodeId());
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        return stock != null
                && (stock.getIntValue("FAST_HORSE") > 0 || stock.getIntValue("SHORT_HORSE") > 0);
    }

    private boolean hasReachableOpenHorseTask(GameSnapshot snapshot, PlayerState self) {
        for (JSONObject task : snapshot.getTasks()) {
            if (isReachableOpenHorseTask(snapshot, self, task)) {
                return true;
            }
        }
        return false;
    }

    private boolean isSpeedResource(String resourceType) {
        return "FAST_HORSE".equals(resourceType) || "SHORT_HORSE".equals(resourceType);
    }

    private int taskScoreTarget(L5StrategyConfig config) {
        return Math.max(0, config.targetTaskScoreBeforeDelivery);
    }

    private int deliveryClosureScore(L5StrategyConfig config) {
        return Math.max(0, config.minTaskScoreBeforeDeliveryClosure);
    }

    private boolean shouldSkipResourceForDeliveryClosure(GameSnapshot snapshot, PlayerState self,
                                                         L5StrategyConfig config, String resourceType) {
        if (self.getTaskScore() < deliveryClosureScore(config) || !hasReachableDeliveryPath(snapshot, self, config)) {
            return false;
        }
        return !"ICE_BOX".equals(resourceType) && !isSpeedResource(resourceType);
    }

    private boolean shouldPreserveHorseForWindowTask(GameSnapshot snapshot, PlayerState self, String resourceType) {
        if (!"FAST_HORSE".equals(resourceType) && !"SHORT_HORSE".equals(resourceType)) {
            return false;
        }
        if (snapshot.getRound() < 60 || snapshot.getRound() >= 180) {
            return false;
        }
        return hasOpenHorseTaskAtCurrentNode(snapshot, self) || hasOpenDockTaskNear(snapshot, self, 1);
    }

    private boolean hasReachableOpenTaskWithScore(GameSnapshot snapshot, PlayerState self, int minimumScore,
                                                  int maxHops) {
        for (JSONObject task : snapshot.getTasks()) {
            if (!isOpenTaskWithMinimumScore(task, minimumScore)) {
                continue;
            }
            int distance = snapshot.hopDistance(self.getCurrentNodeId(), task.getString("nodeId"));
            if (distance != Integer.MAX_VALUE && distance <= maxHops) {
                return true;
            }
        }
        return false;
    }

    private boolean isOpenTaskWithMinimumScore(JSONObject task, int minimumScore) {
        return task != null
                && task.getIntValue("score") >= minimumScore
                && task.getBooleanValue("active")
                && !task.getBooleanValue("completed")
                && !task.getBooleanValue("failed");
    }

    private String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase();
    }

    private static class NodeDistance {
        private final String nodeId;
        private final int distance;

        private NodeDistance(String nodeId, int distance) {
            this.nodeId = nodeId;
            this.distance = distance;
        }
    }
}

