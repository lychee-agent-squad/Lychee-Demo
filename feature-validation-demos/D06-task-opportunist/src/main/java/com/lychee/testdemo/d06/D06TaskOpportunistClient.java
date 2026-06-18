package com.lychee.testdemo.d06;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;

public class D06TaskOpportunistClient {
    private static final DemoMode MODE = DemoMode.TASK_OPPORTUNIST;
    private static final int DEFAULT_PLAYER_ID = 6606;
    private static final String DEFAULT_NAME = "D06-task-opportunist";
    private static final String VERSION = "d06-java";

    public static void main(String[] args) throws Exception {
        Config config = Config.parse(args, DEFAULT_PLAYER_ID, DEFAULT_NAME);
        try (Trace trace = new Trace(config.logPath);
             ArenaClient client = new ArenaClient(config, trace)) {
            client.run(new AdaptiveStrategy(trace, MODE));
        }
    }

    enum DemoMode {
        WEATHER,
        RESOURCE,
        HORSE,
        TASK_OPPORTUNIST,
        TASK_FARMER
    }

    static final class ArenaClient implements Closeable {
        private final Config config;
        private final Trace trace;
        private final Socket socket;
        private final BufferedInputStream in;
        private final BufferedOutputStream out;
        private String matchId = "";
        private int startRound = 1;

        ArenaClient(Config config, Trace trace) throws IOException {
            this.config = config;
            this.trace = trace;
            this.socket = new Socket(config.host, config.port);
            this.socket.setTcpNoDelay(true);
            this.in = new BufferedInputStream(socket.getInputStream());
            this.out = new BufferedOutputStream(socket.getOutputStream());
        }

        void run(AdaptiveStrategy strategy) throws IOException {
            send(envelope("registration", object(
                    "playerId", config.playerId,
                    "playerName", config.playerName,
                    "version", VERSION)));
            trace.line("registered playerId=" + config.playerId + " mode=" + MODE);
            while (!socket.isClosed()) {
                JSONObject message = readMessage();
                if (message == null) {
                    return;
                }
                String name = message.getString("msg_name");
                JSONObject data = message.getJSONObject("msg_data");
                trace.line("in " + name + " round=" + intValue(data, "round", 0));
                if ("start".equals(name)) {
                    matchId = data.getString("matchId");
                    startRound = intValue(data, "round", 1);
                    strategy.onStart(data);
                    send(envelope("ready", object("matchId", matchId, "round", startRound,
                            "playerId", config.playerId)));
                } else if ("inquire".equals(name)) {
                    Decision decision = strategy.decide(data, config.playerId);
                    JSONObject action = object("matchId", matchId, "round", intValue(data, "round", 0),
                            "playerId", config.playerId);
                    JSONArray actions = new JSONArray();
                    if (decision.action != null) {
                        actions.add(decision.action);
                    }
                    action.put("actions", actions);
                    trace.line("decision round=" + intValue(data, "round", 0) + " " + decision.reason
                            + " actions=" + actions.toJSONString());
                    send(envelope("action", action));
                } else if ("error".equals(name)) {
                    trace.line("error " + data.toJSONString());
                } else if ("over".equals(name)) {
                    trace.line("over " + data.toJSONString());
                    return;
                }
            }
        }

        private JSONObject readMessage() throws IOException {
            byte[] prefixBytes = readExactly(5);
            if (prefixBytes == null) {
                return null;
            }
            int length = Integer.parseInt(new String(prefixBytes, StandardCharsets.US_ASCII));
            byte[] bodyBytes = readExactly(length);
            if (bodyBytes == null) {
                return null;
            }
            return JSON.parseObject(new String(bodyBytes, StandardCharsets.UTF_8));
        }

        private byte[] readExactly(int length) throws IOException {
            byte[] data = new byte[length];
            int offset = 0;
            while (offset < length) {
                int read = in.read(data, offset, length - offset);
                if (read < 0) {
                    return null;
                }
                offset += read;
            }
            return data;
        }

        private void send(JSONObject envelope) throws IOException {
            byte[] body = envelope.toJSONString().getBytes(StandardCharsets.UTF_8);
            String prefix = String.format(Locale.ROOT, "%05d", body.length);
            out.write(prefix.getBytes(StandardCharsets.US_ASCII));
            out.write(body);
            out.flush();
            trace.line("out " + envelope.getString("msg_name") + " bytes=" + body.length);
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }

