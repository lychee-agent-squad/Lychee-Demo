package com.huawei.game.client.l4.strategy;

import com.huawei.game.client.l4.config.L4StrategyConfig;
import com.huawei.game.client.l4.model.ActionCommand;
import com.huawei.game.client.l4.model.GameSnapshot;
import com.huawei.game.client.l4.model.PlayerState;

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

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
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

        ActionCommand timedTask = taskPlanner.planTimedAtCurrentNode(snapshot, self, config, windowMemory);
        if (timedTask != null) {
            return timedTask;
        }

        ActionCommand task = taskPlanner.planAtCurrentNode(snapshot, self, config, windowMemory);
        if (task != null) {
            return task;
        }

        ActionCommand taskStartResource = resourcePlanner.claimTaskStartResourceAtCurrentNode(snapshot, self, windowMemory);
        if (taskStartResource != null) {
            return taskStartResource;
        }

        ActionCommand process = processPlanner.plan(snapshot, self, config);
        if (process != null) {
            return process;
        }

        ActionCommand strategicGuard = guardPlanner.plan(snapshot, self, config, null);
        if (strategicGuard != null) {
            return strategicGuard;
        }

        ActionCommand heldResource = resourcePlanner.planHeldResource(snapshot, self, config);
        if (heldResource != null) {
            return heldResource;
        }

        ActionCommand scoreTaskRoute = routeForMoreTaskScore(snapshot, self, config, windowMemory);
        if (scoreTaskRoute != null) {
            return scoreTaskRoute;
        }

        ActionCommand speedResource = resourcePlanner.claimSpeedResourceAtCurrentNode(snapshot, self, windowMemory);
        if (speedResource != null) {
            return speedResource;
        }

        ActionCommand deliveryClosure = deliveryClosureAction(snapshot, self, config, windowMemory);
        if (deliveryClosure != null) {
            return deliveryClosure;
        }

        ActionCommand resource = resourcePlanner.plan(snapshot, self, config, windowMemory);
        if (resource != null) {
            return resource;
        }

        ActionCommand preferredRoute = preferredRouteProgressAction(snapshot, self, config);
        if (preferredRoute != null) {
            return preferredRoute;
        }

        ActionCommand rush = rushPlanner.plan(snapshot, self, config);
        if (rush != null) {
            return rush;
        }

        String target = routePlanner.chooseTarget(snapshot, self, config, windowMemory);
        String nextHop = routePlanner.nextHop(snapshot, self.getCurrentNodeId(), target, config);

        ActionCommand guard = guardPlanner.plan(snapshot, self, config, nextHop);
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

    private ActionCommand deliveryClosureAction(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                                                WindowObjectiveMemory windowMemory) {
        if (!shouldCloseDeliveryLoop(snapshot, self, config, windowMemory)) {
            return null;
        }
        String target = self.isVerified() ? config.terminalNodeId : config.gateNodeId;
        String nextHop = routePlanner.nextHop(snapshot, self.getCurrentNodeId(), target, config);
        if (nextHop == null) {
            return null;
        }
        if (snapshot.hasActiveEnemyGuard(nextHop)) {
            ActionCommand guard = guardPlanner.plan(snapshot, self, config, nextHop);
            if (guard != null) {
                return guard;
            }
        }
        if (snapshot.isObstacle(nextHop)) {
            return ActionCommand.clear(nextHop);
        }
        return ActionCommand.move(nextHop);
    }

    private boolean shouldCloseDeliveryLoop(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                                            WindowObjectiveMemory windowMemory) {
        if (!shouldStartDeliveryClosure(snapshot, self, config, windowMemory)) {
            return false;
        }
        String target = self.isVerified() ? config.terminalNodeId : config.gateNodeId;
        int distance = snapshot.hopDistance(self.getCurrentNodeId(), target);
        return distance > 0 && distance <= DELIVERY_CLOSURE_HOP_LIMIT;
    }

    private boolean shouldStartDeliveryClosure(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                                               WindowObjectiveMemory windowMemory) {
        if (self.isVerified() || snapshot.getRound() >= config.hardDeliveryClosureRound) {
            return true;
        }
        if (shouldDelayFinishForTaskScore(snapshot, self, config, windowMemory)) {
            return false;
        }
        return snapshot.isRushPhase() || snapshot.getRound() >= config.deliveryClosureRound;
    }

    private boolean shouldDelayFinishForTaskScore(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                                                  WindowObjectiveMemory windowMemory) {
        if (self.getTaskScore() >= taskScoreTarget(config)
                || snapshot.getRound() >= config.latestTaskRound) {
            return false;
        }
        return self.getTaskScore() < taskScoreTarget(config)
                && snapshot.getRound() < config.hardDeliveryClosureRound
                && routePlanner.chooseScoreTaskTarget(snapshot, self, config, windowMemory) != null;
    }

    private int taskScoreTarget(L4StrategyConfig config) {
        return Math.max(config.minTaskScoreBeforeDeliveryClosure, config.targetTaskScoreBeforeDelivery);
    }

    private ActionCommand routeForMoreTaskScore(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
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

    private ActionCommand continueMovingAction(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config) {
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

    private ActionCommand gateVerifyAction(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config) {
        ActionCommand verify = ActionCommand.verifyGate(config.gateNodeId);
        if (rushPlanner.shouldBindBreakOrder(snapshot, self, config, "VERIFY_GATE")) {
            verify.withRushTactic("BREAK_ORDER");
        }
        return verify;
    }

    private ActionCommand preferredRouteProgressAction(GameSnapshot snapshot, PlayerState self,
                                                       L4StrategyConfig config) {
        if (self.isVerified()
                || config.preferredDeliveryRoute == null
                || config.preferredDeliveryRoute.isEmpty()) {
            return null;
        }
        int currentIndex = config.preferredDeliveryRoute.indexOf(self.getCurrentNodeId());
        if (currentIndex < 0 || currentIndex >= config.preferredDeliveryRoute.size() - 1) {
            return null;
        }
        String nextHop = config.preferredDeliveryRoute.get(currentIndex + 1);
        if (!snapshot.neighbors(self.getCurrentNodeId()).contains(nextHop)) {
            return null;
        }
        if (snapshot.isObstacle(nextHop) && hasOpenAlternative(snapshot, self.getCurrentNodeId(), nextHop)) {
            return null;
        }
        ActionCommand guard = guardPlanner.plan(snapshot, self, config, nextHop);
        if (guard != null) {
            return guard;
        }
        if (snapshot.isObstacle(nextHop)) {
            return ActionCommand.clear(nextHop);
        }
        return ActionCommand.move(nextHop);
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private boolean hasOpenAlternative(GameSnapshot snapshot, String fromNodeId, String blockedPreferredHop) {
        for (String neighbor : snapshot.neighbors(fromNodeId)) {
            if (!neighbor.equals(blockedPreferredHop) && !snapshot.isObstacle(neighbor)) {
                return true;
            }
        }
        return false;
    }
}
