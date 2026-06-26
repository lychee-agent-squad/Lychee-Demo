package com.huawei.game.demo.official.tier.l5.strategy;

import com.huawei.game.demo.official.tier.l5.protocol.RoleActionCommand;
import com.huawei.game.demo.official.tier.l5.world.NodeState;
import com.huawei.game.demo.official.tier.l5.world.PlayerState;
import com.huawei.game.demo.official.tier.l5.world.TaskState;
import com.huawei.game.demo.official.tier.l5.world.WorldState;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

public final class LeaderboardChampionStrategy {
    private static final double ICE_BOX_FRESHNESS_THRESHOLD = 84.0D;
    private static final int MIN_CLAIM_RESOURCE_VALUE = 70;
    private static final int TASK_DETOUR_SCORE_MULTIPLIER = 4;
    private static final int OCCUPIED_CONTEST_POINT_PENALTY = 120;
    private static final int INCOMING_CONTEST_POINT_PENALTY = 80;
    private static final int FIRST_DOCK_CONTENTION_PENALTY = 120;
    private static final int FIRST_DOCK_TASK_PRIORITY_BONUS = 1;
    private static final int BACKTRACK_NODE_PENALTY = 300;
    private static final String FIRST_DOCK_CONTEST_NODE_ID = "S04";
    private static final String FAST_HORSE_RESOURCE_TYPE = "FAST_HORSE";

    private final L5StrategyConfig config;
    private int guardAttempts;
    private int taskClaims;