    static final class AdaptiveStrategy {
        private final Trace trace;
        private final DemoMode mode;
        private final MapGraph graph = new MapGraph();
        private String processedCurrentNodeId;
        private final Set<String> attemptedClaims = new HashSet<>();
        private final Set<String> attemptedTasks = new HashSet<>();
        private String gateNodeId = "S14";
        private String terminalNodeId = "S15";
        private String activeProcessNodeId;
        private String lastNodeId = "";
        private String previousState = "";

        AdaptiveStrategy(Trace trace, DemoMode mode) {
            this.trace = trace;
            this.mode = mode;
        }

        void onStart(JSONObject start) {
            graph.load(start);
            JSONObject roles = gameplay(start) == null ? null : gameplay(start).getJSONObject("roles");
            if (roles != null) {
                gateNodeId = str(roles, "gateNodeId", gateNodeId);
                JSONArray terminals = roles.getJSONArray("terminalNodeIds");
                if (terminals != null && !terminals.isEmpty()) {
                    terminalNodeId = terminals.getString(0);
                }
            }
            for (Node node : graph.nodes.values()) {
                if (node.terminal) {
                    terminalNodeId = node.nodeId;
                }
                if ("GATE".equalsIgnoreCase(node.type) || "VERIFY".equalsIgnoreCase(node.processType)) {
                    gateNodeId = node.nodeId;
                }
            }
            trace.line("map nodes=" + graph.nodes.size() + " edges=" + graph.edgeCount
                    + " gate=" + gateNodeId + " terminal=" + terminalNodeId);
        }

        Decision decide(JSONObject inquire, int playerId) {
            JSONObject self = findSelf(inquire.getJSONArray("players"), playerId);
            if (self == null) {
                return Decision.of(action("WAIT"), "self missing -> WAIT");
            }

            Map<String, JSONObject> nodeStates = byNode(inquire.getJSONArray("nodes"));
            String state = str(self, "state", "IDLE");
            String currentNodeId = str(self, "currentNodeId", "");
            String nextNodeId = str(self, "nextNodeId", "");
            boolean verified = bool(self, "verified");
            boolean delivered = bool(self, "delivered");
            String phase = str(inquire, "phase", "NORMAL");
            int round = intValue(inquire, "round", 0);
            updateProcessMemory(self, currentNodeId, state);
            previousState = state;

            if (delivered || "DELIVERED".equals(state)) {
                return Decision.of(action("WAIT"), "delivered -> WAIT");
            }
            if ("RETIRED".equals(state)) {
                return Decision.empty("retired -> heartbeat");
            }
            if ("CONTESTING".equals(state)) {
                JSONObject contest = firstContest(inquire.getJSONArray("contests"), playerId);
                if (contest != null) {
                    return Decision.of(action("WINDOW_CARD", "contestId", contest.getString("contestId"),
                            "card", "ABSTAIN"), "contest -> ABSTAIN");
                }
                return Decision.empty("contest without visible id");
            }
            if ("PROCESSING".equals(state) || "VERIFYING".equals(state)
                    || "FORCED_PASSING".equals(state) || "RESTING".equals(state)
                    || "COST_BANKRUPT".equals(state)) {
                return Decision.empty(state + " -> heartbeat");
            }
            if ("MOVING".equals(state) || ("WAITING".equals(state) && !nextNodeId.isEmpty())) {
                return Decision.of(action("MOVE", "targetNodeId", nextNodeId),
                        state + " -> continue " + nextNodeId);
            }
            if (currentNodeId.isEmpty()) {
                return Decision.of(action("WAIT"), "no current node -> WAIT");
            }
            if (currentNodeId.equals(terminalNodeId) && verified) {
                return Decision.of(action("DELIVER"), "terminal and verified -> DELIVER");
            }
            if (currentNodeId.equals(gateNodeId) && !verified) {
                if ("RUSH".equals(phase)) {
                    if (anotherPlayerProcessingHere(inquire.getJSONArray("players"), playerId, gateNodeId)) {
                        return Decision.of(action("WAIT"), "gate occupied by processing player");
                    }
                    if (shouldYieldPublicObject(round, playerId)) {
                        return Decision.of(action("WAIT"), "yield gate lock");
                    }
                    JSONObject verify = action("VERIFY_GATE", "targetNodeId", gateNodeId);
                    if (mode == DemoMode.TASK_FARMER && intValue(self, "rushTacticUsedCount", 0) == 0) {
                        verify.put("rushTactic", "BREAK_ORDER");
                    }
                    return Decision.of(verify, "gate in RUSH -> VERIFY_GATE");
                }
                return Decision.of(action("WAIT"), "gate before RUSH -> WAIT");
            }

            JSONObject currentNodeState = nodeStates.get(currentNodeId);
            Node current = graph.nodes.get(currentNodeId);
            if (requiresProcess(current, currentNodeState) && !currentNodeId.equals(processedCurrentNodeId)) {
                if (anotherPlayerProcessingHere(inquire.getJSONArray("players"), playerId, currentNodeId)) {
                    return Decision.of(action("WAIT"), "process occupied at " + currentNodeId);
                }
                if (shouldYieldPublicObject(round, playerId)) {
                    return Decision.of(action("WAIT"), "yield process lock " + currentNodeId);
                }
                activeProcessNodeId = currentNodeId;
                return Decision.of(action("PROCESS", "targetNodeId", currentNodeId),
                        "mandatory process " + currentNodeId);
            }

            Decision resourceUse = useHelpfulResource(self);
            if (resourceUse != null) {
                return resourceUse;
            }
            Decision taskHere = claimCurrentTask(inquire, currentNodeId, round);
            if (taskHere != null) {
                return taskHere;
            }
            Decision claimHere = claimCurrentResource(currentNodeState, currentNodeId);
            if (claimHere != null) {
                return claimHere;
            }

            String goal = chooseGoal(inquire, self, currentNodeId, verified, round);
            RouteProfile profile = routeProfile(inquire);
            String step = graph.nextStep(currentNodeId, goal, profile);
            if (step == null || step.isEmpty()) {
                return Decision.of(action("WAIT"), "no route to " + goal + " -> WAIT");
            }
            JSONObject targetState = nodeStates.get(step);
            if (targetState != null && targetState.getBooleanValue("hasObstacle")) {
                return Decision.of(action("CLEAR", "targetNodeId", step), "clear obstacle before " + step);
            }
            return Decision.of(action("MOVE", "targetNodeId", step),
                    mode + " route " + currentNodeId + " -> " + step + " toward " + goal);
        }

