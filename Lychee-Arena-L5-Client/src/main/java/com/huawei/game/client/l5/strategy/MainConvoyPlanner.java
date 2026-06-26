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
            ActionCommand scoreTaskRoute = routeForMoreTaskScore(snapshot, self, config, windowMemory);
            if (scoreTaskRoute != null) {
                return scoreTaskRoute;
            }
            return gateVerifyAction(snapshot, self, config);
        }
        if (config.terminalNodeId.equals(self.getCurrentNodeId()) && self.isVerified()) {
            return ActionCommand.deliver();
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
