package com.huawei.game.demo.official.tier.l1;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.tier.l1.client.DemoAgent;
import com.huawei.game.demo.official.tier.l1.map.MapGraph;
import com.huawei.game.demo.official.tier.l1.protocol.ProtocolMessages;
import com.huawei.game.demo.official.tier.l1.strategy.Decision;
import com.huawei.game.demo.official.tier.l1.strategy.L1StrategyConfig;
import com.huawei.game.demo.official.tier.l1.strategy.StarterBlockerStrategy;
import com.huawei.game.demo.official.tier.l1.world.GuardState;
import com.huawei.game.demo.official.tier.l1.world.NodeState;
import com.huawei.game.demo.official.tier.l1.world.PlayerState;
import com.huawei.game.demo.official.tier.l1.world.TaskState;
import com.huawei.game.demo.official.tier.l1.world.WorldState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class L1StarterBlockerAgent implements DemoAgent {
    private final int playerId;
    private final StarterBlockerStrategy strategy;
    private final Set<String> addedEdges = new HashSet<>();
    private final Set<String> processedProcessNodes = new HashSet<>();
    private MapGraph graph = new MapGraph();
    private String knownGateNodeId;
    private String knownDestinationNodeId;

    public L1StarterBlockerAgent(int playerId, L1StrategyConfig config) {
        this.playerId = playerId;
        this.strategy = new StarterBlockerStrategy(config);
    }

    @Override
    public void onStart(JSONObject startData) {
        graph = new MapGraph();
        addedEdges.clear();
        processedProcessNodes.clear();
        knownGateNodeId = null;
        knownDestinationNodeId = null;
        addEdges(edgesFrom(startData));
        rememberMapRoles(toNodeStates(nodesFrom(startData)));
    }

    @Override
    public String onInquire(JSONObject inquireData) {
        addEdges(edgesFrom(inquireData));
        rememberProcessCompletions(inquireData.getJSONArray("events"));
        WorldState world = toWorldState(inquireData);
        Decision decision = strategy.decide(world);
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
                .resources(toResourceCounts(player.getJSONObject("resources")))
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
                    .nodeType(node.getString("nodeType"))
                    .processType(node.getString("processType"))
                    .terminal(node.getBooleanValue("terminal") || node.getBooleanValue("isTerminal"))
                    .start(node.getBooleanValue("start") || node.getBooleanValue("isStart"))
                    .hasObstacle(node.getBooleanValue("hasObstacle") || node.getBooleanValue("blocked"))
                    .processRound(node.getIntValue("processRound"))
                    .resourceStock(toResourceCounts(node.getJSONObject("resourceStock")));
            parseGuard(node.getJSONObject("guard")).ifPresent(builder::guard);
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
            firstText(payload, "targetNodeId", "nodeId").ifPresent(processedProcessNodes::add);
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