        private Decision useHelpfulResource(JSONObject self) {
            if (resourceCount(self, "ICE_BOX") > 0 && self.getDoubleValue("freshness") <= 96.5D) {
                return Decision.of(action("USE_RESOURCE", "resourceType", "ICE_BOX"), "use ICE_BOX");
            }
            if ((mode == DemoMode.HORSE || mode == DemoMode.RESOURCE || mode == DemoMode.TASK_FARMER)
                    && !hasMoveBuff(self)) {
                if (resourceCount(self, "FAST_HORSE") > 0) {
                    return Decision.of(action("USE_RESOURCE", "resourceType", "FAST_HORSE"), "use FAST_HORSE");
                }
                if (resourceCount(self, "SHORT_HORSE") > 0) {
                    return Decision.of(action("USE_RESOURCE", "resourceType", "SHORT_HORSE"), "use SHORT_HORSE");
                }
            }
            return null;
        }

        private Decision claimCurrentResource(JSONObject nodeState, String currentNodeId) {
            if (nodeState == null || !shouldClaimResources()) {
                return null;
            }
            for (String type : resourcePriority()) {
                if ("BOAT_RIGHT".equals(type) && mode != DemoMode.RESOURCE) {
                    continue;
                }
                if (stock(nodeState, type) <= 0) {
                    continue;
                }
                String key = currentNodeId + ":" + type;
                if (attemptedClaims.add(key)) {
                    return Decision.of(action("CLAIM_RESOURCE", "targetNodeId", currentNodeId,
                            "resourceType", type), "claim " + type + " at " + currentNodeId);
                }
            }
            return null;
        }

