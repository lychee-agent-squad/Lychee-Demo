package com.huawei.game.demo.official.d25;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class D25RestingRecoverAgentTest {
    @Test
    void waitsWhileRestingAndDoesNotClaimTask() {
        D25RestingRecoverAgent agent = new D25RestingRecoverAgent(25);
        agent.onStart(start());

        JSONArray actions = actions(agent.onInquire(inquire(60, "RESTING", taskAtCurrent())));

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("WAIT");
        assertThat(firstAction(actions, "CLAIM_TASK")).isNull();
        assertThat(firstAction(actions, "WINDOW_CARD")).isNull();
        assertThat(firstAction(actions, "SQUAD_REINFORCE")).isNull();
    }

    @Test
    void advancesRouteAfterRestingWindowDrawRecovery() {
        D25RestingRecoverAgent agent = new D25RestingRecoverAgent(25);
        agent.onStart(start());
        agent.onInquire(inquire(60, "RESTING", taskAtCurrent()));

        JSONArray actions = actions(agent.onInquire(inquire(64, "IDLE", taskAtCurrent())));

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("MOVE");
        assertThat(actions.getJSONObject(0).getString("targetNodeId")).isEqualTo("S14");
        assertThat(firstAction(actions, "WINDOW_CARD")).isNull();
    }

    private JSONObject start() {
        JSONObject start = new JSONObject();
        start.put("edges", edges());
        return start;
    }

    private JSONObject inquire(int round, String state, JSONObject task) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "m-d25");
        inquire.put("round", round);
        inquire.put("phase", "NORMAL");
        inquire.put("players", players(state));
        inquire.put("nodes", nodes());
        inquire.put("edges", edges());
        inquire.put("events", new JSONArray());
        JSONArray tasks = new JSONArray();
        tasks.add(task);
        inquire.put("tasks", tasks);
        inquire.put("contests", contests(round));
        return inquire;
    }

    private JSONArray players(String state) {
        JSONObject player = new JSONObject();
        player.put("playerId", 25);
        player.put("teamId", "A");
        player.put("state", state);
        player.put("currentNodeId", "S09");
        player.put("nextNodeId", "");
        player.put("verified", false);
        player.put("delivered", false);
        player.put("freshness", 85.0D);
        player.put("goodFruit", 2);
        player.put("badFruit", 0);
        player.put("squadAvailable", 0);
        player.put("resources", new JSONObject());
        player.put("buffs", new JSONArray());
        JSONArray players = new JSONArray();
        players.add(player);
        return players;
    }

    private JSONObject taskAtCurrent() {
        JSONObject task = new JSONObject();
        task.put("taskId", "T_AFTER_REST");
        task.put("nodeId", "S09");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 40);
        task.put("processRound", 2);
        task.put("expireRound", 200);
        return task;
    }

    private JSONArray contests(int round) {
        JSONArray contests = new JSONArray();
        JSONObject contest = new JSONObject();
        contest.put("contestId", "C_REST");
        contest.put("objectKey", "task:T_AFTER_REST");
        contest.put("type", "TASK");
        contest.put("redPlayerId", 25);
        contest.put("bluePlayerId", 99);
        contest.put("resolved", false);
        contest.put("deadlineRound", round + 1);
        contests.add(contest);
        return contests;
    }

    private JSONArray nodes() {
        JSONArray nodes = new JSONArray();
        for (String nodeId : new String[]{"S09", "S14", "S15"}) {
            JSONObject node = new JSONObject();
            node.put("nodeId", nodeId);
            node.put("resourceStock", new JSONObject());
            nodes.add(node);
        }
        return nodes;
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
