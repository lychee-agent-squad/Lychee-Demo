package com.huawei.game.demo.official.d19;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class D19RushFinisherAgentTest {
    @Test
    void appendsRushSpeedDuringRushWhenNoMoveBuffExists() {
        D19RushFinisherAgent agent = new D19RushFinisherAgent(19);
        agent.onStart(start());

        JSONArray actions = actions(agent.onInquire(inquire(processCompleteEvents(), 0)));

        assertThat(firstAction(actions, "RUSH_SPEED")).isNotNull();
    }

    @Test
    void doesNotAppendRushSpeedWhileStartingRequiredProcess() {
        D19RushFinisherAgent agent = new D19RushFinisherAgent(19);
        agent.onStart(start());

        JSONArray actions = actions(agent.onInquire(inquire(new JSONArray(), 1)));

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("PROCESS");
        assertThat(firstAction(actions, "RUSH_SPEED")).isNull();
    }

    private JSONObject start() {
        JSONObject start = new JSONObject();
        start.put("edges", edges());
        return start;
    }

    private JSONObject inquire(JSONArray events, int guardActionPoint) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match-test");
        inquire.put("round", 130);
        inquire.put("phase", "RUSH");
        inquire.put("players", players(guardActionPoint));
        inquire.put("nodes", nodes());
        inquire.put("edges", edges());
        inquire.put("events", events);
        return inquire;
    }

    private JSONArray processCompleteEvents() {
        JSONArray events = new JSONArray();
        JSONObject event = new JSONObject();
        event.put("type", "PROCESS_COMPLETE");
        JSONObject payload = new JSONObject();
        payload.put("playerId", 19);
        payload.put("targetNodeId", "S13");
        event.put("payload", payload);
        events.add(event);
        return events;
    }

    private JSONArray players(int guardActionPoint) {
        JSONObject player = new JSONObject();
        player.put("playerId", 19);
        player.put("state", "IDLE");
        player.put("currentNodeId", "S13");
        player.put("nextNodeId", "");
        player.put("verified", false);
        player.put("delivered", false);
        player.put("freshness", 88.0D);
        player.put("goodFruit", 5);
        player.put("badFruit", 1);
        player.put("guardActionPoint", guardActionPoint);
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