        private Decision claimCurrentTask(JSONObject inquire, String currentNodeId, int round) {
            if (!(mode == DemoMode.TASK_OPPORTUNIST || mode == DemoMode.TASK_FARMER)) {
                return null;
            }
            JSONArray tasks = inquire.getJSONArray("tasks");
            if (tasks == null) {
                return null;
            }
            for (int i = 0; i < tasks.size(); i++) {
                JSONObject task = tasks.getJSONObject(i);
                String taskId = task.getString("taskId");
                if (!taskAvailable(task, round) || attemptedTasks.contains(taskId)) {
                    continue;
                }
                if (Objects.equals(currentNodeId, task.getString("nodeId"))) {
                    attemptedTasks.add(taskId);
                    return Decision.of(action("CLAIM_TASK", "taskId", taskId),
                            "claim task " + taskId + " at " + currentNodeId);
                }
            }
            return null;
        }

        private String chooseGoal(JSONObject inquire, JSONObject self, String currentNodeId,
                                  boolean verified, int round) {
            String deliveryGoal = verified ? terminalNodeId : gateNodeId;
            if (mode == DemoMode.RESOURCE || mode == DemoMode.HORSE) {
                String resourceGoal = chooseResourceGoal(inquire, currentNodeId, deliveryGoal, round);
                if (resourceGoal != null) {
                    return resourceGoal;
                }
            }
            if (mode == DemoMode.TASK_OPPORTUNIST || mode == DemoMode.TASK_FARMER) {
                String taskGoal = chooseTaskGoal(inquire, currentNodeId, deliveryGoal, round);
                if (taskGoal != null) {
                    return taskGoal;
                }
            }
            return deliveryGoal;
        }

        private String chooseResourceGoal(JSONObject inquire, String currentNodeId, String deliveryGoal, int round) {
            if (!shouldClaimResources()) {
                return null;
            }
            int maxRound = mode == DemoMode.HORSE ? 260 : 310;
            if (round > maxRound) {
                return null;
            }
            JSONArray nodes = inquire.getJSONArray("nodes");
            String best = null;
            int bestCost = Integer.MAX_VALUE;
            int direct = graph.pathCost(currentNodeId, deliveryGoal, routeProfile(inquire));
            for (int i = 0; nodes != null && i < nodes.size(); i++) {
                JSONObject node = nodes.getJSONObject(i);
                String nodeId = node.getString("nodeId");
                for (String type : resourcePriority()) {
                    if (stock(node, type) <= 0 || attemptedClaims.contains(nodeId + ":" + type)) {
                        continue;
                    }
                    int toResource = graph.pathCost(currentNodeId, nodeId, routeProfile(inquire));
                    int toDelivery = graph.pathCost(nodeId, deliveryGoal, routeProfile(inquire));
                    if (toResource == Integer.MAX_VALUE || toDelivery == Integer.MAX_VALUE) {
                        continue;
                    }
                    int extra = toResource + toDelivery - direct;
                    int allowance = mode == DemoMode.HORSE ? 90000 : 150000;
                    if (extra <= allowance && toResource < bestCost) {
                        best = nodeId;
                        bestCost = toResource;
                    }
                }
            }
            return best;
        }

        private String chooseTaskGoal(JSONObject inquire, String currentNodeId, String deliveryGoal, int round) {
            JSONArray tasks = inquire.getJSONArray("tasks");
            if (tasks == null || round > (mode == DemoMode.TASK_FARMER ? 360 : 240)) {
                return null;
            }
            String best = null;
            int bestCost = Integer.MAX_VALUE;
            int direct = graph.pathCost(currentNodeId, deliveryGoal, routeProfile(inquire));
            for (int i = 0; i < tasks.size(); i++) {
                JSONObject task = tasks.getJSONObject(i);
                String taskId = task.getString("taskId");
                String nodeId = task.getString("nodeId");
                if (!taskAvailable(task, round) || attemptedTasks.contains(taskId)) {
                    continue;
                }
                int toTask = graph.pathCost(currentNodeId, nodeId, routeProfile(inquire));
                int toDelivery = graph.pathCost(nodeId, deliveryGoal, routeProfile(inquire));
                if (toTask == Integer.MAX_VALUE || toDelivery == Integer.MAX_VALUE) {
                    continue;
                }
                int extra = toTask + toDelivery - direct;
                int slackRounds = task.getIntValue("expireRound") - round - task.getIntValue("processRound");
                int estimatedRounds = Math.max(1, toTask / 1000);
                int allowance = mode == DemoMode.TASK_FARMER ? 150000 : 70000;
                if (extra <= allowance && estimatedRounds + 8 < slackRounds && toTask < bestCost) {
                    best = nodeId;
                    bestCost = toTask;
                }
            }
            return best;
        }

