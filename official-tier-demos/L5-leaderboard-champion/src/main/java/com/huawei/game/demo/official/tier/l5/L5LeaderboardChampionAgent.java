package com.huawei.game.demo.official.tier.l5;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.tier.l5.client.DemoAgent;
import com.huawei.game.demo.official.tier.l5.map.MapGraph;
import com.huawei.game.demo.official.tier.l5.protocol.ProtocolMessages;
import com.huawei.game.demo.official.tier.l5.strategy.Decision;
import com.huawei.game.demo.official.tier.l5.strategy.L5StrategyConfig;
import com.huawei.game.demo.official.tier.l5.strategy.LeaderboardChampionStrategy;
import com.huawei.game.demo.official.tier.l5.world.GuardState;
import com.huawei.game.demo.official.tier.l5.world.NodeState;
import com.huawei.game.demo.official.tier.l5.world.PlayerState;
import com.huawei.game.demo.official.tier.l5.world.TaskState;
import com.huawei.game.demo.official.tier.l5.world.WorldState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class L5LeaderboardChampionAgent implements DemoAgent {
    private static final String FAST_HORSE_RESOURCE_TYPE = "FAST_HORSE";
    private static final String RESOURCE_BACKED_TASK_NODE_ID = "S09";
    private static final String RESOURCE_BACKED_TASK_PROCESS_TYPE = "CLAIM_TASK";

    private final int playerId;
    private final LeaderboardChampionStrategy strategy;
    private final Set<String> addedEdges = new HashSet<>();
    private final Set<String> processedProcessNodes = new HashSet<>();
    private final Set<String> processRequiredNodes = new HashSet<>();
    private final Set<String> inferredEnemyGuardNodes = new HashSet<>();
    private final Set<String> skippedResourceNodes = new HashSet<>();
    private final Set<String> failedTaskIds = new HashSet<>();
    private final Map<String, Set<String>> skippedResourceTypesByNode = new HashMap<>();
    private final Map<String, Integer> knownResourceInventory = new HashMap<>();
    private String lastMoveTargetNodeId;
    private String lastSubmittedAction;
    private String lastClaimTaskId;
    private String lastClaimTaskNodeId;
    private String lastClaimTaskProcessType;
    private String lastResourceContestNodeId;
    private String lastResourceContestResourceType;
    private String lastSubmittedResourceType;
    private boolean taskClaimsClosedAfterResourceFailure;
    private MapGraph graph = new MapGraph();
    private String knownGateNodeId;
    private String knownDestinationNodeId;

    public L5LeaderboardChampionAgent(int playerId, L5StrategyConfig config) {
        this.playerId = playerId;
        this.strategy = new LeaderboardChampionStrategy(config);
    }

    @Override
    public void onStart(JSONObject startData) {
        graph = new MapGraph();
        addedEdges.clear();
        processedProcessNodes.clear();
        processRequiredNodes.clear();
        inferredEnemyGuardNodes.clear();
        skippedResourceNodes.clear();
        failedTaskIds.clear();
        skippedResourceTypesByNode.clear();
        knownResourceInventory.clear();
        lastMoveTargetNodeId = null;
        lastSubmittedAction = null;
        lastClaimTaskId = null;
        lastClaimTaskNodeId = null;
        lastClaimTaskProcessType = null;
        lastResourceContestNodeId = null;
        lastResourceContestResourceType = null;
        lastSubmittedResourceType = null;
        taskClaimsClosedAfterResourceFailure = false;
        knownGateNodeId = null;
        knownDestinationNodeId = null;
        addEdges(edgesFrom(startData));
        rememberMapRoles(toNodeStates(nodesFrom(startData)));
    }

    @Override
    public String onInquire(JSONObject inquireData) {
        addEdges(edgesFrom(inquireData));
        JSONArray feedback = feedbackItems(inquireData);
        rememberProcessRequiredRejections(feedback, currentSelfNode(inquireData));
        rememberProcessCompletions(feedback);
        rememberResourceEvents(feedback);
        rememberResourceContestStopLoss(feedback);
        rememberTaskResourceFailures(feedback);
        rememberSuccessfulResourceBackedTaskClaim();
        rememberResourceUseFailures(feedback);
        rememberGuardResolutionEvents(feedback);
        rememberMoveBlockedByGuardRejections(feedback);
        WorldState world = toWorldState(inquireData);
        Decision decision = strategy.decide(world);
        rememberSubmittedAction(decision, world);
        return ProtocolMessages.action(
                world.matchId(),
                playerId,
                world.round(),
                decision.actions());
    }

    private WorldState toWorldState(JSONObject inquireData) {
        Optional<PlayerState> self = Optional.empty();
        List<PlayerState> opponents = new ArrayList<>();
        Map<String, NodeState> nodes = toNodeStates(inquireData.getJSONArray("nodes"));
        rememberMapRoles(nodes);
        JSONArray players = inquireData.getJSONArray("players");
        if (players != null) {
            for (int i = 0; i < players.size(); i++) {
                PlayerState player = toPlayerState(players.getJSONObject(i));
                if (player.playerId() == playerId) {
                    self = Optional.of(player);
                } else {
                    opponents.add(player);
                }
            }
        }

        return WorldState.builder()
                .matchId(inquireData.getString("matchId"))
                .round(inquireData.getIntValue("round"))
                .targetGateNodeId(configuredOrInferred(
                        inquireData.getString("targetGateNodeId"),
                        inferGateNodeId(nodes).orElse(configuredOrInferred(knownGateNodeId, "S14"))))
                .destinationNodeId(configuredOrInferred(
                        inquireData.getString("destinationNodeId"),
                        inferDestinationNodeId(nodes).orElse(configuredOrInferred(knownDestinationNodeId, "S15"))))
                .graph(graph)
                .nodes(nodes)
                .self(self.orElse(null))
                .opponents(opponents)
                .tasks(toTaskStates(inquireData.getJSONArray("tasks")))
                .processedProcessNodes(processedProcessNodes)
                .processRequiredNodes(processRequiredNodes)
                .build();
    }

    private PlayerState toPlayerState(JSONObject player) {
        return PlayerState.builder(player.getIntValue("playerId"))
                .camp(player.getString("camp"))
                .state(player.getString("state"))
                .currentNodeId(player.getString("currentNodeId"))
                .nextNodeId(player.getString("nextNodeId"))
                .verified(player.getBooleanValue("verified"))
                .freshness(player.getDoubleValue("freshness"))
                .goodFruit(player.getIntValue("goodFruit"))
                .badFruit(player.getIntValue("badFruit"))
                .resources(player.getIntValue("playerId") == playerId
                        ? knownResourceInventory
                        : toResourceCounts(player.getJSONObject("resources")))
                .activeMoveBuff(hasActiveMoveBuff(player.getJSONArray("buffs")))
                .delivered(player.getBooleanValue("delivered"))
                .build();
    }

    private Map<String, NodeState> toNodeStates(JSONArray nodes) {
        if (nodes == null) {
            return Map.of();
        }
        Map<String, NodeState> states = new HashMap<>();
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if (node == null) {
                continue;
            }
            String nodeId = node.getString("nodeId");
            if (nodeId == null || nodeId.isBlank()) {
                continue;
            }
            Map<String, Integer> resourceStock = visibleResourceStock(nodeId, node.getJSONObject("resourceStock"));
            NodeState.Builder builder = NodeState.builder(nodeId)
                    .nodeType(node.getString("nodeType"))
                    .processType(node.getString("processType"))
                    .terminal(node.getBooleanValue("terminal") || node.getBooleanValue("isTerminal"))
                    .start(node.getBooleanValue("start") || node.getBooleanValue("isStart"))
                    .hasObstacle(node.getBooleanValue("hasObstacle") || node.getBooleanValue("blocked"))
                    .processRound(node.getIntValue("processRound"))
                    .resourceStock(resourceStock);
            Optional<GuardState> parsedGuard = parseGuard(node.getJSONObject("guard"));
            if (parsedGuard.isPresent()) {
                builder.guard(parsedGuard.get());
            } else if (inferredEnemyGuardNodes.contains(nodeId)) {
                builder.guard(GuardState.enemy("INFERRED_ENEMY", 1));
            }
            states.put(nodeId, builder.build());
        }
        return states;
    }

    private void rememberMapRoles(Map<String, NodeState> nodes) {
        inferGateNodeId(nodes).ifPresent(nodeId -> knownGateNodeId = nodeId);
        inferDestinationNodeId(nodes).ifPresent(nodeId -> knownDestinationNodeId = nodeId);
    }

    private Optional<String> inferGateNodeId(Map<String, NodeState> nodes) {
        return nodes.values().stream()
                .filter(NodeState::isGateCandidate)
                .map(NodeState::nodeId)
                .sorted()
                .findFirst();
    }

    private Optional<String> inferDestinationNodeId(Map<String, NodeState> nodes) {
        return nodes.values().stream()
                .filter(NodeState::isDestinationCandidate)
                .map(NodeState::nodeId)
                .sorted()
                .findFirst();
    }

    private String configuredOrInferred(String configured, String inferred) {
        if (configured != null && !configured.isBlank()) {
            return configured;
        }
        return inferred;
    }

    private Map<String, Integer> visibleResourceStock(String nodeId, JSONObject resourceStock) {
        if (skippedResourceNodes.contains(nodeId)) {
            return Map.of();
        }
        Map<String, Integer> resources = toResourceCounts(resourceStock);
        Set<String> skippedTypes = skippedResourceTypesByNode.get(nodeId);
        if (resources.isEmpty() || skippedTypes == null || skippedTypes.isEmpty()) {
            return resources;
        }
        Map<String, Integer> visible = new HashMap<>(resources);
        skippedTypes.forEach(visible::remove);
        return visible;
    }

    private List<TaskState> toTaskStates(JSONArray tasks) {
        if (tasks == null || taskClaimsClosedAfterResourceFailure) {
            return List.of();
        }
        List<TaskState> states = new ArrayList<>();
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (task == null) {
                continue;
            }
            String taskId = task.getString("taskId");
            if (taskId == null || taskId.isBlank()) {
                continue;
            }
            if (failedTaskIds.contains(taskId)) {
                continue;
            }
            states.add(TaskState.builder(taskId)
                    .nodeId(task.getString("nodeId"))
                    .score(task.getIntValue("score"))
                    .active(task.getBooleanValue("active"))
                    .completed(task.getBooleanValue("completed"))
                    .failed(task.getBooleanValue("failed"))
                    .expireRound(task.getIntValue("expireRound"))
                    .processRound(task.getIntValue("processRound"))
                    .processType(task.getString("processType"))
                    .build());
        }
        return states;
    }

    private Map<String, Integer> toResourceCounts(JSONObject object) {
        if (object == null || object.isEmpty()) {
            return Map.of();
        }
        Map<String, Integer> resources = new HashMap<>();
        for (String key : object.keySet()) {
            int count = object.getIntValue(key);
            if (count > 0) {
                resources.put(key, count);
            }
        }
        return resources;
    }

    private boolean hasActiveMoveBuff(JSONArray buffs) {
        if (buffs == null) {
            return false;
        }
        for (int i = 0; i < buffs.size(); i++) {
            JSONObject buff = buffs.getJSONObject(i);
            if (buff == null) {
                continue;
            }
            String type = firstText(buff, "resourceType", "type").orElse("");
            String effect = buff.getString("effectType");
            if ("FAST_HORSE".equals(type)
                    || "SHORT_HORSE".equals(type)
                    || "MOVE_MULTIPLIER".equals(effect)
                    || "RUSH_SPEED".equals(type)) {
                return true;
            }
        }
        return false;
    }

    private void rememberProcessCompletions(JSONArray events) {
        if (events == null) {
            return;
        }
        for (int i = 0; i < events.size(); i++) {
            JSONObject event = events.getJSONObject(i);
            if (event == null || !"PROCESS_COMPLETE".equals(event.getString("type"))) {
                continue;
            }
            JSONObject payload = event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != playerId) {
                continue;
            }
            firstText(payload, "targetNodeId", "nodeId").ifPresent(nodeId -> {
                processedProcessNodes.add(nodeId);
                processRequiredNodes.remove(nodeId);
            });
        }
    }

    private void rememberProcessRequiredRejections(JSONArray events, Optional<String> currentNodeId) {
        if (events == null || currentNodeId.isEmpty()) {
            return;
        }
        for (int i = 0; i < events.size(); i++) {
            JSONObject event = events.getJSONObject(i);
            if (event == null || !"ACTION_REJECTED".equals(event.getString("type"))) {
                if (event == null || event.getString("errorCode") == null) {
                    continue;
                }
            }
            JSONObject payload = event.getJSONObject("payload") == null ? event : event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != playerId) {
                continue;
            }
            if ("PROCESS_REQUIRED".equals(payload.getString("errorCode"))) {
                processRequiredNodes.add(currentNodeId.get());
            }
        }
    }

    private Optional<String> currentSelfNode(JSONObject inquireData) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return Optional.empty();
        }
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player != null && player.getIntValue("playerId") == playerId) {
                return firstText(player, "currentNodeId");
            }
        }
        return Optional.empty();
    }

    private JSONArray feedbackItems(JSONObject data) {
        JSONArray combined = new JSONArray();
        appendItems(combined, data.getJSONArray("events"));
        appendItems(combined, data.getJSONArray("messages"));
        appendItems(combined, data.getJSONArray("actionResults"));
        return combined;
    }

    private void appendItems(JSONArray combined, JSONArray items) {
        if (items != null) {
            combined.addAll(items);
        }
    }

    private void rememberResourceEvents(JSONArray events) {
        if (events == null) {
            return;
        }
        for (int i = 0; i < events.size(); i++) {
            JSONObject event = events.getJSONObject(i);
            if (event == null) {
                continue;
            }
            String type = event.getString("type");
            JSONObject payload = event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != playerId) {
                continue;
            }
            String resourceType = payload.getString("resourceType");
            if (resourceType == null || resourceType.isBlank()) {
                continue;
            }
            if ("RESOURCE_CLAIM".equals(type)) {
                knownResourceInventory.merge(resourceType, 1, Integer::sum);
            } else if ("RESOURCE_USE".equals(type)) {
                knownResourceInventory.computeIfPresent(resourceType, (key, count) -> count > 1 ? count - 1 : null);
            }
        }
    }

    private void rememberResourceContestStopLoss(JSONArray events) {
        if (events == null) {
            return;
        }
        for (int i = 0; i < events.size(); i++) {
            JSONObject event = events.getJSONObject(i);
            if (event == null) {
                continue;
            }
            JSONObject payload = event.getJSONObject("payload") == null ? event : event.getJSONObject("payload");
            if (payload == null) {
                continue;
            }
            rememberLastResourceContest(payload);
            rememberResourceRetryLimit(payload);
        }
    }

    private void rememberLastResourceContest(JSONObject payload) {
        if (!"RESOURCE".equals(payload.getString("contestType"))) {
            return;
        }
        boolean involvesSelf = payload.getIntValue("redPlayerId") == playerId
                || payload.getIntValue("bluePlayerId") == playerId
                || payload.getIntValue("initiatorPlayerId") == playerId
                || payload.getIntValue("interruptedPlayerId") == playerId;
        if (!involvesSelf) {
            return;
        }
        firstText(payload, "targetNodeId", "nodeId").ifPresent(nodeId -> lastResourceContestNodeId = nodeId);
        firstText(payload, "resourceType").ifPresent(resourceType -> lastResourceContestResourceType = resourceType);
    }

    private void rememberResourceRetryLimit(JSONObject payload) {
        if (payload.getIntValue("playerId") != playerId) {
            return;
        }
        String errorCode = payload.getString("errorCode");
        if (!"WINDOW_DRAW_RETRY_LIMIT".equals(errorCode) && !"RESOURCE_NOT_ENOUGH".equals(errorCode)) {
            return;
        }
        Optional<String> nodeId = firstText(payload, "targetNodeId", "nodeId")
                .or(() -> Optional.ofNullable(lastResourceContestNodeId));
        Optional<String> resourceType = firstText(payload, "resourceType")
                .or(() -> Optional.ofNullable(lastResourceContestResourceType));
        if (nodeId.isEmpty()) {
            return;
        }
        if (resourceType.isPresent()) {
            skippedResourceTypesByNode
                    .computeIfAbsent(nodeId.get(), ignored -> new HashSet<>())
                    .add(resourceType.get());
        } else {
            skippedResourceNodes.add(nodeId.get());
        }
    }

    private void rememberTaskResourceFailures(JSONArray events) {
        if (events == null || !"CLAIM_TASK".equals(lastSubmittedAction) || lastClaimTaskId == null) {
            return;
        }
        for (int i = 0; i < events.size(); i++) {
            JSONObject event = events.getJSONObject(i);
            if (event == null) {
                continue;
            }
            JSONObject payload = event.getJSONObject("payload") == null ? event : event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != playerId) {
                continue;
            }
            if ("RESOURCE_NOT_ENOUGH".equals(payload.getString("errorCode"))) {
                failedTaskIds.add(lastClaimTaskId);
                taskClaimsClosedAfterResourceFailure = true;
                clearLastClaimTask();
                clearLastSubmittedAction();
                return;
            }
        }
    }

    private void rememberSuccessfulResourceBackedTaskClaim() {
        if (!"CLAIM_TASK".equals(lastSubmittedAction) || lastClaimTaskId == null) {
            return;
        }
        resourceConsumedByTask(lastClaimTaskNodeId, lastClaimTaskProcessType)
                .ifPresent(this::consumeKnownResource);
        clearLastClaimTask();
        clearLastSubmittedAction();
    }

    private Optional<String> resourceConsumedByTask(String nodeId, String processType) {
        if (RESOURCE_BACKED_TASK_NODE_ID.equals(nodeId)
                && RESOURCE_BACKED_TASK_PROCESS_TYPE.equals(processType)
                && knownResourceInventory.getOrDefault(FAST_HORSE_RESOURCE_TYPE, 0) > 0) {
            return Optional.of(FAST_HORSE_RESOURCE_TYPE);
        }
        return Optional.empty();
    }

    private void rememberResourceUseFailures(JSONArray events) {
        if (events == null || !"USE_RESOURCE".equals(lastSubmittedAction) || lastSubmittedResourceType == null) {
            return;
        }
        for (int i = 0; i < events.size(); i++) {
            JSONObject event = events.getJSONObject(i);
            if (event == null) {
                continue;
            }
            JSONObject payload = event.getJSONObject("payload") == null ? event : event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != playerId) {
                continue;
            }
            if ("RESOURCE_NOT_ENOUGH".equals(payload.getString("errorCode"))) {
                knownResourceInventory.remove(lastSubmittedResourceType);
                clearLastSubmittedAction();
                return;
            }
        }
    }

    private void rememberMoveBlockedByGuardRejections(JSONArray events) {
        if (events == null) {
            return;
        }
        for (int i = 0; i < events.size(); i++) {
            JSONObject event = events.getJSONObject(i);
            if (event == null) {
                continue;
            }
            JSONObject payload = event.getJSONObject("payload") == null ? event : event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != playerId) {
                continue;
            }
            if (!"MOVE_BLOCKED_BY_GUARD".equals(payload.getString("errorCode"))) {
                continue;
            }
            firstText(payload, "targetNodeId", "nodeId")
                    .or(() -> Optional.ofNullable(lastMoveTargetNodeId))
                    .ifPresent(inferredEnemyGuardNodes::add);
        }
    }

    private void rememberGuardResolutionEvents(JSONArray events) {
        if (events == null) {
            return;
        }
        for (int i = 0; i < events.size(); i++) {
            JSONObject event = events.getJSONObject(i);
            if (event == null) {
                continue;
            }
            String type = event.getString("type");
            JSONObject payload = event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != playerId) {
                continue;
            }
            if ("GUARD_BREAK".equals(type) || "FORCED_PASS".equals(type) || "NODE_ENTER".equals(type)) {
                firstText(payload, "targetNodeId", "nodeId").ifPresent(inferredEnemyGuardNodes::remove);
            }
        }
    }

    private void rememberSubmittedAction(Decision decision, WorldState world) {
        if (decision.actions().isEmpty()) {
            lastMoveTargetNodeId = null;
            clearLastClaimTask();
            clearLastSubmittedAction();
            return;
        }
        com.huawei.game.demo.official.tier.l5.protocol.RoleActionCommand action = decision.primaryAction();
        lastSubmittedAction = action.getAction();
        lastSubmittedResourceType = "USE_RESOURCE".equals(action.getAction()) ? action.getResourceType() : null;
        if ("MOVE".equals(action.getAction()) && action.getTargetNodeId() != null && !action.getTargetNodeId().isBlank()) {
            lastMoveTargetNodeId = action.getTargetNodeId();
        } else {
            lastMoveTargetNodeId = null;
        }
        if ("CLAIM_TASK".equals(action.getAction()) && action.getTaskId() != null && !action.getTaskId().isBlank()) {
            lastClaimTaskId = action.getTaskId();
            lastClaimTaskNodeId = null;
            lastClaimTaskProcessType = null;
            world.tasks().stream()
                    .filter(task -> action.getTaskId().equals(task.taskId()))
                    .findFirst()
                    .ifPresent(task -> {
                        lastClaimTaskNodeId = task.nodeId();
                        lastClaimTaskProcessType = task.processType();
                    });
        } else if (!"WAIT".equals(action.getAction())) {
            clearLastClaimTask();
        }
    }

    private void consumeKnownResource(String resourceType) {
        knownResourceInventory.computeIfPresent(resourceType, (key, count) -> count > 1 ? count - 1 : null);
    }

    private void clearLastClaimTask() {
        lastClaimTaskId = null;
        lastClaimTaskNodeId = null;
        lastClaimTaskProcessType = null;
    }

    private void clearLastSubmittedAction() {
        lastSubmittedAction = null;
        lastSubmittedResourceType = null;
    }

    private Optional<GuardState> parseGuard(JSONObject guard) {
        if (guard == null || !guard.getBooleanValue("active")) {
            return Optional.empty();
        }
        String ownerTeamId = firstText(guard, "ownerTeamId", "ownerCamp", "owner", "camp").orElse("");
        return Optional.of(GuardState.enemy(ownerTeamId, guard.getIntValue("defense")));
    }

    private void addEdges(JSONArray edges) {
        if (edges == null) {
            return;
        }
        for (int i = 0; i < edges.size(); i++) {
            JSONObject edge = edges.getJSONObject(i);
            if (edge == null) {
                continue;
            }
            Optional<String> from = firstText(edge, "fromNode", "fromNodeId", "from");
            Optional<String> to = firstText(edge, "toNode", "toNodeId", "to");
            if (from.isEmpty() || to.isEmpty()) {
                continue;
            }
            int distance = Math.max(1, edge.getIntValue("distance"));
            boolean bidirectional = !edge.containsKey("bidirectional") || edge.getBooleanValue("bidirectional");
            String edgeKey = from.get() + "->" + to.get() + ":" + distance + ":" + bidirectional;
            if (!addedEdges.add(edgeKey)) {
                continue;
            }
            if (bidirectional) {
                graph.addBidirectionalEdge(from.get(), to.get(), distance);
            } else {
                graph.addDirectedEdge(from.get(), to.get(), distance);
            }
        }
    }

    private JSONArray edgesFrom(JSONObject data) {
        if (data == null) {
            return null;
        }
        JSONObject map = data.getJSONObject("map");
        if (map != null && map.getJSONArray("edges") != null) {
            return map.getJSONArray("edges");
        }
        return data.getJSONArray("edges");
    }

    private JSONArray nodesFrom(JSONObject data) {
        if (data == null) {
            return null;
        }
        JSONObject map = data.getJSONObject("map");
        if (map != null && map.getJSONArray("nodes") != null) {
            return map.getJSONArray("nodes");
        }
        return data.getJSONArray("nodes");
    }

    private Optional<String> firstText(JSONObject object, String... keys) {
        for (String key : keys) {
            String value = object.getString(key);
            if (value != null && !value.isBlank()) {
                return Optional.of(value);
            }
        }
        return Optional.empty();
    }
}
