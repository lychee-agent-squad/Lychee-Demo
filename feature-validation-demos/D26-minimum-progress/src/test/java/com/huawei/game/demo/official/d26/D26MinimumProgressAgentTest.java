package com.huawei.game.demo.official.d26;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class D26MinimumProgressAgentTest {
    @Test
    void forcesDeliveryRouteAfterConsecutiveNoProgressTicks() {
        D26MinimumProgressAgent agent = new D26MinimumProgressAgent(26);
        agent.onStart(start());

        agent.onInquire(inquire(70));
        agent.onInquire(inquire(71));
        agent.onInquire(inquire(72));
        JSONArray actions = actions(agent.onInquire(inquire(73)));

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("MOVE");
        assertThat(actions.getJSONObject(0).getString("targetNodeId")).isEqualTo("S14");
        assertThat(firstAction(actions, "CLAIM_RESOURCE")).isNull();
        assertThat(firstAction(actions, "CLAIM_TASK")).isNull();
        assertThat(firstAction(actions, "WINDOW_CARD")).isNull();
        assertThat(firstAction(actions, "SET_GUARD")).isNull();
    }

    @Test
    void movingEdgeProgressDoesNotCountAsStalled() {
        D26MinimumProgressAgent agent = new D26MinimumProgressAgent(26);
        agent.onStart(start());

        agent.onInquire(movingInquire(70, 1000));
        agent.onInquire(movingInquire(71, 2000));
        agent.onInquire(movingInquire(72, 3000));
        JSONArray actions = actions(agent.onInquire(inquire(73)));

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("CLAIM_RESOURCE");
        assertThat(actions.getJSONObject(0).getString("targetNodeId")).isEqualTo("S09");
        assertThat(actions.getJSONObject(0).getString("resourceType")).isEqualTo("FAST_HORSE");
    }

    private JSONObject start() {
        JSONObject start = new JSONObject();
        start.put("edges", edges());
        return start;
    }

    private JSONObject inquire(int round) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "m-d26");
        inquire.put("round", round);
        inquire.put("phase", "NORMAL");
        inquire.put("players", players());
        inquire.put("nodes", nodes());
        inquire.put("edges", edges());
        inquire.put("events", new JSONArray());
        inquire.put("tasks", tasks());
        inquire.put("contests", contests(round));
        return inquire;
    }

    private JSONObject movingInquire(int round, int edgeProgressMs) {
        JSONObject inquire = inquire(round);
        JSONObject player = inquire.getJSONArray("players").getJSONObject(0);
        player.put("state", "MOVING");
        player.put("nextNodeId", "S14");
        player.put("edgeProgressMs", edgeProgressMs);
        player.put("edgeProgressPermille", edgeProgressMs);
        return inquire;
    }

    private JSONArray players() {
        JSONObject player = new JSONObject();
        player.put("playerId", 26);
        player.put("teamId", "A");
        player.put("state", "IDLE");
        player.put("currentNodeId", "S09");
        player.put("nextNodeId", "");
        player.put("verified", false);
        player.put("delivered", false);
        player.put("freshness", 90.0D);
        player.put("goodFruit", 2);
        player.put("badFruit", 0);
        player.put("squadAvailable", 0);
        player.put("totalScore", 0);
        player.put("taskScore", 0);
        player.put("resources", new JSONObject());
        player.put("buffs", new JSONArray());
        JSONArray players = new JSONArray();
        players.add(player);
        return players;
    }

    private JSONArray nodes() {
        JSONArray nodes = new JSONArray();
        JSONObject current = new JSONObject();
        current.put("nodeId", "S09");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        current.put("resourceStock", stock);
        nodes.add(current);
        for (String nodeId : new String[]{"S14", "S15"}) {
            JSONObject node = new JSONObject();
            node.put("nodeId", nodeId);
            node.put("resourceStock", new JSONObject());
            nodes.add(node);
        }
        return nodes;
    }

    private JSONArray tasks() {
        JSONArray tasks = new JSONArray();
        JSONObject task = new JSONObject();
        task.put("taskId", "T_STALL");
        task.put("nodeId", "S09");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 60);
        task.put("processRound", 1);
        task.put("expireRound", 200);
        tasks.add(task);
        return tasks;
    }

    private JSONArray contests(int round) {
        JSONArray contests = new JSONArray();
        JSONObject contest = new JSONObject();
        contest.put("contestId", "C_STALL");
        contest.put("objectKey", "task:T_STALL");
        contest.put("type", "TASK");
        contest.put("redPlayerId", 26);
        contest.put("bluePlayerId", 99);
        contest.put("resolved", false);
        contest.put("deadlineRound", round + 1);
        contests.add(contest);
        return contests;
    }

    private JSONArray edges() {
        JSONArray edges = new JSONArray();
        edges.add(edge("S09", "S14"));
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