        private boolean taskAvailable(JSONObject task, int round) {
            return task != null
                    && task.getBooleanValue("active")
                    && !task.getBooleanValue("completed")
                    && !task.getBooleanValue("failed")
                    && task.getIntValue("ownerPlayerId") == 0
                    && task.getIntValue("expireRound") > round + Math.max(3, task.getIntValue("processRound") + 3);
        }

        private boolean shouldClaimResources() {
            return mode == DemoMode.RESOURCE || mode == DemoMode.HORSE || mode == DemoMode.TASK_FARMER;
        }

        private List<String> resourcePriority() {
            if (mode == DemoMode.HORSE) {
                return Arrays.asList("FAST_HORSE", "SHORT_HORSE");
            }
            if (mode == DemoMode.TASK_FARMER) {
                return Arrays.asList("ICE_BOX", "FAST_HORSE", "SHORT_HORSE");
            }
            return Arrays.asList("ICE_BOX", "FAST_HORSE", "SHORT_HORSE", "PASS_TOKEN",
                    "OFFICIAL_PERMIT", "INTEL", "BOAT_RIGHT");
        }

        private RouteProfile routeProfile(JSONObject inquire) {
            RouteProfile profile = new RouteProfile();
            if (mode == DemoMode.WEATHER) {
                profile.weatherAware = true;
                JSONObject weather = inquire.getJSONObject("weather");
                JSONArray active = weather == null ? null : weather.getJSONArray("active");
                for (int i = 0; active != null && i < active.size(); i++) {
                    String type = active.getJSONObject(i).getString("type");
                    if ("HEAVY_RAIN".equals(type)) {
                        profile.avoidWater = true;
                    }
                    if ("MOUNTAIN_FOG".equals(type)) {
                        profile.avoidMountain = true;
                    }
                    if ("HOT".equals(type)) {
                        profile.preferShort = true;
                    }
                }
            } else if (mode == DemoMode.RESOURCE || mode == DemoMode.TASK_FARMER) {
                profile.safe = true;
            } else if (mode == DemoMode.HORSE) {
                profile.fast = true;
            }
            return profile;
        }

        private boolean requiresProcess(Node node, JSONObject nodeState) {
            String processType = nodeState == null ? null : nodeState.getString("processType");
            if ((processType == null || processType.trim().isEmpty()) && node != null) {
                processType = node.processType;
            }
            return processType != null
                    && !processType.trim().isEmpty()
                    && !"VERIFY".equalsIgnoreCase(processType);
        }

        private boolean shouldYieldPublicObject(int round, int playerId) {
            return round > 0 && Math.floorMod(round, 7) != Math.floorMod(playerId, 7);
        }

        private boolean anotherPlayerProcessingHere(JSONArray players, int playerId, String nodeId) {
            if (players == null || nodeId == null || nodeId.isEmpty()) {
                return false;
            }
            for (int i = 0; i < players.size(); i++) {
                JSONObject player = players.getJSONObject(i);
                if (player.getIntValue("playerId") == playerId) {
                    continue;
                }
                if (!nodeId.equals(str(player, "currentNodeId", ""))) {
                    continue;
                }
                String state = str(player, "state", "");
                if ("PROCESSING".equals(state) || "VERIFYING".equals(state) || "FORCED_PASSING".equals(state)) {
                    return true;
                }
                JSONObject process = player.getJSONObject("currentProcess");
                if (process != null && nodeId.equals(str(process, "targetNodeId", ""))) {
                    return true;
                }
            }
            return false;
        }

