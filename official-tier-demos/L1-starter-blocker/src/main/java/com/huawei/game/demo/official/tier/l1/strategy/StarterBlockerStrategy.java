package com.huawei.game.demo.official.tier.l1.strategy;

import com.huawei.game.demo.official.tier.l1.protocol.RoleActionCommand;
import com.huawei.game.demo.official.tier.l1.world.NodeState;
import com.huawei.game.demo.official.tier.l1.world.PlayerState;
import com.huawei.game.demo.official.tier.l1.world.TaskState;
import com.huawei.game.demo.official.tier.l1.world.WorldState;
import java.util.Map;
import java.util.Optional;

public final class StarterBlockerStrategy {
    private static final double ICE_BOX_FRESHNESS_THRESHOLD = 84.0D;
    private static final int MIN_CLAIM_RESOURCE_VALUE = 70;

    private final L1StrategyConfig config;
    private int guardAttempts;
    private int taskClaims;

    public StarterBlockerStrategy(L1StrategyConfig config) {
        this.config = config;
    }

    public Decision decide(WorldState world) {
        PlayerState self = world.self();
        if (self == null || self.delivered()) {
            return Decision.single(RoleActionCommand.waitAction(), "no active self state");
        }
        if (self.isMoving()) {
            return continueMoveOrWait(self);
        }
        if (self.isBusy()) {
            return Decision.single(RoleActionCommand.waitAction(), "server is still resolving current action");
        }
        NodeState currentNode = world.node(self.currentNodeId());
        if (requiresProcessBeforeLeaving(world, self, currentNode)) {
            return Decision.single(RoleActionCommand.process(self.currentNodeId()), "process mandatory station before leaving");
        }
        if (world.targetGateNodeId().equals(self.currentNodeId()) && !self.verified()) {
            return Decision.single(RoleActionCommand.verifyGate(world.targetGateNodeId()), "verify gate before delivery");
        }
        if (world.destinationNodeId().equals(self.currentNodeId()) && self.verified()) {
            return Decision.single(RoleActionCommand.deliver(), "deliver after verification");
        }

        Optional<RoleActionCommand> resourceUse = usefulResourceUse(self);
        if (resourceUse.isPresent()) {
            return Decision.single(resourceUse.get(), "use movement or freshness resource before spending route time");
        }
        Optional<RoleActionCommand> currentResource = claimCurrentResource(world, self.currentNodeId());
        if (currentResource.isPresent()) {
            return Decision.single(currentResource.get(), "claim high-value resource before leaving current node");
        }
        Optional<RoleActionCommand> currentTask = claimCurrentTask(world, self.currentNodeId());
        if (currentTask.isPresent()) {
            taskClaims++;
            return Decision.single(currentTask.get(), "claim low-risk current task before leaving current node");
        }

        String goal = self.verified() ? world.destinationNodeId() : world.targetGateNodeId();
        Optional<String> nextHop = world.graph().nextHop(self.currentNodeId(), goal, nodePenalties(world, self));
        if (nextHop.isEmpty()) {
            return Decision.single(RoleActionCommand.waitAction(), "no known route to goal");
        }

        String nextNodeId = nextHop.get();
        NodeState nextNode = world.node(nextNodeId);
        if (nextNode.hasEnemyGuard(self.camp())) {
            if (canBreakGuard(self)) {
                return Decision.single(
                        RoleActionCommand.breakGuard(
                                nextNodeId,
                                config.breakGuardGoodFruit(),
                                config.breakGuardBadFruit()),
                        "break enemy guard on next hop");
            }
            if (canForcePass(world)) {
                return Decision.single(RoleActionCommand.forcedPass(nextNodeId), "force pass late enemy guard");
            }
        }

        if (canSetGuard(world, self)) {
            guardAttempts++;
            return Decision.single(
                    RoleActionCommand.setGuard(self.currentNodeId(), config.guardGoodFruit()),
                    "set key guard before moving");
        }

        if (nextNode.hasObstacle()) {
            return Decision.single(RoleActionCommand.clearObstacle(nextNodeId), "clear obstacle on shortest route");
        }
        return Decision.single(RoleActionCommand.moveTo(nextNodeId), "move toward current goal");
    }

    private Optional<RoleActionCommand> usefulResourceUse(PlayerState self) {
        if (self.resourceCount("ICE_BOX") > 0
                && self.freshness() > 0.0D
                && self.freshness() <= ICE_BOX_FRESHNESS_THRESHOLD) {
            return Optional.of(RoleActionCommand.useResource("ICE_BOX"));
        }
        if (!self.hasActiveMoveBuff() && self.resourceCount("FAST_HORSE") > 0) {
            return Optional.of(RoleActionCommand.useResource("FAST_HORSE"));
        }
        if (!self.hasActiveMoveBuff() && self.resourceCount("SHORT_HORSE") > 0) {
            return Optional.of(RoleActionCommand.useResource("SHORT_HORSE"));
        }
        return Optional.empty();
    }

