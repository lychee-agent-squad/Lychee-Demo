package com.huawei.game.demo.official.d23;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class D23ObstacleCounterAgentTest {
    @Test
    void clearsObstacleFirstThenSendsSquadAfterClearReject() {
        D23ObstacleCounterAgent agent = new D23ObstacleCounterAgent(23);
        agent.onStart(start());

        JSONArray first = actions(agent.onInquire(inquire(40, new JSONArray(), 1)));
        assertThat(first.getJSONObject(0).getString("action")).isEqualTo("CLEAR");
        assertThat(first.getJSONObject(0).getString("targetNodeId")).isEqualTo("S02");

        JSONArray events = new JSONArray();
        events.add(reject("CLEAR", "S02", "OBJECT_BUSY"));
        JSONArray second = actions(agent.onInquire(inquire(41, events, 1)));
        assertThat(firstAction(second, "SQUAD_CLEAR").getString("targetNodeId")).isEqualTo("S02");
        assertThat(firstAction(second, "CLEAR")).isNull();
    }

    @Test
    void movesToResourceWhenObstacleClearNeedsResources() {
        D23ObstacleCounterAgent agent = new D23ObstacleCounterAgent(23);
        agent.onStart(start());

        JSONArray events = new JSONArray();
        events.add(reject("CLEAR", "S02", "RESOURCE_NOT_ENOUGH"));
        JSONArray actions = actions(agent.onInquire(inquire(42, events, 0)));

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("MOVE");
        assertThat(actions.getJSONObject(0).getString("targetNodeId")).isEqualTo("S03");
    }

    private JSONObject start() {
        JSONObject start = new JSONObject();
        start.put("edges", edges());
        return start;
    }

    private JSONObject inquire(int round, JSONArray events, int squadAvailable) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "m-d23");
        inquire.put("round", round);
        inquire.put("phase", "NORMAL");
        inquire.put("players", players(squadAvailable));
        inquire.put("nodes", nodes());
        inquire.put("edges", edges());
        inquire.put("events", events);
        inquire.put("tasks", new JSONArray());
        inquire.put("contests", new JSONArray());
        return inquire;
    }

    private JSONArray players(int squadAvailable) {
        JSONObject player = new JSONObject();
        player.put("playerId", 23);
        player.put("teamId", "A");
        player.put("state", "IDLE");
        player.put("currentNodeId", "S01");
        player.put("nextNodeId", "");
        player.put("verified", false);
        player.put("delivered", false);
        player.put("freshness", 92.0D);
        player.put("goodFruit", 1);
        player.put("badFruit", 0);
        player.put("squadAvailable", squadAvailable);
        player.put("resources", new JSONObject());
        player.put("buffs", new JSONArray());
        JSONArray players = new JSONArray();
        players.add(player);
        return players;
    }

    private JSONArray nodes() {
        JSONArray nodes = new JSONArray();
        nodes.add(node("S01", false, null));
        nodes.add(node("S02", true, null));
        nodes.add(node("S03", false, "FAST_HORSE"));
        nodes.add(node("S14", false, null));
        nodes.add(node("S15", false, null));
        return nodes;
    }

    private JSONObject node(String nodeId, boolean obstacle, String resourceType) {
        JSONObject node = new JSONObject();
        node.put("nodeId", nodeId);
        node.put("hasObstacle", obstacle);
        JSONObject stock = new JSONObject();
        if (resourceType != null) {
            stock.put(resourceType, 1);
        }
        node.put("resourceStock", stock);
        return node;
    }

    private JSONObject reject(String action, String targetNodeId, String errorCode) {
        JSONObject event = new JSONObject();
        event.put("type", "ACTION_REJECTED");
        JSONObject payload = new JSONObject();
        payload.put("playerId", 23);
        payload.put("action", action);
        payload.put("targetNodeId", targetNodeId);
        payload.put("errorCode", errorCode);
        event.put("payload", payload);
        return event;
    }

    private JSONArray edges() {
        JSONArray edges = new JSONArray();
        edges.add(edge("S01", "S02", 1));
        edges.add(edge("S02", "S14", 1));
        edges.add(edge("S01", "S03", 1));
        edges.add(edge("S03", "S14", 3));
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
