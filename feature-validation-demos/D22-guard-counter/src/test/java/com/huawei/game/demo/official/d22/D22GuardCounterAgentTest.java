package com.huawei.game.demo.official.d22;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class D22GuardCounterAgentTest {
    @Test
    void escalatesFromBreakGuardToForcedPassToAroundRoute() {
        D22GuardCounterAgent agent = new D22GuardCounterAgent(22);
        agent.onStart(start());

        JSONArray first = actions(agent.onInquire(inquire(30, new JSONArray())));
        assertThat(first.getJSONObject(0).getString("action")).isEqualTo("BREAK_GUARD");
        assertThat(first.getJSONObject(0).getString("targetNodeId")).isEqualTo("S10");

        JSONArray breakRejected = new JSONArray();
        breakRejected.add(reject("BREAK_GUARD", "S10", "GUARD_DEFENSE_NOT_ENOUGH"));
        JSONArray second = actions(agent.onInquire(inquire(31, breakRejected)));
        assertThat(second.getJSONObject(0).getString("action")).isEqualTo("FORCED_PASS");
        assertThat(second.getJSONObject(0).getString("targetNodeId")).isEqualTo("S10");

        JSONArray passRejected = new JSONArray();
        passRejected.add(reject("FORCED_PASS", "S10", "OBJECT_BUSY"));
        JSONArray third = actions(agent.onInquire(inquire(32, passRejected)));
        assertThat(third.getJSONObject(0).getString("action")).isEqualTo("MOVE");
        assertThat(third.getJSONObject(0).getString("targetNodeId")).isEqualTo("S08");
    }

    private JSONObject start() {
        JSONObject start = new JSONObject();
        start.put("edges", edges());
        return start;
    }

    private JSONObject inquire(int round, JSONArray events) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "m-d22");
        inquire.put("round", round);
        inquire.put("phase", "NORMAL");
        inquire.put("players", players());
        inquire.put("nodes", nodes());
        inquire.put("edges", edges());
        inquire.put("events", events);
        inquire.put("tasks", new JSONArray());
        inquire.put("contests", new JSONArray());
        return inquire;
    }

    private JSONArray players() {
        JSONObject player = new JSONObject();
        player.put("playerId", 22);
        player.put("teamId", "A");
        player.put("state", "IDLE");
        player.put("currentNodeId", "S09");
        player.put("nextNodeId", "");
        player.put("verified", false);
        player.put("delivered", false);
        player.put("freshness", 90.0D);
        player.put("goodFruit", 2);
        player.put("badFruit", 1);
        player.put("guardActionPoint", 0);
        player.put("squadAvailable", 0);
        player.put("resources", new JSONObject());
        player.put("buffs", new JSONArray());
        JSONArray players = new JSONArray();
        players.add(player);
        return players;
    }

    private JSONArray nodes() {
        JSONArray nodes = new JSONArray();
        nodes.add(node("S09", null));
        nodes.add(node("S08", null));
        nodes.add(node("S14", null));
        nodes.add(node("S15", null));
        JSONObject guard = new JSONObject();
        guard.put("ownerTeamId", "B");
        guard.put("defense", 4);
        guard.put("maxDefense", 6);
        nodes.add(node("S10", guard));
        return nodes;
    }

    private JSONObject node(String nodeId, JSONObject guard) {
        JSONObject node = new JSONObject();
        node.put("nodeId", nodeId);
        node.put("guard", guard);
        node.put("resourceStock", new JSONObject());
        return node;
    }

    private JSONObject reject(String action, String targetNodeId, String errorCode) {
        JSONObject event = new JSONObject();
        event.put("type", "ACTION_REJECTED");
        JSONObject payload = new JSONObject();
        payload.put("playerId", 22);
        payload.put("action", action);
        payload.put("targetNodeId", targetNodeId);
        payload.put("errorCode", errorCode);
        event.put("payload", payload);
        return event;
    }

    private JSONArray edges() {
        JSONArray edges = new JSONArray();
        edges.add(edge("S09", "S10", 1));
        edges.add(edge("S10", "S14", 1));
        edges.add(edge("S09", "S08", 2));
        edges.add(edge("S08", "S14", 2));
        edges.add(edge("S14", "S15", 1));
        return edges;
    }

    private JSONObject edge(String from, String to, int distance) {
        JSONObject edge = new JSONObject();
        edge.put("fromNodeId", from);
        edge.put("toNodeId", to);
        edge.put("distance", distance);
        edge.put("routeType", "ROAD");
        edge.put("bidirectional", true);
        return edge;
    }

    private JSONArray actions(String actionJson) {
        return JSON.parseObject(actionJson).getJSONObject("msg_data").getJSONArray("actions");
    }
}
