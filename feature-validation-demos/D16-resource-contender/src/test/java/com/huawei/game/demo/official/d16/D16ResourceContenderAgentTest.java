package com.huawei.game.demo.official.d16;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class D16ResourceContenderAgentTest {
    @Test
    void claimsCurrentResourceBeforeOtherMainActions() {
        D16ResourceContenderAgent agent = new D16ResourceContenderAgent(16);
        agent.onStart(start());

        JSONObject first = actions(agent.onInquire(inquire())).getJSONObject(0);

        assertThat(first.getString("action")).isEqualTo("CLAIM_RESOURCE");
        assertThat(first.getString("targetNodeId")).isEqualTo("S03");
        assertThat(first.getString("resourceType")).isEqualTo("ICE_BOX");
    }

    private JSONObject start() {
        JSONObject start = new JSONObject();
        start.put("edges", edges());
        return start;
    }

    private JSONObject inquire() {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match-test");
        inquire.put("round", 7);
        inquire.put("players", players());
        inquire.put("nodes", nodes());
        inquire.put("edges", edges());
        inquire.put("events", new JSONArray());
        return inquire;
    }

    private JSONArray players() {
        JSONObject player = new JSONObject();
        player.put("playerId", 16);
        player.put("state", "IDLE");
        player.put("currentNodeId", "S03");
        player.put("nextNodeId", "");
        player.put("verified", false);
        player.put("delivered", false);
        player.put("freshness", 90.0D);
        player.put("goodFruit", 5);
        player.put("badFruit", 1);
        player.put("guardActionPoint", 1);
        player.put("resources", new JSONObject());
        player.put("buffs", new JSONArray());
        player.put("squadAvailable", 0);
        JSONArray players = new JSONArray();
        players.add(player);
        return players;
    }

    private JSONArray nodes() {
        JSONArray nodes = new JSONArray();
        JSONObject resourceNode = node("S03");
        JSONObject stock = new JSONObject();
        stock.put("ICE_BOX", 1);
        resourceNode.put("resourceStock", stock);
        nodes.add(resourceNode);
        nodes.add(node("S14"));
        nodes.add(node("S15"));
        return nodes;
    }

    private JSONObject node(String nodeId) {
        JSONObject node = new JSONObject();
        node.put("nodeId", nodeId);
        return node;
    }

    private JSONArray edges() {
        JSONArray edges = new JSONArray();
        edges.add(edge("S03", "S14"));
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
