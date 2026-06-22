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
        return planAtCurrentNode(snapshot, self, config, windowMemory, false);
    }

    ActionCommand planTimedAtCurrentNode(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                                         WindowObjectiveMemory windowMemory) {
        return planAtCurrentNode(snapshot, self, config, windowMemory, true);
    }

    private ActionCommand planAtCurrentNode(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                                            WindowObjectiveMemory windowMemory, boolean timedOnly) {
        if (config.terminalNodeId.equals(self.getCurrentNodeId())) {
            return null;
        }
        if (shouldStopTakingTask(snapshot, self, config)) {
            return null;
        }
        if (opponentIsBusyAtSameNode(snapshot, self)) {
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
                .filter(item -> !shouldSkipCurrentNonPreferredRouteBucket(snapshot, self, config, item))
                .filter(item -> windowMemory == null || !windowMemory.shouldAvoidTask(item.getString("taskId")))
                .max(Comparator.comparingInt(item -> item.getIntValue("score")));
        return task.map(item -> ActionCommand.claimTask(item.getString("taskId"))).orElse(null);
    }

    String bestDetourTarget(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                            WindowObjectiveMemory windowMemory) {
        if (snapshot.isRushPhase()
                || snapshot.getRound() >= config.latestTaskRound
                || self.getTaskScore() >= taskScoreTarget(config)
                || self.isVerified()) {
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
            if (shouldSkipCurrentNonPreferredRouteBucket(snapshot, self, config, task)) {
                continue;
            }
            if (windowMemory != null && windowMemory.shouldAvoidTask(task.getString("taskId"))) {
                continue;
            }
            String nodeId = task.getString("nodeId");
            if (nodeId == null || nodeId.equals(self.getCurrentNodeId())) {
                continue;
            }
            if (isBehindMainLine(self.getCurrentNodeId(), nodeId)) {
                continue;
            }
            int toTask = snapshot.hopDistance(self.getCurrentNodeId(), nodeId);
            int taskToGate = snapshot.hopDistance(nodeId, mainTarget);
            if (toTask == Integer.MAX_VALUE || taskToGate == Integer.MAX_VALUE || direct == Integer.MAX_VALUE) {
                continue;
            }
            if (isBacktrackingTask(snapshot, self.getCurrentNodeId(), nodeId, mainTarget)) {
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

    private boolean isBacktrackingTask(GameSnapshot snapshot, String currentNodeId, String taskNodeId,
                                       String mainTarget) {
        if (currentNodeId == null || taskNodeId == null || currentNodeId.equals(taskNodeId)) {
            return false;
        }
        return snapshot.path(taskNodeId, mainTarget, true, true).contains(currentNodeId);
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

    private boolean opponentIsBusyAtSameNode(GameSnapshot snapshot, PlayerState self) {
        PlayerState opponent = snapshot.getOpponent();
        return opponent != null
                && self.getCurrentNodeId() != null
                && self.getCurrentNodeId().equals(opponent.getCurrentNodeId())
                && opponent.isBusy();
    }

    private boolean shouldSkipCurrentNonPreferredRouteBucket(GameSnapshot snapshot, PlayerState self,
                                                             L4StrategyConfig config, JSONObject task) {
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

    private boolean shouldPreferRouteBucket(PlayerState self, L4StrategyConfig config) {
        return config.preferredTaskRouteBuckets != null
                && !config.preferredTaskRouteBuckets.isEmpty()
                && self.getTaskScore() < config.preferredRouteTaskScoreThreshold;
    }

    private boolean shouldStopTakingTask(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config) {
        return snapshot.isRushPhase()
                || self.isVerified()
                || snapshot.getRound() >= config.latestTaskRound
                || self.getTaskScore() >= taskScoreTarget(config);
    }

    private int taskScoreTarget(L4StrategyConfig config) {
        return Math.max(config.minTaskScoreBeforeDeliveryClosure, config.targetTaskScoreBeforeDelivery);
    }

    private boolean isPreferredRouteBucket(JSONObject task, L4StrategyConfig config) {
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
