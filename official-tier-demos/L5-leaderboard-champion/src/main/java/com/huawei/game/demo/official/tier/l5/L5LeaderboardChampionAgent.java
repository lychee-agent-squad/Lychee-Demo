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
    private static final String DEFAULT_TARGET_GATE_NODE_ID = "S14";
    private static final String DEFAULT_DESTINATION_NODE_ID = "S15";
    private static final String EVENT_ACTION_REJECTED = "ACTION_REJECTED";
    private static final String EVENT_GUARD_BREAK = "GUARD_BREAK";
    private static final String EVENT_FORCED_PASS = "FORCED_PASS";
    private static final String EVENT_NODE_ENTER = "NODE_ENTER";
    private static final String EVENT_PROCESS_COMPLETE = "PROCESS_COMPLETE";
    private static final String EVENT_RESOURCE_CLAIM = "RESOURCE_CLAIM";
    private static final String EVENT_RESOURCE_USE = "RESOURCE_USE";
    private static final String ERROR_MOVE_BLOCKED_BY_GUARD = "MOVE_BLOCKED_BY_GUARD";
    private static final String ERROR_PROCESS_REQUIRED = "PROCESS_REQUIRED";
    private static final String INFERRED_ENEMY_CAMP = "INFERRED_ENEMY";
    private static final String ACTION_MOVE = "MOVE";
    private static final String RESOURCE_FAST_HORSE = "FAST_HORSE";
    private static final String RESOURCE_SHORT_HORSE = "SHORT_HORSE";
    private static final String EFFECT_MOVE_MULTIPLIER = "MOVE_MULTIPLIER";
    private static final String RESOURCE_RUSH_SPEED = "RUSH_SPEED";
    private static final int INFERRED_GUARD_DEFENSE = 1;

    private final int playerId;
    private final LeaderboardChampionStrategy strategy;
    private final Set<String> addedEdges = new HashSet<>();
    private final Set<String> processedProcessNodes = new HashSet<>();
    private final Set<String> processRequiredNodes = new HashSet<>();
    private final Set<String> inferredEnemyGuardNodes = new HashSet<>();
    private final Map<String, Integer> knownResourceInventory = new HashMap<>();
    private String lastMoveTargetNodeId;
    private MapGraph graph = new MapGraph();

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
        knownResourceInventory.clear();
        lastMoveTargetNodeId = null;
        addEdges(edgesFrom(startData));
    }

    @Override
    public String onInquire(JSONObject inquireData) {
        addEdges(edgesFrom(inquireData));
        JSONArray feedback = feedbackItems(inquireData);
        rememberProcessRequiredRejections(feedback, currentSelfNode(inquireData));
        rememberProcessCompletions(feedback);
        rememberResourceEvents(feedback);
        rememberGuardResolutionEvents(feedback);
        rememberMoveBlockedByGuardRejections(feedback);
        WorldState world = toWorldState(inquireData);
        Decision decision = strategy.decide(world);
        rememberSubmittedMoveTarget(decision);
        return ProtocolMessages.action(
                world.matchId(),
                playerId,
                world.round(),
                decision.actions());
    }

    private WorldState toWorldState(JSONObject inquireData) {
        Optional<PlayerState> self = Optional.empty();
        List<PlayerState> opponents = new ArrayList<>();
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
                .targetGateNodeId(textOrDefault(inquireData, "targetGateNodeId", DEFAULT_TARGET_GATE_NODE_ID))
                .destinationNodeId(textOrDefault(inquireData, "destinationNodeId", DEFAULT_DESTINATION_NODE_ID))
                .graph(graph)
                .nodes(toNodeStates(inquireData.getJSONArray("nodes")))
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
            NodeState.Builder builder = NodeState.builder(nodeId)
                    .hasObstacle(node.getBooleanValue("hasObstacle") || node.getBooleanValue("blocked"))
                    .processRound(node.getIntValue("processRound"))
                    .resourceStock(toResourceCounts(node.getJSONObject("resourceStock")));
            Optional<GuardState> parsedGuard = parseGuard(node.getJSONObject("guard"));
            if (parsedGuard.isPresent()) {
                builder.guard(parsedGuard.orElseThrow());
            } else if (inferredEnemyGuardNodes.contains(nodeId)) {
                builder.guard(GuardState.enemy(INFERRED_ENEMY_CAMP, INFERRED_GUARD_DEFENSE));
            }
            states.put(nodeId, builder.build());
        }
        return states;
    }

    private List<TaskState> toTaskStates(JSONArray tasks) {
        if (tasks == null) {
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
            if (RESOURCE_FAST_HORSE.equals(type)
                    || RESOURCE_SHORT_HORSE.equals(type)
                    || EFFECT_MOVE_MULTIPLIER.equals(effect)
                    || RESOURCE_RUSH_SPEED.equals(type)) {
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
            if (event == null || !EVENT_PROCESS_COMPLETE.equals(event.getString("type"))) {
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
            if (event == null || !EVENT_ACTION_REJECTED.equals(event.getString("type"))) {
                if (event == null || event.getString("errorCode") == null) {
                    continue;
                }
            }
            JSONObject payload = event.getJSONObject("payload") == null ? event : event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != playerId) {
                continue;
            }
            if (ERROR_PROCESS_REQUIRED.equals(payload.getString("errorCode"))) {
                processRequiredNodes.add(currentNodeId.orElseThrow());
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
            if (EVENT_RESOURCE_CLAIM.equals(type)) {
                knownResourceInventory.merge(resourceType, 1, Integer::sum);
            } else if (EVENT_RESOURCE_USE.equals(type)) {
                knownResourceInventory.computeIfPresent(resourceType, (key, count) -> count > 1 ? count - 1 : null);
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
            if (!ERROR_MOVE_BLOCKED_BY_GUARD.equals(payload.getString("errorCode"))) {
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
            if (EVENT_GUARD_BREAK.equals(type) || EVENT_FORCED_PASS.equals(type) || EVENT_NODE_ENTER.equals(type)) {
                firstText(payload, "targetNodeId", "nodeId").ifPresent(inferredEnemyGuardNodes::remove);
            }
        }
    }

    private void rememberSubmittedMoveTarget(Decision decision) {
        if (decision.actions().isEmpty()) {
            lastMoveTargetNodeId = null;
            return;
        }
        com.huawei.game.demo.official.tier.l5.protocol.RoleActionCommand action = decision.primaryAction();
        if (ACTION_MOVE.equals(action.getAction()) && action.getTargetNodeId() != null && !action.getTargetNodeId().isBlank()) {
            lastMoveTargetNodeId = action.getTargetNodeId();
        } else {
            lastMoveTargetNodeId = null;
        }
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
            parseEdge(edges.getJSONObject(i)).ifPresent(this::addEdgeIfNew);
        }
    }

    private JSONArray edgesFrom(JSONObject data) {
        if (data == null) {
            return new JSONArray();
        }
        JSONObject map = data.getJSONObject("map");
        if (map != null && map.getJSONArray("edges") != null) {
            return map.getJSONArray("edges");
        }
        JSONArray edges = data.getJSONArray("edges");
        return edges == null ? new JSONArray() : edges;
    }

    private Optional<ParsedEdge> parseEdge(JSONObject edge) {
        if (edge == null) {
            return Optional.empty();
        }
        Optional<String> from = firstText(edge, "fromNode", "fromNodeId", "from");
        Optional<String> to = firstText(edge, "toNode", "toNodeId", "to");
        if (from.isEmpty() || to.isEmpty()) {
            return Optional.empty();
        }
        int distance = Math.max(1, edge.getIntValue("distance"));
        boolean bidirectional = !edge.containsKey("bidirectional") || edge.getBooleanValue("bidirectional");
        return Optional.of(new ParsedEdge(from.orElseThrow(), to.orElseThrow(), distance, bidirectional));
    }

    private void addEdgeIfNew(ParsedEdge edge) {
        if (!addedEdges.add(edge.key())) {
            return;
        }
        if (edge.bidirectional()) {
            graph.addBidirectionalEdge(edge.fromNodeId(), edge.toNodeId(), edge.distance());
        } else {
            graph.addDirectedEdge(edge.fromNodeId(), edge.toNodeId(), edge.distance());
        }
    }

    private String textOrDefault(JSONObject object, String key, String defaultValue) {
        String value = object.getString(key);
        return value == null ? defaultValue : value;
    }

    private Optional<String> firstText(JSONObject object, String... keys) {
        if (object == null) {
            return Optional.empty();
        }
        for (String key : keys) {
            String value = object.getString(key);
            if (value != null && !value.isBlank()) {
                return Optional.of(value);
            }
        }
        return Optional.empty();
    }

    private record ParsedEdge(String fromNodeId, String toNodeId, int distance, boolean bidirectional) {
        private String key() {
            return fromNodeId + "->" + toNodeId + ":" + distance + ":" + bidirectional;
        }
    }
}
