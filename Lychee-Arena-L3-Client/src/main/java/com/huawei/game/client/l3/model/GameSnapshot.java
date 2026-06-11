package com.huawei.game.client.l3.model;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

public class GameSnapshot {
    private final int selfPlayerId;
    private String matchId = "match_001";
    private int round = 1;
    private PlayerState self;
    private final Map<String, List<String>> graph = new LinkedHashMap<>();
    private final Map<String, JSONObject> nodes = new LinkedHashMap<>();
    private final List<JSONObject> tasks = new ArrayList<>();

    public GameSnapshot(int selfPlayerId) {
        this.selfPlayerId = selfPlayerId;
    }

    public void updateStart(JSONObject start) {
        if (start == null) {
            return;
        }
        matchId = stringOrDefault(start.getString("matchId"), matchId);
        JSONArray startNodes = start.getJSONArray("nodes");
        if (startNodes != null) {
            for (int i = 0; i < startNodes.size(); i++) {
                JSONObject node = startNodes.getJSONObject(i);
                if (node != null && node.getString("nodeId") != null) {
                    nodes.put(node.getString("nodeId"), node);
                }
            }
        }
        JSONArray edges = start.getJSONArray("edges");
        if (edges != null) {
            for (int i = 0; i < edges.size(); i++) {
                JSONObject edge = edges.getJSONObject(i);
                if (edge == null) {
                    continue;
                }
                String from = firstNonBlank(edge.getString("fromNode"), edge.getString("fromNodeId"));
                String to = firstNonBlank(edge.getString("toNode"), edge.getString("toNodeId"));
                if (from == null || to == null) {
                    continue;
                }
                addEdge(from, to);
                if (!edge.containsKey("bidirectional") || edge.getBooleanValue("bidirectional")) {
                    addEdge(to, from);
                }
            }
        }
    }

    public void updateInquire(JSONObject inquire) {
        if (inquire == null) {
            return;
        }
        matchId = stringOrDefault(inquire.getString("matchId"), matchId);
        round = inquire.getIntValue("round");
        JSONArray players = inquire.getJSONArray("players");
        if (players != null) {
            for (int i = 0; i < players.size(); i++) {
                JSONObject player = players.getJSONObject(i);
                if (player != null && player.getIntValue("playerId") == selfPlayerId) {
                    self = PlayerState.fromJson(player);
                    break;
                }
            }
        }
        JSONArray nodeStates = inquire.getJSONArray("nodes");
        if (nodeStates != null && !nodeStates.isEmpty()) {
            nodes.clear();
            for (int i = 0; i < nodeStates.size(); i++) {
                JSONObject node = nodeStates.getJSONObject(i);
                if (node != null && node.getString("nodeId") != null) {
                    nodes.put(node.getString("nodeId"), node);
                }
            }
        }
        JSONArray taskStates = inquire.getJSONArray("tasks");
        if (taskStates != null) {
            tasks.clear();
            for (int i = 0; i < taskStates.size(); i++) {
                JSONObject task = taskStates.getJSONObject(i);
                if (task != null) {
                    tasks.add(task);
                }
            }
        }
    }

    public String nextHop(String fromNodeId, String targetNodeId) {
        String openRoute = nextHop(fromNodeId, targetNodeId, true);
        if (openRoute != null) {
            return openRoute;
        }
        return nextHop(fromNodeId, targetNodeId, false);
    }

    private String nextHop(String fromNodeId, String targetNodeId, boolean avoidObstacles) {
        if (fromNodeId == null || targetNodeId == null || fromNodeId.equals(targetNodeId)) {
            return null;
        }
        Queue<String> queue = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        Map<String, String> previous = new HashMap<>();
        queue.add(fromNodeId);
        visited.add(fromNodeId);
        while (!queue.isEmpty()) {
            String current = queue.remove();
            for (String next : graph.getOrDefault(current, Collections.emptyList())) {
                if (avoidObstacles && !next.equals(targetNodeId) && hasObstacle(next)) {
                    continue;
                }
                if (!visited.add(next)) {
                    continue;
                }
                previous.put(next, current);
                if (next.equals(targetNodeId)) {
                    return unwindFirstStep(fromNodeId, targetNodeId, previous);
                }
                queue.add(next);
            }
        }
        return null;
    }

    private String unwindFirstStep(String start, String target, Map<String, String> previous) {
        String cursor = target;
        String parent = previous.get(cursor);
        while (parent != null && !parent.equals(start)) {
            cursor = parent;
            parent = previous.get(cursor);
        }
        return parent == null ? null : cursor;
    }

    private boolean hasObstacle(String nodeId) {
        JSONObject node = nodes.get(nodeId);
        return node != null && node.getBooleanValue("hasObstacle");
    }

    private void addEdge(String from, String to) {
        graph.computeIfAbsent(from, ignored -> new ArrayList<>()).add(to);
    }

    private String firstNonBlank(String first, String second) {
        if (first != null && !first.trim().isEmpty()) {
            return first;
        }
        if (second != null && !second.trim().isEmpty()) {
            return second;
        }
        return null;
    }

    private String stringOrDefault(String value, String defaultValue) {
        return value == null || value.trim().isEmpty() ? defaultValue : value;
    }

    public String getMatchId() {
        return matchId;
    }

    public int getRound() {
        return round;
    }

    public void setRound(int round) {
        this.round = round;
    }

    public PlayerState getSelf() {
        return self;
    }

    public Map<String, JSONObject> getNodes() {
        return nodes;
    }

    public List<JSONObject> getTasks() {
        return tasks;
    }
}
