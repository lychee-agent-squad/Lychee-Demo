package com.huawei.game.client.l4.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l4.config.L4StrategyConfig;
import com.huawei.game.client.l4.model.ActionCommand;
import com.huawei.game.client.l4.model.GameSnapshot;
import com.huawei.game.client.l4.model.PlayerState;

import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;

class TaskPlanner {
    ActionCommand planAtCurrentNode(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                                    WindowObjectiveMemory windowMemory) {
        if (config.terminalNodeId.equals(self.getCurrentNodeId())) {
            return null;
        }
        if (opponentIsAtSameNode(snapshot, self)) {
            return null;
        }
        Optional<JSONObject> task = snapshot.getTasks()
                .stream()
                .filter(item -> Objects.equals(self.getCurrentNodeId(), item.getString("nodeId")))
                .filter(item -> !item.containsKey("active") || item.getBooleanValue("active"))
                .filter(item -> !item.getBooleanValue("completed"))
                .filter(item -> !item.getBooleanValue("failed"))
                .filter(item -> item.getIntValue("ownerPlayerId") == 0
                        || item.getIntValue("ownerPlayerId") == self.getPlayerId())
                .filter(item -> item.getDoubleValue("requiredFreshness") <= 0.0D
                        || self.getFreshness() >= item.getDoubleValue("requiredFreshness"))
                .filter(item -> hasEnoughTime(snapshot, item, 0))
                .filter(this::isDirectClaimTask)
                .filter(item -> windowMemory == null || !windowMemory.shouldAvoidTask(item.getString("taskId")))
                .max(Comparator.comparingInt(item -> item.getIntValue("score")));
        return task.map(item -> ActionCommand.claimTask(item.getString("taskId"))).orElse(null);
    }

    String bestDetourTarget(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                            WindowObjectiveMemory windowMemory) {
        if (snapshot.isRushPhase() || self.isVerified()) {
            return null;
        }
        String mainTarget = config.gateNodeId;
        int direct = snapshot.hopDistance(self.getCurrentNodeId(), mainTarget);
        String bestNode = null;
        int bestScore = Integer.MIN_VALUE;
        for (JSONObject task : snapshot.getTasks()) {
            if (!taskIsOpenForObjective(task, self)) {
                continue;
            }
            if (windowMemory != null && windowMemory.shouldAvoidTask(task.getString("taskId"))) {
                continue;
            }
            String nodeId = task.getString("nodeId");
            if (nodeId == null || nodeId.equals(self.getCurrentNodeId())) {
                continue;
            }
            int toTask = snapshot.hopDistance(self.getCurrentNodeId(), nodeId);
            int taskToGate = snapshot.hopDistance(nodeId, mainTarget);
            if (toTask == Integer.MAX_VALUE || taskToGate == Integer.MAX_VALUE || direct == Integer.MAX_VALUE) {
                continue;
            }
            if (!hasEnoughTime(snapshot, task, toTask)) {
                continue;
            }
            int detour = toTask + taskToGate - direct;
            if (detour > config.maxTaskDetourHops) {
                continue;
            }
            int score = task.getIntValue("score") * 10 - detour * 8;
            if (score > bestScore) {
                bestScore = score;
                bestNode = nodeId;
            }
        }
        return bestNode;
    }

    private boolean taskIsOpenForObjective(JSONObject task, PlayerState self) {
        return task != null
                && (!task.containsKey("active") || task.getBooleanValue("active"))
                && !task.getBooleanValue("completed")
                && !task.getBooleanValue("failed")
                && (task.getIntValue("ownerPlayerId") == 0
                || task.getIntValue("ownerPlayerId") == self.getPlayerId())
                && isActionableObjectiveTask(task);
    }

    private boolean hasEnoughTime(GameSnapshot snapshot, JSONObject task, int travelHops) {
        int expireRound = task.getIntValue("expireRound");
        if (expireRound <= 0) {
            return true;
        }
        int estimatedActionRound = snapshot.getRound() + Math.max(0, travelHops) + 1;
        return estimatedActionRound < expireRound;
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

    private boolean opponentIsAtSameNode(GameSnapshot snapshot, PlayerState self) {
        PlayerState opponent = snapshot.getOpponent();
        return opponent != null
                && self.getCurrentNodeId() != null
                && self.getCurrentNodeId().equals(opponent.getCurrentNodeId());
    }
}
