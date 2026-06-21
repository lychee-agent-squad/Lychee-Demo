package com.huawei.game.demo.official.d24;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class D24BusyAvoiderAgentTest {
    @Test
    void switchesToOtherTaskAfterCurrentTaskIsBusy() {
        D24BusyAvoiderAgent agent = new D24BusyAvoiderAgent(24);
        agent.onStart(start());

        JSONArray events = new JSONArray();
        events.add(reject("CLAIM_TASK", null, "T_BUSY", "OBJECT_BUSY"));
        JSONArray actions = actions(agent.onInquire(inquire(50, "S09", events, tasks())));

        assertThat(firstAction(actions, "CLAIM_TASK")).isNull();
        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("MOVE");
        assertThat(actions.getJSONObject(0).getString("targetNodeId")).isEqualTo("S10");
    }

    @Test
    void waitsOneTickAfterGateBusyInsteadOfSpammingVerifyGate() {
        D24BusyAvoiderAgent agent = new D24BusyAvoiderAgent(24);
        agent.onStart(start());

        JSONArray events = new JSONArray();
        events.add(reject("VERIFY_GATE", "S14", null, "OBJECT_BUSY"));
        JSONArray actions = actions(agent.onInquire(inquire(51, "S14", events, new JSONArray())));

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("WAIT");
        assertThat(firstAction(actions, "VERIFY_GATE")).isNull();
    }

    private JSONObject start() {
        JSONObject start = new JSONObject();
        start.put("edges", edges());
        return start;
    }

    private JSONObject inquire(int round, String nodeId, JSONArray events, JSONArray tasks) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "m-d24");
        inquire.put("round", round);
        inquire.put("phase", "NORMAL");
        inquire.put("players", players(nodeId));
        inquire.put("nodes", nodes());
        inquire.put("edges", edges());
        inquire.put("events", events);
        inquire.put("tasks", tasks);
        inquire.put("contests", new JSONArray());
        return inquire;
    }

    private JSONArray players(String nodeId) {
        JSONObject player = new JSONObject();
        player.put("playerId", 24);
        player.put("teamId", "A");
        player.put("state", "IDLE");
        player.put("currentNodeId", nodeId);
        player.put("nextNodeId", "");
        player.put("verified", false);
        player.put("delivered", false);
        player.put("freshness", 90.0D);
        player.put("goodFruit", 2);
        player.put("badFruit", 0);
        player.put("squadAvailable", 0);
        player.put("resources", new JSONObject());
        player.put("buffs", new JSONArray());
        JSONArray players = new JSONArray();
        players.add(player);
        return players;
    }

    private JSONArray tasks() {
        JSONArray tasks = new JSONArray();
        tasks.add(task("T_BUSY", "S09"));
        tasks.add(task("T_OTHER", "S10"));
        return tasks;
    }

    private JSONObject task(String taskId, String nodeId) {
        JSONObject task = new JSONObject();
        task.put("taskId", taskId);
        task.put("nodeId", nodeId);
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 30);
        task.put("processRound", 1);
        task.put("expireRound", 200);
        return task;
    }

    private JSONArray nodes() {
        JSONArray nodes = new JSONArray();
        for (String nodeId : new String[]{"S09", "S10", "S14", "S15"}) {
            JSONObject node = new JSONObject();
            node.put("nodeId", nodeId);
            node.put("resourceStock", new JSONObject());
            nodes.add(node);
        }
        return nodes;
    }

    private JSONObject reject(String action, String targetNodeId, String taskId, String errorCode) {
        JSONObject event = new JSONObject();
        event.put("type", "ACTION_REJECTED");
        JSONObject payload = new JSONObject();
        payload.put("playerId", 24);
        payload.put("action", action);
        payload.put("targetNodeId", targetNodeId);
        payload.put("taskId", taskId);
        payload.put("errorCode", errorCode);
        event.put("payload", payload);
        return event;
    }

    private JSONArray edges() {
        JSONArray edges = new JSONArray();
        edges.add(edge("S09", "S10"));
        edges.add(edge("S10", "S14"));
        edges.add(edge("S14", "S15"));
        return edges;
    }

    private JSONObject edge(String from, String to) {
        JSONObject edge = new JSONObject();
        edge.put("fromNodeId", from);
        edge.put("toNodeId", to);
        edge.put("distance", 1);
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