    public LeaderboardChampionStrategy(L5StrategyConfig config) {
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

        Optional<TaskState> currentTaskState = currentTaskState(world, self.currentNodeId());
        Optional<RoleActionCommand> currentTask = currentTaskState
                .map(TaskState::taskId)
                .map(RoleActionCommand::claimTask);
        Optional<RoleActionCommand> currentTaskResource = claimResourceBeforeCurrentTask(
                world,
                self.currentNodeId(),
                currentTaskState);
        if (currentTaskResource.isPresent()) {
            return Decision.single(currentTaskResource.get(), "claim resource needed by current task before task claim");
        }
        Optional<RoleActionCommand> resourceUse = usefulResourceUse(self, currentTask.isPresent());
        if (resourceUse.isPresent()) {
            return Decision.single(resourceUse.get(), "use movement or freshness resource before spending route time");
        }
        Optional<RoleActionCommand> currentResource = claimCurrentResource(world, self.currentNodeId());
        if (currentResource.isPresent()
                && hasOpponentAtCurrentNode(world, self.currentNodeId())
                && !isResourceNeededByCurrentTask(currentResource.get(), currentTaskState)) {
            return Decision.single(currentResource.get(), "claim contested high-value resource before current task");
        }
        if (currentTask.isPresent()) {
            taskClaims++;
            return Decision.single(currentTask.get(), "claim low-risk current task before leaving current node");
        }
        if (currentResource.isPresent()) {
            return Decision.single(currentResource.get(), "claim high-value resource before leaving current node");
        }

        String goal = self.verified() ? world.destinationNodeId() : world.targetGateNodeId();
        Map<String, Integer> penalties = nodePenalties(world, self);
        Optional<String> taskDetour = nextHopTowardReachableTask(world, self.currentNodeId(), goal, penalties);
        if (taskDetour.isPresent()) {
            return Decision.single(RoleActionCommand.moveTo(taskDetour.get()), "detour toward reachable low-risk task");
        }
        Optional<String> nextHop = world.graph().nextHop(self.currentNodeId(), goal, penalties);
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

    private Optional<RoleActionCommand> usefulResourceUse(PlayerState self, boolean hasCurrentTask) {
        if (self.resourceCount("ICE_BOX") > 0
                && self.freshness() > 0.0D
                && self.freshness() <= ICE_BOX_FRESHNESS_THRESHOLD) {
            return Optional.of(RoleActionCommand.useResource("ICE_BOX"));
        }
        if (hasCurrentTask) {
            return Optional.empty();
        }
        if (!self.hasActiveMoveBuff() && self.resourceCount(FAST_HORSE_RESOURCE_TYPE) > 0) {
            return Optional.of(RoleActionCommand.useResource(FAST_HORSE_RESOURCE_TYPE));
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

    private boolean hasOpponentAtCurrentNode(WorldState world, String currentNodeId) {
        return currentNodeId != null
                && !currentNodeId.isBlank()
                && world.opponents().stream().anyMatch(opponent -> currentNodeId.equals(opponent.currentNodeId()));
    }

    private Optional<TaskState> currentTaskState(WorldState world, String currentNodeId) {
        if (currentNodeId == null || currentNodeId.isBlank()) {
            return Optional.empty();
        }
        if (taskClaims >= config.maxTaskClaims()) {
            return Optional.empty();
        }
        return world.tasks().stream()
                .filter(task -> task.isLowRiskAt(currentNodeId, world.round()))
                .sorted((left, right) -> Integer.compare(right.score(), left.score()))
                .findFirst();
    }

    private Optional<RoleActionCommand> claimResourceBeforeCurrentTask(
            WorldState world,
            String currentNodeId,
            Optional<TaskState> currentTask) {
        if (currentNodeId == null || currentNodeId.isBlank() || currentTask.isEmpty()) {
            return Optional.empty();
        }
        if (!"CLAIM_TASK".equals(currentTask.get().processType())) {
            return Optional.empty();
        }
        if (hasOpponentAtCurrentNode(world, currentNodeId)) {
            return Optional.empty();
        }
        if (world.node(currentNodeId).resourceStock().getOrDefault(FAST_HORSE_RESOURCE_TYPE, 0) <= 0) {
            return Optional.empty();
        }
        return Optional.of(RoleActionCommand.claimResource(currentNodeId, FAST_HORSE_RESOURCE_TYPE));
    }

    private boolean isResourceNeededByCurrentTask(
            RoleActionCommand resourceClaim,
            Optional<TaskState> currentTask) {
        return currentTask.isPresent()
                && "CLAIM_TASK".equals(currentTask.get().processType())
                && FAST_HORSE_RESOURCE_TYPE.equals(resourceClaim.getResourceType());
    }

    private Optional<String> nextHopTowardReachableTask(
            WorldState world,
            String currentNodeId,
            String goal,
            Map<String, Integer> penalties) {
        if (taskClaims >= config.maxTaskClaims() || currentNodeId == null || currentNodeId.isBlank()) {
            return Optional.empty();
        }
        OptionalInt direct = world.graph().distance(currentNodeId, goal, penalties);
        if (direct.isEmpty()) {
            return Optional.empty();
        }

        String bestTaskNodeId = null;
        int bestPriorityScore = 0;
        int bestCost = Integer.MAX_VALUE;
        for (TaskState task : world.tasks()) {
            if (!isReachableLowRiskTask(world, currentNodeId, goal, penalties, direct.getAsInt(), task)) {
                continue;
            }
            OptionalInt toTask = world.graph().distance(currentNodeId, task.nodeId(), penalties);
            OptionalInt fromTask = world.graph().distance(task.nodeId(), goal, penalties);
            if (toTask.isEmpty() || fromTask.isEmpty()) {
                continue;
            }
            int totalCost = toTask.getAsInt() + fromTask.getAsInt();
            int priorityScore = taskPriorityScore(world, currentNodeId, task);
            if (priorityScore > bestPriorityScore || priorityScore == bestPriorityScore && totalCost < bestCost) {
                bestTaskNodeId = task.nodeId();
                bestPriorityScore = priorityScore;
                bestCost = totalCost;
            }
        }
        if (bestTaskNodeId == null) {
            return Optional.empty();
        }
        return world.graph().nextHop(currentNodeId, bestTaskNodeId, penalties);
    }

    private boolean isReachableLowRiskTask(
            WorldState world,
            String currentNodeId,
            String goal,
            Map<String, Integer> penalties,
            int directDistance,
            TaskState task) {
        if (task == null || !task.active() || task.completed() || task.failed() || task.nodeId().isBlank()) {
            return false;
        }
        if (task.nodeId().equals(currentNodeId)) {
            return false;
        }
        if (routeRank(task.nodeId()) < routeRank(currentNodeId)) {
            return false;
        }
        if (!task.isLowRiskAt(task.nodeId(), world.round())) {
            return false;
        }
        OptionalInt toTask = world.graph().distance(currentNodeId, task.nodeId(), penalties);
        OptionalInt fromTask = world.graph().distance(task.nodeId(), goal, penalties);
        if (toTask.isEmpty() || fromTask.isEmpty()) {
            return false;
        }
        int totalCost = toTask.getAsInt() + fromTask.getAsInt();
        if (task.expireRound() > 0
                && world.round() + toTask.getAsInt() + Math.max(1, task.processRound()) > task.expireRound()) {
            return false;
        }
        int detourBudget = Math.max(10, task.score() * TASK_DETOUR_SCORE_MULTIPLIER);
        return totalCost <= directDistance + detourBudget;
    }

    private int taskPriorityScore(WorldState world, String currentNodeId, TaskState task) {
        int priorityScore = task.score();
        if (isSharedCheckpointFirstDockTask(world, currentNodeId, task)
                && !isOpponentCommittedToNode(world, FIRST_DOCK_CONTEST_NODE_ID)) {
            return priorityScore + FIRST_DOCK_TASK_PRIORITY_BONUS;
        }
        return priorityScore;
    }

    private boolean isSharedCheckpointFirstDockTask(WorldState world, String currentNodeId, TaskState task) {
        return FIRST_DOCK_CONTEST_NODE_ID.equals(task.nodeId())
                && hasSharedCheckpointContention(world, currentNodeId);
    }

    private boolean hasSharedCheckpointContention(WorldState world, String currentNodeId) {
        return currentNodeId != null
                && !currentNodeId.isBlank()
                && world.opponents().stream()
                        .anyMatch(opponent -> currentNodeId.equals(opponent.currentNodeId()));
    }

    private boolean isOpponentCommittedToNode(WorldState world, String nodeId) {
        return nodeId != null
                && !nodeId.isBlank()
                && world.opponents().stream()
                        .anyMatch(opponent -> nodeId.equals(opponent.currentNodeId())
                                || nodeId.equals(opponent.nextNodeId()));
    }

    private int routeRank(String nodeId) {
        if (nodeId == null || nodeId.length() < 2 || nodeId.charAt(0) != 'S') {
            return 0;
        }
        try {
            return Integer.parseInt(nodeId.substring(1));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private boolean requiresProcessBeforeLeaving(WorldState world, PlayerState self, NodeState currentNode) {
        if (!currentNode.requiresProcess() && !world.requiresProcess(self.currentNodeId())) {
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
        return world.opponents().stream()
                .anyMatch(opponent -> routeStillContains(world, opponent, self.currentNodeId())
                        && !canBreakMultipleLateGuards(opponent));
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

    private boolean canBreakMultipleLateGuards(PlayerState opponent) {
        return opponent.goodFruit() >= config.breakGuardGoodFruit()
                && opponent.badFruit() > config.breakGuardBadFruit();
    }

    private boolean routeStillContains(WorldState world, PlayerState opponent, String nodeId) {
        if (nodeId.equals(opponent.currentNodeId())) {
            return false;
        }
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
        addBacktrackPenalties(self, penalties);
        if (config.detourGuardEnabled()) {
            world.nodes().entrySet().stream()
                    .filter(entry -> entry.getValue().hasEnemyGuard(self.camp()))
                    .forEach(entry -> penalties.merge(entry.getKey(), 20, Integer::sum));
        }
        addFirstDockContentionPenalty(world, self, penalties);
        addOpponentContestPenalties(world, self, penalties);
        return penalties;
    }

    private void addBacktrackPenalties(PlayerState self, Map<String, Integer> penalties) {
        int currentRank = routeRank(self.currentNodeId());
        for (int rank = 1; rank < currentRank; rank++) {
            penalties.merge(nodeIdOfRank(rank), BACKTRACK_NODE_PENALTY, Integer::sum);
        }
    }

    private String nodeIdOfRank(int rank) {
        return rank < 10 ? "S0" + rank : "S" + rank;
    }

    private void addFirstDockContentionPenalty(WorldState world, PlayerState self, Map<String, Integer> penalties) {
        if (!hasSharedCheckpointContention(world, self.currentNodeId())) {
            return;
        }
        String goal = self.verified() ? world.destinationNodeId() : world.targetGateNodeId();
        if (!world.graph().shortestPath(self.currentNodeId(), goal, Map.of()).contains(FIRST_DOCK_CONTEST_NODE_ID)) {
            return;
        }
        addContestPenalty(world, self, penalties, FIRST_DOCK_CONTEST_NODE_ID, FIRST_DOCK_CONTENTION_PENALTY);
    }

    private void addOpponentContestPenalties(WorldState world, PlayerState self, Map<String, Integer> penalties) {
        for (PlayerState opponent : world.opponents()) {
            addContestPenalty(world, self, penalties, opponent.currentNodeId(), OCCUPIED_CONTEST_POINT_PENALTY);
            addContestPenalty(world, self, penalties, opponent.nextNodeId(), INCOMING_CONTEST_POINT_PENALTY);
        }
    }

    private void addContestPenalty(
            WorldState world,
            PlayerState self,
            Map<String, Integer> penalties,
            String nodeId,
            int penalty) {
        if (nodeId == null || nodeId.isBlank()) {
            return;
        }
        if (nodeId.equals(self.currentNodeId())
                || nodeId.equals(world.targetGateNodeId())
                || nodeId.equals(world.destinationNodeId())) {
            return;
        }
        penalties.merge(nodeId, penalty, Integer::sum);
    }
}