        private void updateProcessMemory(JSONObject self, String currentNodeId, String state) {
            if (!Objects.equals(currentNodeId, lastNodeId)) {
                processedCurrentNodeId = null;
                lastNodeId = currentNodeId;
            }
            JSONObject process = self.getJSONObject("currentProcess");
            if (process != null) {
                String target = str(process, "targetNodeId", "");
                if (!target.isEmpty()) {
                    activeProcessNodeId = target;
                }
            }
            if (activeProcessNodeId != null && "IDLE".equals(state)
                    && Objects.equals(currentNodeId, activeProcessNodeId)
                    && ("PROCESSING".equals(previousState) || previousState.isEmpty())) {
                processedCurrentNodeId = activeProcessNodeId;
                trace.line("processed current stay remembered " + activeProcessNodeId);
                activeProcessNodeId = null;
            }
        }
    }

    static final class RouteProfile {
        boolean safe;
        boolean fast;
        boolean weatherAware;
        boolean avoidWater;
        boolean avoidMountain;
        boolean preferShort;
    }

    static final class MapGraph {
        private final Map<String, Node> nodes = new HashMap<>();
        private final Map<String, List<Edge>> adjacency = new HashMap<>();
        private int edgeCount;

        void load(JSONObject start) {
            nodes.clear();
            adjacency.clear();
            JSONArray nodeArray = start == null ? null : start.getJSONArray("nodes");
            JSONArray edgeArray = start == null ? null : start.getJSONArray("edges");
            JSONObject map = start == null ? null : start.getJSONObject("map");
            if (nodeArray == null && map != null) {
                nodeArray = map.getJSONArray("nodes");
            }
            if (edgeArray == null && map != null) {
                edgeArray = map.getJSONArray("edges");
            }
            if (nodeArray != null) {
                for (int i = 0; i < nodeArray.size(); i++) {
                    JSONObject source = nodeArray.getJSONObject(i);
                    Node node = new Node();
                    node.nodeId = source.getString("nodeId");
                    node.type = source.getString("type");
                    node.processType = source.getString("processType");
                    node.processRound = source.getIntValue("processRound");
                    node.terminal = source.getBooleanValue("terminal");
                    nodes.put(node.nodeId, node);
                }
            }
            edgeCount = 0;
            if (edgeArray != null) {
                for (int i = 0; i < edgeArray.size(); i++) {
                    JSONObject source = edgeArray.getJSONObject(i);
                    addEdge(source.getString("fromNodeId"), source.getString("toNodeId"),
                            source.getString("routeType"), source.getIntValue("distance"));
                    edgeCount++;
                    if (source.getBooleanValue("bidirectional")) {
                        addEdge(source.getString("toNodeId"), source.getString("fromNodeId"),
                                source.getString("routeType"), source.getIntValue("distance"));
                    }
                }
            }
            JSONObject gameplay = gameplay(start);
            JSONArray processNodes = gameplay == null ? null : gameplay.getJSONArray("processNodes");
            if (processNodes != null) {
                for (int i = 0; i < processNodes.size(); i++) {
                    JSONObject source = processNodes.getJSONObject(i);
                    String nodeId = source.getString("nodeId");
                    Node node = nodes.computeIfAbsent(nodeId, ignored -> {
                        Node created = new Node();
                        created.nodeId = nodeId;
                        return created;
                    });
                    node.processType = source.getString("processType");
                    node.processRound = source.getIntValue("processRound");
                }
            }
        }

        private void addEdge(String from, String to, String routeType, int distance) {
            adjacency.computeIfAbsent(from, ignored -> new ArrayList<>()).add(new Edge(to, routeType, distance));
        }

        String nextStep(String from, String goal, RouteProfile profile) {
            PathResult result = shortestPath(from, goal, profile);
            return result.nextStep;
        }

        int pathCost(String from, String goal, RouteProfile profile) {
            return shortestPath(from, goal, profile).cost;
        }

