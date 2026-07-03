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
                .filter(item -> taskStartCostReady(snapshot, item, self, windowMemory))
                .filter(this::isDirectClaimTask)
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

    boolean taskStartCostReady(GameSnapshot snapshot, JSONObject task, PlayerState self,
                               WindowObjectiveMemory windowMemory) {
        if (!requiresHorseResource(task)
                && !looksLikeHorseTaskAfterLostSpeedContest(snapshot, task, self, windowMemory)) {
            return true;
        }
        return self.hasResource("FAST_HORSE") || self.hasResource("SHORT_HORSE");
    }

    boolean taskStartCostCanBePrepared(GameSnapshot snapshot, JSONObject task, PlayerState self,
                                       WindowObjectiveMemory windowMemory) {
        if (taskStartCostReady(snapshot, task, self, windowMemory)) {
            return true;
        }
        JSONObject node = snapshot == null || self == null ? null : snapshot.node(self.getCurrentNodeId());
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        if (stock == null) {
            return false;
        }
        boolean canClaimFastHorse = stock.getIntValue("FAST_HORSE") > 0
                && (windowMemory == null || !windowMemory.shouldAvoidResource(self.getCurrentNodeId(), "FAST_HORSE"));
        boolean canClaimShortHorse = stock.getIntValue("SHORT_HORSE") > 0
                && (windowMemory == null || !windowMemory.shouldAvoidResource(self.getCurrentNodeId(), "SHORT_HORSE"));
        return canClaimFastHorse || canClaimShortHorse;
    }

    private boolean requiresHorseResource(JSONObject task) {
        if (task == null) {
            return false;
        }
        return "T06".equals(task.getString("taskTemplateId"))
                || "WIN_HORSE_WINDOW".equals(task.getString("processType"));
    }

    private boolean looksLikeHorseTaskAfterLostSpeedContest(GameSnapshot snapshot, JSONObject task, PlayerState self,
                                                            WindowObjectiveMemory windowMemory) {
        if (snapshot == null
                || task == null
                || self == null
                || windowMemory == null
                || self.hasResource("FAST_HORSE")
                || self.hasResource("SHORT_HORSE")
                || !"CLAIM_TASK".equals(task.getString("processType"))
                || !Objects.equals(self.getCurrentNodeId(), task.getString("nodeId"))
                || !windowMemory.shouldAvoidSpeedResourceAtNode(self.getCurrentNodeId())) {
            return false;
        }
        JSONObject node = snapshot.node(self.getCurrentNodeId());
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        return stock == null || (stock.getIntValue("FAST_HORSE") <= 0 && stock.getIntValue("SHORT_HORSE") <= 0);
    }

    private boolean shouldSkipCurrentNonPreferredRouteBucket(GameSnapshot snapshot, PlayerState self,
                                                             L5StrategyConfig config, JSONObject task) {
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

    private boolean isSafeLateCurrentTask(GameSnapshot snapshot, PlayerState self,
                                          L5StrategyConfig config, JSONObject task) {
        return snapshot.getRound() < config.rushMinRound + 80
                && task != null
                && task.getIntValue("score") >= 20
                && self.getTaskScore() + task.getIntValue("score") <= taskScoreTarget(config) + 15;
    }

    private int taskScoreTarget(L5StrategyConfig config) {
        return Math.max(0, config.targetTaskScoreBeforeDelivery);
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

