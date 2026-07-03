package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;

class TaskPlanner {
    ActionCommand planAtCurrentNode(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                    WindowObjectiveMemory windowMemory) {
        return planAtCurrentNode(snapshot, self, config, windowMemory, false);
    }

    ActionCommand planTimedAtCurrentNode(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                         WindowObjectiveMemory windowMemory) {
        return planAtCurrentNode(snapshot, self, config, windowMemory, true);
    }

    private ActionCommand planAtCurrentNode(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                            WindowObjectiveMemory windowMemory, boolean timedOnly) {
        if (config.terminalNodeId.equals(self.getCurrentNodeId())) {
            return null;
        }
        if (snapshot.isRushPhase() || self.isVerified() || self.getTaskScore() >= taskScoreTarget(config)) {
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
                .filter(item -> !timedOnly || item.getIntValue("expireRound") > snapshot.getRound())
                .filter(item -> hasEnoughTime(snapshot, item, 0))
                .filter(item -> taskStartCostReady(item, self))
                .filter(this::isDirectClaimTask)
                .filter(item -> !OpponentProcessAwareness.opponentProcessingTask(snapshot, item))
                .filter(item -> !shouldSkipLowOddsCurrentTaskRace(snapshot, self, config, item))
                .filter(item -> !shouldSkipCurrentTaskByRound(snapshot, self, config, item))
                .filter(item -> !shouldSkipCurrentNonPreferredRouteBucket(snapshot, self, config, item))
                .filter(item -> windowMemory == null || !windowMemory.shouldAvoidTask(item.getString("taskId")))
                .max(Comparator.comparingInt(item -> item.getIntValue("score")));
        return task.map(item -> ActionCommand.claimTask(item.getString("taskId"))).orElse(null);
    }

    String bestDetourTarget(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                            WindowObjectiveMemory windowMemory) {
        if (snapshot.isRushPhase()
                || self.isVerified()
                || snapshot.getRound() >= config.latestTaskRound
                || self.getTaskScore() >= taskScoreTarget(config)) {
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
            if (OpponentProcessAwareness.opponentProcessingTask(snapshot, task)) {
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
        int estimatedActionRound = snapshot.getRound() + Math.max(0, travelHops) + 1 + taskActionRounds(task);
        return estimatedActionRound < expireRound;
    }

    private int taskActionRounds(JSONObject task) {
        int configured = task == null ? 0 : Math.max(task.getIntValue("processRound"),
                Math.max(task.getIntValue("processRounds"), task.getIntValue("durationRounds")));
        return Math.max(1, configured);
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

    private boolean taskStartCostReady(JSONObject task, PlayerState self) {
        if (!requiresHorseResource(task)) {
            return true;
        }
        return self.hasResource("FAST_HORSE") || self.hasResource("SHORT_HORSE");
    }

    private boolean requiresHorseResource(JSONObject task) {
        if (task == null) {
            return false;
        }
        return "T06".equals(task.getString("taskTemplateId"))
                || "WIN_HORSE_WINDOW".equals(task.getString("processType"));
    }

    private boolean shouldSkipCurrentNonPreferredRouteBucket(GameSnapshot snapshot, PlayerState self,
                                                             L5StrategyConfig config, JSONObject task) {
        if (!shouldPreferRouteBucket(self, config) || isPreferredRouteBucket(task, config)) {
            return false;
        }
        for (JSONObject candidate : snapshot.getTasks()) {
            if (taskIsOpenForObjective(candidate, self) && isPreferredRouteBucket(candidate, config)) {
                return true;
            }
        }
        return false;
    }

    private boolean shouldPreferRouteBucket(PlayerState self, L5StrategyConfig config) {
        return config.preferredTaskRouteBuckets != null
                && !config.preferredTaskRouteBuckets.isEmpty()
                && self.getTaskScore() < config.preferredRouteTaskScoreThreshold;
    }

    private boolean shouldSkipCurrentTaskByRound(GameSnapshot snapshot, PlayerState self,
                                                 L5StrategyConfig config, JSONObject task) {
        if (snapshot.getRound() < config.latestTaskRound) {
            return false;
        }
        return !isSafeLateCurrentTask(snapshot, self, config, task);
    }

    private boolean shouldSkipLowOddsCurrentTaskRace(GameSnapshot snapshot, PlayerState self,
                                                     L5StrategyConfig config, JSONObject task) {
        if (task == null
                || self.getFreshness() >= 80.0D
                || self.getTaskScore() < Math.max(120, config.minTaskScoreBeforeDeliveryClosure)
                || self.getTaskScore() >= taskScoreTarget(config)
                || !opponentCommittedToCurrentTaskNode(snapshot, self, task)) {
            return false;
        }
        return hasReachableDeliveryPath(snapshot, self, config);
    }

    private boolean opponentCommittedToCurrentTaskNode(GameSnapshot snapshot, PlayerState self, JSONObject task) {
        PlayerState opponent = snapshot.getOpponent();
        String nodeId = task.getString("nodeId");
        if (opponent == null || nodeId == null || !nodeId.equals(self.getCurrentNodeId())) {
            return false;
        }
        return nodeId.equals(opponent.getCurrentNodeId()) || nodeId.equals(opponent.getNextNodeId());
    }

    private boolean hasReachableDeliveryPath(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        String target = self.isVerified() ? config.terminalNodeId : config.gateNodeId;
        return target != null
                && !target.equals(self.getCurrentNodeId())
                && snapshot.hopDistance(self.getCurrentNodeId(), target) != Integer.MAX_VALUE;
    }

    private boolean isSafeLateCurrentTask(GameSnapshot snapshot, PlayerState self,
                                          L5StrategyConfig config, JSONObject task) {
        return snapshot.getRound() < config.rushMinRound + 80
                && task != null
                && task.getIntValue("score") >= 20
                && self.getTaskScore() + task.getIntValue("score") <= taskScoreTarget(config) + 15;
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
}
