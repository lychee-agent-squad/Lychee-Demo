package com.huawei.game.client.l4.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l4.config.L4StrategyConfig;
import com.huawei.game.client.l4.model.ActionCommand;
import com.huawei.game.client.l4.model.GameSnapshot;
import com.huawei.game.client.l4.model.PlayerState;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;

class ResourcePlanner {
    private static final int URGENT_TASK_WINDOW_ROUNDS = 120;
    private static final int INTEL_MAX_TARGET_DISTANCE = 15;

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                       WindowObjectiveMemory windowMemory) {
        ActionCommand heldResource = planHeldResource(snapshot, self, config);
        if (heldResource != null) {
            return heldResource;
        }
        return claimBestResourceAtCurrentNode(snapshot, self, config, windowMemory);
    }

    ActionCommand planHeldResource(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config) {
        if (self.hasResource("ICE_BOX") && self.getFreshness() < config.iceBoxFreshnessThreshold) {
            return ActionCommand.useResource("ICE_BOX");
        }
        if (!self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED")) {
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
            if (self.getTaskScore() < taskScoreTarget(config)
                    && snapshot.getRound() < config.hardDeliveryClosureRound
                    && hasReachableOpenTask(snapshot, self)) {
                return null;
            }
            String target = chooseIntelTarget(snapshot, self, config);
            if (target != null) {
                return ActionCommand.useResource("INTEL", target);
            }
        }
        return null;
    }

    ActionCommand claimSpeedResourceAtCurrentNode(GameSnapshot snapshot, PlayerState self,
                                                  WindowObjectiveMemory windowMemory) {
        JSONObject node = snapshot.node(self.getCurrentNodeId());
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        if (stock == null || stock.isEmpty()
                || self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED")
                || self.hasResource("FAST_HORSE")
                || self.hasResource("SHORT_HORSE")) {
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

    private String chooseIntelTarget(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config) {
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

    private boolean shouldUseIntel(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config) {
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
                                                        L4StrategyConfig config,
                                                        WindowObjectiveMemory windowMemory) {
        if (config.terminalNodeId.equals(self.getCurrentNodeId())) {
            return null;
        }
        if (opponentIsProcessingSameNode(snapshot, self)) {
            return null;
        }
        if (windowMemory != null
                && windowMemory.hasResourceDrawAtNode(self.getCurrentNodeId())
                && hasUrgentReachableTask(snapshot, self)) {
            return null;
        }
        if (self.getTaskScore() < taskScoreTarget(config) && hasReachableOpenTask(snapshot, self)) {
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
            if (shouldSkipLowTempoResource(snapshot, self, config, windowMemory, resourceType)) {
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

    private boolean shouldSkipLowTempoResource(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                                               WindowObjectiveMemory windowMemory, String resourceType) {
        if (!"ICE_BOX".equals(resourceType) && !"INTEL".equals(resourceType) && !"BOAT_RIGHT".equals(resourceType)) {
            return false;
        }
        if (self.getTaskScore() >= taskScoreTarget(config)) {
            return false;
        }
        if (snapshot.getRound() >= 140) {
            return true;
        }
        if (windowMemory != null
                && (windowMemory.hasResourceDrawAtNode(self.getCurrentNodeId())
                || windowMemory.hasResolvedResourceAtNode(self.getCurrentNodeId()))
                && snapshot.getRound() >= 100) {
            return true;
        }
        return snapshot.getRound() < config.hardDeliveryClosureRound && hasUrgentReachableTask(snapshot, self);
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

    private boolean hasReachableOpenTask(GameSnapshot snapshot, PlayerState self) {
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || !task.getBooleanValue("active")
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")
                    || self.getCurrentNodeId().equals(task.getString("nodeId"))) {
                continue;
            }
            String nodeId = task.getString("nodeId");
            if (nodeId == null || nodeId.trim().isEmpty()) {
                continue;
            }
            int distance = snapshot.hopDistance(self.getCurrentNodeId(), nodeId);
            if (distance == Integer.MAX_VALUE) {
                continue;
            }
            int expireRound = task.getIntValue("expireRound");
            if (expireRound > 0 && snapshot.getRound() + distance + 1 >= expireRound) {
                continue;
            }
            return true;
        }
        return false;
    }

    private boolean opponentIsProcessingSameNode(GameSnapshot snapshot, PlayerState self) {
        PlayerState opponent = snapshot.getOpponent();
        return opponent != null
                && self.getCurrentNodeId() != null
                && self.getCurrentNodeId().equals(opponent.getCurrentNodeId())
                && opponent.isBusy();
    }

    private int taskScoreTarget(L4StrategyConfig config) {
        return Math.max(config.minTaskScoreBeforeDeliveryClosure, config.targetTaskScoreBeforeDelivery);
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
