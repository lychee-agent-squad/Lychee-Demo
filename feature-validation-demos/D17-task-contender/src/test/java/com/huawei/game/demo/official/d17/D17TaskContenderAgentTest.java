package com.huawei.game.demo.official.d17;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class D17TaskContenderAgentTest {
    @Test
    void claimsCurrentActiveTaskBeforeResourceOrRouteChoices() {
        D17TaskContenderAgent agent = new D17TaskContenderAgent(17);
        agent.onStart(start());

        JSONObject first = actions(agent.onInquire(inquire())).getJSONObject(0);

        assertThat(first.getString("action")).isEqualTo("CLAIM_TASK");
        assertThat(first.getString("taskId")).isEqualTo("task-t06-s07");
    }

    @Test
    void claimsAdjacentClearObstacleTaskInsteadOfMovingIntoBlockedNode() {
        D17TaskContenderAgent agent = new D17TaskContenderAgent(17);
        agent.onStart(start());

        JSONObject first = actions(agent.onInquire(inquire(tasksAtBlockedNeighbor(), nodesWithBlockedNeighbor())))
                .getJSONObject(0);

        assertThat(first.getString("action")).isEqualTo("CLAIM_TASK");
        assertThat(first.getString("taskId")).isEqualTo("task-clear-s08");
    }

    @Test
    void skipsBlockedNonClearTaskTargetWhenChoosingDetour() {
        D17TaskContenderAgent agent = new D17TaskContenderAgent(17);
        agent.onStart(start());

        JSONObject first = actions(agent.onInquire(inquire(nonClearTaskAtBlockedNeighbor(), nodesWithBlockedNeighbor())))
                .getJSONObject(0);

        assertThat(first.getString("action")).isEqualTo("MOVE");
        assertThat(first.getString("targetNodeId")).isEqualTo("S14");
    }

    private JSONObject start() {
        JSONObject start = new JSONObject();
        start.put("edges", edges());
        return start;
    }

    private JSONObject inquire() {
        return inquire(tasks(), nodes());
    }

    private JSONObject inquire(JSONArray tasks, JSONArray nodes) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match-test");
        inquire.put("round", 9);
        inquire.put("players", players());
        inquire.put("nodes", nodes);
        inquire.put("edges", edges());
        inquire.put("tasks", tasks);
        inquire.put("events", new JSONArray());
        return inquire;
    }

    private JSONArray players() {
        JSONObject player = new JSONObject();
        player.put("playerId", 17);
        player.put("state", "IDLE");
        player.put("currentNodeId", "S07");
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

    private JSONArray tasks() {
        JSONObject task = new JSONObject();
        task.put("taskId", "task-t06-s07");
        task.put("taskType", "T06");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("processRound", 3);
        task.put("expireRound", 100);
        task.put("processType", "STATION_PROCESS");
        task.put("score", 20);
        JSONArray tasks = new JSONArray();
        tasks.add(task);
        return tasks;
    }

    private JSONArray tasksAtBlockedNeighbor() {
        JSONObject task = new JSONObject();
        task.put("taskId", "task-clear-s08");
        task.put("taskType", "T04");
        task.put("nodeId", "S08");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("processRound", 3);
        task.put("expireRound", 100);
        task.put("processType", "CLEAR_OBSTACLE");
        task.put("score", 22);
        JSONArray tasks = new JSONArray();
        tasks.add(task);
        return tasks;
    }

    private JSONArray nonClearTaskAtBlockedNeighbor() {
        JSONObject task = new JSONObject();
        task.put("taskId", "task-t02-s08");
        task.put("taskType", "T02");
        task.put("nodeId", "S08");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("processRound", 3);
        task.put("expireRound", 100);
        task.put("processType", "STATION_PROCESS");
        task.put("score", 20);
        JSONArray tasks = new JSONArray();
        tasks.add(task);
        return tasks;
    }

    private JSONArray nodes() {
        JSONArray nodes = new JSONArray();
        for (String nodeId : new String[]{"S07", "S14", "S15"}) {
            JSONObject node = new JSONObject();
            node.put("nodeId", nodeId);
            nodes.add(node);
        }
        return nodes;
    }

    private JSONArray nodesWithBlockedNeighbor() {
        JSONArray nodes = nodes();
        JSONObject blocked = new JSONObject();
        blocked.put("nodeId", "S08");
        blocked.put("hasObstacle", true);
        nodes.add(blocked);
        return nodes;
    }

    private JSONArray edges() {
        JSONArray edges = new JSONArray();
        edges.add(edge("S07", "S08"));
        edges.add(edge("S07", "S14"));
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
