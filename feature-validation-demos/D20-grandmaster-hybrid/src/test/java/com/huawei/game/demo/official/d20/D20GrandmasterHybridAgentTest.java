package com.huawei.game.demo.official.d20;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class D20GrandmasterHybridAgentTest {
    @Test
    void appendsRushProtectWhenRushStartsWithLowFreshness() {
        D20GrandmasterHybridAgent agent = new D20GrandmasterHybridAgent(20);
        agent.onStart(start());

        JSONArray actions = actions(agent.onInquire(inquire()));

        assertThat(firstAction(actions, "RUSH_PROTECT")).isNotNull();
    }

    @Test
    void acceptsScoreDetailOnOverForGrandmasterReview() {
        D20GrandmasterHybridAgent agent = new D20GrandmasterHybridAgent(20);
        JSONObject over = new JSONObject();
        JSONObject scoreDetail = new JSONObject();
        scoreDetail.put("SCORE_DETAIL", "synthetic-review-marker");
        over.put("scoreDetail", scoreDetail);

        agent.onOver(over);

        assertThat(over.getJSONObject("scoreDetail")).containsKey("SCORE_DETAIL");
    }

    private JSONObject start() {
        JSONObject start = new JSONObject();
        start.put("edges", edges());
        return start;
    }

    private JSONObject inquire() {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match-test");
        inquire.put("round", 130);
        inquire.put("phase", "RUSH");
        inquire.put("players", players());
        inquire.put("nodes", nodes());
        inquire.put("edges", edges());
        inquire.put("tasks", new JSONArray());
        inquire.put("events", new JSONArray());
        return inquire;
    }

    private JSONArray players() {
        JSONObject player = new JSONObject();
        player.put("playerId", 20);
        player.put("state", "IDLE");
        player.put("currentNodeId", "S13");
        player.put("nextNodeId", "");
        player.put("verified", false);
        player.put("delivered", false);
        player.put("freshness", 70.0D);
        player.put("goodFruit", 3);
        player.put("badFruit", 1);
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
        for (String nodeId : new String[]{"S13", "S14", "S15"}) {
            JSONObject node = new JSONObject();
            node.put("nodeId", nodeId);
            nodes.add(node);
        }
        return nodes;
    }

    private JSONArray edges() {
        JSONArray edges = new JSONArray();
        edges.add(edge("S13", "S14"));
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

    private JSONObject firstAction(JSONArray actions, String actionType) {
        for (int i = 0; i < actions.size(); i++) {
            JSONObject action = actions.getJSONObject(i);
            if (actionType.equals(action.getString("action"))) {
                return action;
            }
        }
        return null;
    }
}