        private PathResult shortestPath(String from, String goal, RouteProfile profile) {
            if (Objects.equals(from, goal)) {
                return new PathResult(goal, 0);
            }
            Map<String, Integer> dist = new HashMap<>();
            Map<String, String> prev = new HashMap<>();
            PriorityQueue<PathNode> queue = new PriorityQueue<>(Comparator.comparingInt(node -> node.cost));
            dist.put(from, 0);
            queue.add(new PathNode(from, 0));
            while (!queue.isEmpty()) {
                PathNode current = queue.poll();
                if (current.cost != dist.getOrDefault(current.nodeId, Integer.MAX_VALUE)) {
                    continue;
                }
                if (Objects.equals(current.nodeId, goal)) {
                    break;
                }
                for (Edge edge : adjacency.getOrDefault(current.nodeId, Collections.emptyList())) {
                    int nextCost = current.cost + edge.weight(profile);
                    if (nextCost < dist.getOrDefault(edge.to, Integer.MAX_VALUE)) {
                        dist.put(edge.to, nextCost);
                        prev.put(edge.to, current.nodeId);
                        queue.add(new PathNode(edge.to, nextCost));
                    }
                }
            }
            if (!dist.containsKey(goal)) {
                return new PathResult(null, Integer.MAX_VALUE);
            }
            String cursor = goal;
            while (prev.containsKey(cursor) && !Objects.equals(prev.get(cursor), from)) {
                cursor = prev.get(cursor);
            }
            return new PathResult(cursor, dist.get(goal));
        }
    }

    static final class Node {
        String nodeId;
        String type;
        String processType;
        int processRound;
        boolean terminal;
    }

    static final class Edge {
        final String to;
        final String routeType;
        final int distance;

        Edge(String to, String routeType, int distance) {
            this.to = to;
            this.routeType = routeType == null ? "ROAD" : routeType;
            this.distance = Math.max(1, distance);
        }

        int weight(RouteProfile profile) {
            int multiplier = 1350;
            if ("WATER".equals(routeType)) {
                multiplier = 1250;
            } else if ("MOUNTAIN".equals(routeType)) {
                multiplier = 1900;
            } else if ("BRANCH".equals(routeType)) {
                multiplier = 1600;
            }
            if (profile != null && profile.safe) {
                if ("WATER".equals(routeType)) {
                    multiplier = 1700;
                } else if ("MOUNTAIN".equals(routeType)) {
                    multiplier = 2300;
                } else if ("BRANCH".equals(routeType)) {
                    multiplier = 1800;
                }
            }
            if (profile != null && profile.fast && ("ROAD".equals(routeType) || "WATER".equals(routeType))) {
                multiplier -= 120;
            }
            if (profile != null && profile.avoidWater && "WATER".equals(routeType)) {
                multiplier += 900;
            }
            if (profile != null && profile.avoidMountain && "MOUNTAIN".equals(routeType)) {
                multiplier += 800;
            }
            if (profile != null && profile.preferShort) {
                multiplier += Math.max(0, distance - 40) * 12;
            }
            return distance * Math.max(900, multiplier);
        }
    }

    static final class PathNode {
        final String nodeId;
        final int cost;

        PathNode(String nodeId, int cost) {
            this.nodeId = nodeId;
            this.cost = cost;
        }
    }

    static final class PathResult {
        final String nextStep;
        final int cost;

        PathResult(String nextStep, int cost) {
            this.nextStep = nextStep;
            this.cost = cost;
        }
    }

    static final class Decision {
        final JSONObject action;
        final String reason;

        private Decision(JSONObject action, String reason) {
            this.action = action;
            this.reason = reason;
        }

        static Decision of(JSONObject action, String reason) {
            return new Decision(action, reason);
        }

        static Decision empty(String reason) {
            return new Decision(null, reason);
        }
    }

    static final class Config {
        final String host;
        final int port;
        final int playerId;
        final String playerName;
        final Path logPath;

        private Config(String host, int port, int playerId, String playerName, Path logPath) {
            this.host = host;
            this.port = port;
            this.playerId = playerId;
            this.playerName = playerName;
            this.logPath = logPath;
        }

        static Config parse(String[] args, int defaultPlayerId, String defaultName) {
            Map<String, String> values = new HashMap<>();
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                if (!arg.startsWith("--")) {
                    continue;
                }
                int equals = arg.indexOf('=');
                if (equals >= 0) {
                    values.put(arg.substring(2, equals), arg.substring(equals + 1));
                } else if (i + 1 < args.length) {
                    values.put(arg.substring(2), args[++i]);
                }
            }
            String host = values.getOrDefault("host", "127.0.0.1");
            int port = Integer.parseInt(values.getOrDefault("port", "30000"));
            int playerId = Integer.parseInt(values.getOrDefault("player-id", String.valueOf(defaultPlayerId)));
            String playerName = values.getOrDefault("name", defaultName);
            Path logPath = Paths.get(values.getOrDefault("log", "client-" + playerId + ".log"));
            return new Config(host, port, playerId, playerName, logPath);
        }
    }

