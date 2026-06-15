package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

class MainConvoyPlanner {
    private static final int DELIVERY_CLOSURE_HOP_LIMIT = 2;

    private final ResourcePlanner resourcePlanner;
    private final TaskPlanner taskPlanner;
    private final ProcessPlanner processPlanner;
    private final RushPlanner rushPlanner;
    private final GuardPlanner guardPlanner;
    private final RoutePlanner routePlanner;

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
            if (shouldDelayFinishForTaskScore(snapshot, self, config)) {
                return routeForMoreTaskScore(snapshot, self, config, windowMemory);
            }
            return gateVerifyAction(snapshot, self, config);
        }
        if (config.terminalNodeId.equals(self.getCurrentNodeId()) && self.isVerified()) {
            if (!shouldDelayFinishForTaskScore(snapshot, self, config)) {
                return ActionCommand.deliver();
            }
            return routeForMoreTaskScore(snapshot, self, config, windowMemory);
        }

        ActionCommand timedTask = taskPlanner.planTimedAtCurrentNode(snapshot, self, config, windowMemory);
        if (timedTask != null) {
            return timedTask;
        }

        ActionCommand lateGameClosure = lateGameClosureAction(snapshot, self, config);
        if (lateGameClosure != null) {
            return lateGameClosure;
        }

        ActionCommand deliveryClosure = deliveryClosureAction(snapshot, self, config);
        if (deliveryClosure != null) {
            return deliveryClosure;
        }

        ActionCommand task = taskPlanner.planAtCurrentNode(snapshot, self, config, windowMemory);
        if (task != null) {
            return task;
        }

        ActionCommand resource = resourcePlanner.plan(snapshot, self, config, windowMemory);
        if (resource != null) {
            return resource;
        }

        ActionCommand process = processPlanner.plan(snapshot, self, config);
        if (process != null) {
            return process;
        }

        ActionCommand rush = rushPlanner.plan(snapshot, self, config);
        if (rush != null) {
            return rush;
        }

        String target = routePlanner.chooseTarget(snapshot, self, config, windowMemory);
        String nextHop = routePlanner.nextHop(snapshot, self.getCurrentNodeId(), target, config);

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

    private ActionCommand lateGameClosureAction(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (!shouldStartDeliveryClosure(snapshot, self, config)) {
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

    private ActionCommand deliveryClosureAction(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (!shouldCloseDeliveryLoop(snapshot, self, config)) {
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

    private boolean shouldCloseDeliveryLoop(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (!shouldStartDeliveryClosure(snapshot, self, config)) {
            return false;
        }
        String target = self.isVerified() ? config.terminalNodeId : config.gateNodeId;
        int distance = snapshot.hopDistance(self.getCurrentNodeId(), target);
        return distance > 0 && distance <= DELIVERY_CLOSURE_HOP_LIMIT;
    }

    private boolean shouldStartDeliveryClosure(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (snapshot.getRound() >= config.hardDeliveryClosureRound) {
            return true;
        }
        if (shouldDelayFinishForTaskScore(snapshot, self, config)) {
            return false;
        }
        return snapshot.isRushPhase() || snapshot.getRound() >= config.deliveryClosureRound;
    }

    private boolean shouldDelayFinishForTaskScore(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        return self.getTaskScore() < config.minTaskScoreBeforeDeliveryClosure
                && snapshot.getRound() < config.hardDeliveryClosureRound
                && hasReachableScoreTask(snapshot, self, config);
    }

    private ActionCommand routeForMoreTaskScore(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                                WindowObjectiveMemory windowMemory) {
        String target = routePlanner.chooseTarget(snapshot, self, config, windowMemory);
        String nextHop = routePlanner.nextHop(snapshot, self.getCurrentNodeId(), target, config);
        if (nextHop == null) {
            return ActionCommand.waitAction();
        }
        if (snapshot.isObstacle(nextHop)) {
            return ActionCommand.clear(nextHop);
        }
        return ActionCommand.move(nextHop);
    }

    private boolean hasReachableScoreTask(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")
                    || (task.containsKey("active") && !task.getBooleanValue("active"))
                    || (task.getIntValue("ownerPlayerId") != 0
                    && task.getIntValue("ownerPlayerId") != self.getPlayerId())
                    || !isScoreTask(task)) {
                continue;
            }
            String nodeId = task.getString("nodeId");
            if (!hasText(nodeId)) {
                continue;
            }
            int distance = snapshot.hopDistance(self.getCurrentNodeId(), nodeId);
            if (distance == Integer.MAX_VALUE) {
                continue;
            }
            int expireRound = task.getIntValue("expireRound");
            int estimatedActionRound = snapshot.getRound() + distance + 1;
            if (expireRound > 0 && estimatedActionRound + config.taskExpireSafetyRounds >= expireRound) {
                continue;
            }
            return true;
        }
        return false;
    }

    private boolean isScoreTask(JSONObject task) {
        String processType = task.getString("processType");
        return processType == null
                || processType.trim().isEmpty()
                || (!"RUSH_VERIFY_GATE".equals(processType)
                && !"DELIVER_FRESHNESS_CHECK".equals(processType));
    }

    private ActionCommand gateVerifyAction(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        ActionCommand verify = ActionCommand.verifyGate(config.gateNodeId);
        if (rushPlanner.shouldBindBreakOrder(snapshot, self, config, "VERIFY_GATE")) {
            verify.withRushTactic("BREAK_ORDER");
        }
        return verify;
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
