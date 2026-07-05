package com.huawei.game.client.l4.model;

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
    private String matchId = "";
    private int round = 1;
    private int durationRound = 600;
    private String phase = "NORMAL";
    private PlayerState self;
    private PlayerState opponent;
    private final Map<Integer, PlayerState> players = new LinkedHashMap<>();
    private final Map<String, List<EdgeInfo>> graph = new LinkedHashMap<>();
    private final Map<String, JSONObject> nodes = new LinkedHashMap<>();
    private final List<JSONObject> tasks = new ArrayList<>();
    private final List<JSONObject> contests = new ArrayList<>();
    private final List<JSONObject> bounties = new ArrayList<>();
    private final List<JSONObject> taskTemplates = new ArrayList<>();
    private final List<JSONObject> events = new ArrayList<>();
    private final List<JSONObject> actionResults = new ArrayList<>();
    private final List<JSONObject> activeWeather = new ArrayList<>();
    private final List<JSONObject> forecastWeather = new ArrayList<>();
    private final List<JSONObject> weatherSchedule = new ArrayList<>();

    public GameSnapshot(int selfPlayerId) {
        this.selfPlayerId = selfPlayerId;
    }

    public void updateStart(JSONObject start) {
        if (start == null) {
            return;
        }
        matchId = stringOrDefault(start.getString("matchId"), matchId);
        durationRound = positiveOrDefault(start.getIntValue("durationRound"), durationRound);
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
                addEdge(from, to, edge);
                if (!edge.containsKey("bidirectional") || edge.getBooleanValue("bidirectional")) {
                    addEdge(to, from, edge);
                }
            }
        }
        replaceObjectList(start.getJSONArray("weatherSchedule"), weatherSchedule);
        if (weatherSchedule.isEmpty()) {
            replaceObjectList(start.getJSONArray("weatherEvents"), weatherSchedule);
        }
        replaceObjectList(start.getJSONArray("taskTemplates"), taskTemplates);
    }

    public void updateInquire(JSONObject inquire) {
        if (inquire == null) {
            return;
        }
        matchId = stringOrDefault(inquire.getString("matchId"), matchId);
        round = inquire.getIntValue("round");
        durationRound = positiveOrDefault(inquire.getIntValue("durationRound"), durationRound);
        phase = stringOrDefault(inquire.getString("phase"), phase);
        JSONArray players = inquire.getJSONArray("players");
        if (players != null) {
            this.players.clear();
            opponent = null;
            for (int i = 0; i < players.size(); i++) {
                JSONObject player = players.getJSONObject(i);
                if (player == null) {
                    continue;
                }
                PlayerState parsed = PlayerState.fromJson(player);
                this.players.put(parsed.getPlayerId(), parsed);
                if (parsed.getPlayerId() == selfPlayerId) {
                    self = parsed;
                } else if (opponent == null) {
                    opponent = parsed;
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
        JSONArray edges = inquire.getJSONArray("edges");
        if (edges != null && !edges.isEmpty()) {
            graph.clear();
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
                addEdge(from, to, edge);
                if (!edge.containsKey("bidirectional") || edge.getBooleanValue("bidirectional")) {
                    addEdge(to, from, edge);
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
        updateObjectList(inquire.getJSONArray("contests"), contests);
        updateObjectList(inquire.getJSONArray("bounties"), bounties);
        JSONArray eventStates = inquire.getJSONArray("events");
        if (eventStates == null || eventStates.isEmpty()) {
            eventStates = inquire.getJSONArray("messages");
        }
        updateObjectList(eventStates, events);
        updateObjectList(inquire.getJSONArray("actionResults"), actionResults);
        JSONObject weather = inquire.getJSONObject("weather");
        if (weather != null) {
            replaceObjectList(weather.getJSONArray("active"), activeWeather);
            replaceObjectList(weather.getJSONArray("forecast"), forecastWeather);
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
            for (EdgeInfo edge : graph.getOrDefault(current, Collections.emptyList())) {
                String next = edge.getToNodeId();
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

    public List<String> path(String fromNodeId, String targetNodeId, boolean avoidObstacles, boolean avoidEnemyGuards) {
        if (fromNodeId == null || targetNodeId == null) {
            return Collections.emptyList();
        }
        if (fromNodeId.equals(targetNodeId)) {
            return Collections.singletonList(fromNodeId);
        }
        Queue<String> queue = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        Map<String, String> previous = new HashMap<>();
        queue.add(fromNodeId);
        visited.add(fromNodeId);
        while (!queue.isEmpty()) {
            String current = queue.remove();
            for (EdgeInfo edge : graph.getOrDefault(current, Collections.emptyList())) {
                String next = edge.getToNodeId();
                if (avoidObstacles && !next.equals(targetNodeId) && hasObstacle(next)) {
                    continue;
                }
                if (avoidEnemyGuards && !next.equals(targetNodeId) && hasEnemyGuard(next)) {
                    continue;
                }
                if (!visited.add(next)) {
                    continue;
                }
                previous.put(next, current);
                if (next.equals(targetNodeId)) {
                    return unwindPath(fromNodeId, targetNodeId, previous);
                }
                queue.add(next);
            }
        }
        return Collections.emptyList();
    }

    public int hopDistance(String fromNodeId, String targetNodeId) {
        List<String> path = path(fromNodeId, targetNodeId, false, false);
        return path.isEmpty() ? Integer.MAX_VALUE : Math.max(0, path.size() - 1);
    }

    /**
     * 判断在绕开指定节点后，是否仍能从起点到达目标点。
     */
    public boolean canReachAvoidingNode(String fromNodeId, String targetNodeId, String blockedNodeId,
                                        boolean avoidObstacles, boolean avoidEnemyGuards) {
        if (fromNodeId == null || targetNodeId == null || blockedNodeId == null
                || fromNodeId.equals(blockedNodeId) || targetNodeId.equals(blockedNodeId)) {
            return false;
        }
        Queue<String> queue = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        queue.add(fromNodeId);
        visited.add(fromNodeId);
        while (!queue.isEmpty()) {
            String current = queue.remove();
            for (EdgeInfo edge : graph.getOrDefault(current, Collections.emptyList())) {
                String next = edge.getToNodeId();
                if (blockedNodeId.equals(next)) {
                    continue;
                }
                if (avoidObstacles && !next.equals(targetNodeId) && hasObstacle(next)) {
                    continue;
                }
                if (avoidEnemyGuards && !next.equals(targetNodeId) && hasEnemyGuard(next)) {
                    continue;
                }
                if (next.equals(targetNodeId)) {
                    return true;
                }
                if (visited.add(next)) {
                    queue.add(next);
                }
            }
        }
        return false;
    }

    private List<String> unwindPath(String start, String target, Map<String, String> previous) {
        List<String> path = new ArrayList<>();
        String cursor = target;
        path.add(cursor);
        while (!cursor.equals(start)) {
            cursor = previous.get(cursor);
            if (cursor == null) {
                return Collections.emptyList();
            }
            path.add(cursor);
        }
        Collections.reverse(path);
        return path;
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

    private boolean hasEnemyGuard(String nodeId) {
        JSONObject guard = guardAt(nodeId);
        if (guard == null || guard.getIntValue("defense") <= 0 || self == null) {
            return false;
        }
        String owner = guard.getString("ownerTeamId");
        return owner != null && !owner.equals(self.getTeamId());
    }

    private void addEdge(String from, String to, JSONObject source) {
        graph.computeIfAbsent(from, ignored -> new ArrayList<>()).add(EdgeInfo.fromJson(to, source));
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

    private int positiveOrDefault(int value, int defaultValue) {
        return value > 0 ? value : defaultValue;
    }

    private void updateObjectList(JSONArray source, List<JSONObject> target) {
        if (source == null) {
            return;
        }
        replaceObjectList(source, target);
    }

    private void replaceObjectList(JSONArray source, List<JSONObject> target) {
        target.clear();
        if (source == null) {
            return;
        }
        for (int i = 0; i < source.size(); i++) {
            JSONObject item = source.getJSONObject(i);
            if (item != null) {
                target.add(item);
            }
        }
    }

    public boolean isNode(String nodeId) {
        return nodes.containsKey(nodeId);
    }

    public boolean isRushPhase() {
        return "RUSH".equalsIgnoreCase(phase);
    }

    public boolean isObstacle(String nodeId) {
        return hasObstacle(nodeId);
    }

    public JSONObject node(String nodeId) {
        return nodes.get(nodeId);
    }

    public JSONObject guardAt(String nodeId) {
        JSONObject node = nodes.get(nodeId);
        return node == null ? null : node.getJSONObject("guard");
    }

    public boolean hasActiveEnemyGuard(String nodeId) {
        return hasEnemyGuard(nodeId);
    }

    public List<String> neighbors(String nodeId) {
        List<String> neighbors = new ArrayList<>();
        for (EdgeInfo edge : graph.getOrDefault(nodeId, Collections.emptyList())) {
            neighbors.add(edge.getToNodeId());
        }
        return neighbors;
    }

    public List<EdgeInfo> edgesFrom(String nodeId) {
        return Collections.unmodifiableList(graph.getOrDefault(nodeId, Collections.emptyList()));
    }

    public String getMatchId() {
        return matchId;
    }

    public int getRound() {
        return round;
    }

    public int getDurationRound() {
        return durationRound;
    }

    public void setRound(int round) {
        this.round = round;
    }

    public PlayerState getSelf() {
        return self;
    }

    public PlayerState getOpponent() {
        return opponent;
    }

    public Map<Integer, PlayerState> getPlayers() {
        return players;
    }

    public String getPhase() {
        return phase;
    }

    public Map<String, JSONObject> getNodes() {
        return nodes;
    }

    public List<JSONObject> getTasks() {
        return tasks;
    }

    public List<JSONObject> getTaskTemplates() {
        return Collections.unmodifiableList(taskTemplates);
    }

    public List<JSONObject> getContests() {
        return contests;
    }

    public List<JSONObject> getBounties() {
        return bounties;
    }

    public List<JSONObject> getEvents() {
        return events;
    }

    public List<JSONObject> getActionResults() {
        return actionResults;
    }

    public List<JSONObject> getActiveWeather() {
        return Collections.unmodifiableList(activeWeather);
    }

    public List<JSONObject> getForecastWeather() {
        return Collections.unmodifiableList(forecastWeather);
    }

    public List<JSONObject> getWeatherSchedule() {
        return Collections.unmodifiableList(weatherSchedule);
    }

    public static class EdgeInfo {
        private final String toNodeId;
        private final String routeType;
        private final int distance;

        private EdgeInfo(String toNodeId, String routeType, int distance) {
            this.toNodeId = toNodeId;
            this.routeType = routeType;
            this.distance = distance;
        }

        private static EdgeInfo fromJson(String toNodeId, JSONObject source) {
            int distance = source.getIntValue("distance");
            if (distance <= 0) {
                distance = 1;
            }
            return new EdgeInfo(toNodeId, source.getString("routeType"), distance);
        }

        public String getToNodeId() {
            return toNodeId;
        }

        public String getRouteType() {
            return routeType;
        }

        public int getDistance() {
            return distance;
        }
    }
}