    static final class Trace implements Closeable {
        private final PrintWriter writer;

        Trace(Path path) throws IOException {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            this.writer = new PrintWriter(new OutputStreamWriter(
                    Files.newOutputStream(path), StandardCharsets.UTF_8), true);
            line("trace started " + LocalDateTime.now());
        }

        void line(String message) {
            writer.println(LocalDateTime.now() + " " + message);
        }

        @Override
        public void close() {
            writer.close();
        }
    }

    static JSONObject envelope(String name, JSONObject data) {
        JSONObject root = new JSONObject(new LinkedHashMap<>());
        root.put("msg_name", name);
        root.put("msg_data", data);
        return root;
    }

    static JSONObject object(Object... pairs) {
        JSONObject object = new JSONObject(new LinkedHashMap<>());
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            object.put(String.valueOf(pairs[i]), pairs[i + 1]);
        }
        return object;
    }

    static JSONObject action(String name, Object... pairs) {
        JSONObject action = object("action", name);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            action.put(String.valueOf(pairs[i]), pairs[i + 1]);
        }
        return action;
    }

    static JSONObject findSelf(JSONArray players, int playerId) {
        if (players == null) {
            return null;
        }
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player.getIntValue("playerId") == playerId) {
                return player;
            }
        }
        return null;
    }

    static JSONObject firstContest(JSONArray contests, int playerId) {
        if (contests == null) {
            return null;
        }
        for (int i = 0; i < contests.size(); i++) {
            JSONObject contest = contests.getJSONObject(i);
            JSONArray participants = contest.getJSONArray("participants");
            if (participants == null) {
                continue;
            }
            for (int j = 0; j < participants.size(); j++) {
                if (participants.getJSONObject(j).getIntValue("playerId") == playerId) {
                    return contest;
                }
            }
        }
        return null;
    }

    static Map<String, JSONObject> byNode(JSONArray nodes) {
        Map<String, JSONObject> result = new HashMap<>();
        if (nodes != null) {
            for (int i = 0; i < nodes.size(); i++) {
                JSONObject node = nodes.getJSONObject(i);
                result.put(node.getString("nodeId"), node);
            }
        }
        return result;
    }

    static String str(JSONObject object, String field, String fallback) {
        if (object == null) {
            return fallback;
        }
        String value = object.getString(field);
        return value == null ? fallback : value;
    }

    static boolean bool(JSONObject object, String field) {
        return object != null && object.getBooleanValue(field);
    }

    static int intValue(JSONObject object, String field, int fallback) {
        if (object == null || !object.containsKey(field)) {
            return fallback;
        }
        Object value = object.get(field);
        if (value instanceof BigDecimal) {
            return ((BigDecimal) value).intValue();
        }
        return object.getIntValue(field);
    }

    static JSONObject gameplay(JSONObject root) {
        if (root == null) {
            return null;
        }
        JSONObject direct = root.getJSONObject("gameplay");
        if (direct != null) {
            return direct;
        }
        JSONObject map = root.getJSONObject("map");
        return map == null ? null : map.getJSONObject("gameplay");
    }

    static int stock(JSONObject node, String resourceType) {
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        return stock == null ? 0 : stock.getIntValue(resourceType);
    }

    static int resourceCount(JSONObject player, String resourceType) {
        JSONObject resources = player == null ? null : player.getJSONObject("resources");
        return resources == null ? 0 : resources.getIntValue(resourceType);
    }

    static boolean hasMoveBuff(JSONObject player) {
        JSONArray buffs = player == null ? null : player.getJSONArray("buffs");
        if (buffs == null) {
            buffs = player == null ? null : player.getJSONArray("objs");
        }
        for (int i = 0; buffs != null && i < buffs.size(); i++) {
            JSONObject buff = buffs.getJSONObject(i);
            String type = str(buff, "type", str(buff, "resourceType", ""));
            if ("FAST_HORSE".equals(type) || "SHORT_HORSE".equals(type) || "RUSH_SPEED".equals(type)) {
                return true;
            }
        }
        return false;
    }
}