    private Optional<RoleActionCommand> claimCurrentResource(WorldState world, String currentNodeId) {
        if (currentNodeId == null || currentNodeId.isBlank()) {
            return Optional.empty();
        }
        return world.node(currentNodeId).bestResourceTypeAtLeast(MIN_CLAIM_RESOURCE_VALUE)
                .map(resourceType -> RoleActionCommand.claimResource(currentNodeId, resourceType));
    }

    private Optional<RoleActionCommand> claimCurrentTask(WorldState world, String currentNodeId) {
        if (currentNodeId == null || currentNodeId.isBlank()) {
            return Optional.empty();
        }
        if (taskClaims >= config.maxTaskClaims()) {
            return Optional.empty();
        }
        return world.tasks().stream()
                .filter(task -> task.isLowRiskAt(currentNodeId, world.round()))
                .sorted((left, right) -> Integer.compare(right.score(), left.score()))
                .map(TaskState::taskId)
                .findFirst()
                .map(RoleActionCommand::claimTask);
    }

    private boolean requiresProcessBeforeLeaving(WorldState world, PlayerState self, NodeState currentNode) {
        if (!currentNode.requiresProcess()) {
            return false;
        }
        if (world.targetGateNodeId().equals(self.currentNodeId()) || world.destinationNodeId().equals(self.currentNodeId())) {
            return false;
        }
        return !world.hasProcessed(self.currentNodeId());
    }

    private Decision continueMoveOrWait(PlayerState self) {
        if (self.nextNodeId() == null || self.nextNodeId().isBlank()) {
            return Decision.single(RoleActionCommand.waitAction(), "moving without next node from server");
        }
        return Decision.single(RoleActionCommand.moveTo(self.nextNodeId()), "continue server reported move");
    }

    private boolean canBreakGuard(PlayerState self) {
        return self.goodFruit() >= config.breakGuardGoodFruit()
                && self.badFruit() >= config.breakGuardBadFruit();
    }

    private boolean canForcePass(WorldState world) {
        return (config.intensity() == Intensity.HIGH || config.intensity() == Intensity.PUNISHER)
                && world.round() >= config.forcePassAfterRound();
    }

    private boolean canSetGuard(WorldState world, PlayerState self) {
        if (self.currentNodeId() == null || self.currentNodeId().isBlank()) {
            return false;
        }
        if (guardAttempts >= config.maxGuardAttempts()) {
            return false;
        }
        if (self.goodFruit() < config.minGoodFruitToGuard()) {
            return false;
        }
        if (world.node(self.currentNodeId()).guard().active()) {
            return false;
        }
        if (!isConfiguredGuardNode(self.currentNodeId()) && !isDynamicRouteChokePoint(world, self.currentNodeId())) {
            return false;
        }
        return world.opponents().stream().anyMatch(opponent -> routeStillContains(world, opponent, self.currentNodeId()));
    }

    private boolean isConfiguredGuardNode(String nodeId) {
        return config.keyGuardNodes().contains(nodeId);
    }

    private boolean isDynamicRouteChokePoint(WorldState world, String nodeId) {
        if (nodeId.equals(world.targetGateNodeId()) || nodeId.equals(world.destinationNodeId())) {
            return false;
        }
        return world.opponents().stream().anyMatch(opponent -> routeStillContains(world, opponent, nodeId));
    }

    private boolean routeStillContains(WorldState world, PlayerState opponent, String nodeId) {
        String opponentGoal = opponent.verified() ? world.destinationNodeId() : world.targetGateNodeId();
        return world.graph().shortestPath(opponent.currentNodeId(), opponentGoal, Map.of()).contains(nodeId)
                || world.graph().shortestPath(opponent.currentNodeId(), world.destinationNodeId(), Map.of()).contains(nodeId);
    }

    private Map<String, Integer> nodePenalties(WorldState world, PlayerState self) {
        Map<String, Integer> penalties = new java.util.HashMap<>();
        for (Map.Entry<String, NodeState> entry : world.nodes().entrySet()) {
            if (entry.getValue().hasObstacle()) {
                penalties.put(entry.getKey(), 1_000);
            }
        }
        if (config.detourGuardEnabled()) {
            world.nodes().entrySet().stream()
                    .filter(entry -> entry.getValue().hasEnemyGuard(self.camp()))
                    .forEach(entry -> penalties.merge(entry.getKey(), 20, Integer::sum));
        }
        return penalties;
    }
}
