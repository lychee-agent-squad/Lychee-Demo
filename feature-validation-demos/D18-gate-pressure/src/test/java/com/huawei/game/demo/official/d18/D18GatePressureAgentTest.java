package com.huawei.game.demo.official.d18;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class D18GatePressureAgentTest {
    @Test
    void waitsAtGateBeforeRushOpens() {
        D18GatePressureAgent agent = new D18GatePressureAgent(18);
        agent.onStart(start());

        JSONObject first = actions(agent.onInquire(inquire("NORMAL"))).getJSONObject(0);

        assertThat(first.getString("action")).isEqualTo("WAIT");
    }

    @Test
    void verifiesGateWithBreakOrderWhenRushIsOpenAndCostIsAvailable() {
        D18GatePressureAgent agent = new D18GatePressureAgent(18);
        agent.onStart(start());

        JSONObject first = actions(agent.onInquire(inquire("RUSH", 5, 3))).getJSONObject(0);

        assertThat(first.getString("action")).isEqualTo("VERIFY_GATE");
        assertThat(first.getString("targetNodeId")).isEqualTo("S14");
        assertThat(first.getString("rushTactic")).isEqualTo("BREAK_ORDER");
    }

    @Test
    void verifiesGateWithBreakOrderWhenOnlyGoodFruitCostIsAvailable() {
        D18GatePressureAgent agent = new D18GatePressureAgent(18);
        agent.onStart(start());

        JSONObject first = actions(agent.onInquire(inquire("RUSH", 5, 0))).getJSONObject(0);

        assertThat(first.getString("action")).isEqualTo("VERIFY_GATE");
        assertThat(first.getString("targetNodeId")).isEqualTo("S14");
        assertThat(first.getString("rushTactic")).isEqualTo("BREAK_ORDER");
    }

    private JSONObject start() {
        JSONObject start = new JSONObject();
        start.put("edges", edges());
        return start;
    }

    private JSONObject inquire(String phase) {
        return inquire(phase, 5, 3);
    }

    private JSONObject inquire(String phase, int goodFruit, int badFruit) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match-test");
        inquire.put("round", 120);
        inquire.put("phase", phase);
        inquire.put("players", players(goodFruit, badFruit));
        inquire.put("nodes", nodes());
        inquire.put("edges", edges());
        inquire.put("events", new JSONArray());
        return inquire;
    }

    private JSONArray players(int goodFruit, int badFruit) {
        JSONObject player = new JSONObject();
        player.put("playerId", 18);
        player.put("state", "IDLE");
        player.put("currentNodeId", "S14");
        player.put("nextNodeId", "");
        player.put("verified", false);
        player.put("delivered", false);
        player.put("freshness", 88.0D);
        player.put("goodFruit", goodFruit);
        player.put("badFruit", badFruit);
        player.put("guardActionPoint", 1);
        player.put("rushTacticUsedCount", 0);
        player.put("resources", new JSONObject());
        player.put("buffs", new JSONArray());
        player.put("squadAvailable", 0);
        JSONArray players = new JSONArray();
        players.add(player);
        return players;
    }

    private JSONArray nodes() {
        JSONArray nodes = new JSONArray();
        for (String nodeId : new String[]{"S14", "S15"}) {
            JSONObject node = new JSONObject();
            node.put("nodeId", nodeId);
            nodes.add(node);
        }
        return nodes;
    }

    private JSONArray edges() {
        JSONArray edges = new JSONArray();
        edges.add(edge("S14", "S15"));
        return edges;
    }

    private JSONObject edge(String from, String to) {
        JSONObject edge = new JSONObject();
        edge.put("fromNodeId", from);
        edge.put("toNodeId", to);
        edge.put("distance", 1);
        edge.put("bidirectional", true);
        return edge;
    }

    private JSONArray actions(String actionJson) {
        return JSON.parseObject(actionJson).getJSONObject("msg_data").getJSONArray("actions");
    }
}
