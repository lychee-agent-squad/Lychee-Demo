package com.huawei.game.client.l4.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l4.config.L4StrategyConfig;
import com.huawei.game.client.l4.model.GameSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class DynamicMapAdapter {
    private static final int MAX_STRATEGIC_TARGETS = 6;
    private static final int MAX_SCOUT_TARGETS = 8;

    private DynamicMapAdapter() {
    }

    static void apply(GameSnapshot snapshot, L4StrategyConfig config) {
        if (snapshot == null || config == null || snapshot.getNodes().isEmpty()) {
            return;
        }
        String gateNodeId = findGateNode(snapshot);
        if (hasText(gateNodeId)) {
            config.gateNodeId = gateNodeId;
        }
        String terminalNodeId = findTerminalNode(snapshot);
        if (hasText(terminalNodeId)) {
            config.terminalNodeId = terminalNodeId;
        }
        config.strategicGuardNodes = strategicGuardNodes(snapshot, config.gateNodeId, config.terminalNodeId);
        config.squadClearTargets = squadClearTargets(snapshot);
        config.squadScoutTargets = squadScoutTargets(snapshot, config.gateNodeId, config.terminalNodeId);
        config.preferredDeliveryRoute = preferredDeliveryRoute(snapshot, config.gateNodeId, config.terminalNodeId);
    }

    private static String findGateNode(GameSnapshot snapshot) {
        String byProcess = firstNode(snapshot, "processType", "VERIFY");
        if (hasText(byProcess)) {
            return byProcess;
        }
        return firstNode(snapshot, "nodeType", "GATE");
    }

    private static String findTerminalNode(GameSnapshot snapshot) {
        for (Map.Entry<String, JSONObject> entry : snapshot.getNodes().entrySet()) {
            JSONObject node = entry.getValue();
            if (node != null && node.getBooleanValue("terminal")) {
                return entry.getKey();
            }
        }
        return firstNode(snapshot, "nodeType", "FINISH");
    }

    private static String firstNode(GameSnapshot snapshot, String key, String expected) {
        for (Map.Entry<String, JSONObject> entry : snapshot.getNodes().entrySet()) {
            JSONObject node = entry.getValue();
            if (node != null && expected.equalsIgnoreCase(node.getString(key))) {
                return entry.getKey();
            }
        }
        return "";
    }

    private static List<String> preferredDeliveryRoute(GameSnapshot snapshot, String gateNodeId, String terminalNodeId) {
        if (snapshot.getSelf() == null || !hasText(gateNodeId) || !hasText(terminalNodeId)) {
            return new ArrayList<>();
        }
        String target = snapshot.getSelf().isVerified() ? terminalNodeId : gateNodeId;
        List<String> path = snapshot.path(snapshot.getSelf().getCurrentNodeId(), target, false, false);
        return path.isEmpty() ? new ArrayList<>() : new ArrayList<>(path);
    }

    private static List<String> strategicGuardNodes(GameSnapshot snapshot, String gateNodeId, String terminalNodeId) {
        List<String> candidates = sortedByGateDistance(snapshot, gateNodeId);
        Set<String> result = new LinkedHashSet<>();
        addIfNode(snapshot, result, gateNodeId);
        for (String nodeId : candidates) {
            if (result.size() >= MAX_STRATEGIC_TARGETS || nodeId.equals(terminalNodeId)) {
                continue;
            }
            JSONObject node = snapshot.node(nodeId);
            String type = value(node, "nodeType");
            String process = value(node, "processType");
            if (containsAny(type, "GATE", "PASS", "STATION", "JUNCTION")
                    || containsAny(process, "VERIFY", "PASS", "PALACE")) {
                result.add(nodeId);
            }
        }
        return new ArrayList<>(result);
    }

    private static List<String> squadClearTargets(GameSnapshot snapshot) {
        Set<String> result = new LinkedHashSet<>();
        for (JSONObject task : snapshot.getTasks()) {
            if (task != null && "CLEAR_OBSTACLE".equalsIgnoreCase(task.getString("processType"))
                    && !task.getBooleanValue("completed") && !task.getBooleanValue("failed")) {
                addIfNode(snapshot, result, task.getString("nodeId"));
            }
        }
        for (String nodeId : snapshot.getNodes().keySet()) {
            if (snapshot.isObstacle(nodeId)) {
                result.add(nodeId);
            }
        }
        return new ArrayList<>(result);
    }

    private static List<String> squadScoutTargets(GameSnapshot snapshot, String gateNodeId, String terminalNodeId) {
        Set<String> result = new LinkedHashSet<>();
        for (JSONObject task : snapshot.getTasks()) {
            if (task != null && task.getBooleanValue("active")
                    && !task.getBooleanValue("completed") && !task.getBooleanValue("failed")) {
                addIfNotTerminal(snapshot, result, task.getString("nodeId"), terminalNodeId);
            }
        }
        for (String nodeId : sortedByGateDistance(snapshot, gateNodeId)) {
            JSONObject node = snapshot.node(nodeId);
            JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
            if (stock != null && !stock.isEmpty()) {
                addIfNotTerminal(snapshot, result, nodeId, terminalNodeId);
            }
            if (result.size() >= MAX_SCOUT_TARGETS) {
                break;
            }
        }
        for (String nodeId : strategicGuardNodes(snapshot, gateNodeId, terminalNodeId)) {
            addIfNotTerminal(snapshot, result, nodeId, terminalNodeId);
            if (result.size() >= MAX_SCOUT_TARGETS) {
                break;
            }
        }
        return new ArrayList<>(result);
    }

    private static List<String> sortedByGateDistance(final GameSnapshot snapshot, final String gateNodeId) {
        List<String> nodes = new ArrayList<>(snapshot.getNodes().keySet());
        if (!hasText(gateNodeId)) {
            return nodes;
        }
        Collections.sort(nodes, Comparator.comparingInt(nodeId -> snapshot.hopDistance(nodeId, gateNodeId)));
        return nodes;
    }

    private static void addIfNode(GameSnapshot snapshot, Set<String> result, String nodeId) {
        if (hasText(nodeId) && snapshot.isNode(nodeId)) {
            result.add(nodeId);
        }
    }

    private static void addIfNotTerminal(GameSnapshot snapshot, Set<String> result, String nodeId, String terminalNodeId) {
        if (hasText(nodeId) && !nodeId.equals(terminalNodeId) && snapshot.isNode(nodeId)) {
            result.add(nodeId);
        }
    }

    private static boolean containsAny(String value, String... needles) {
        if (!hasText(value)) {
            return false;
        }
        String upper = value.toUpperCase();
        for (String needle : needles) {
            if (upper.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static String value(JSONObject node, String key) {
        return node == null ? "" : node.getString(key);
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
