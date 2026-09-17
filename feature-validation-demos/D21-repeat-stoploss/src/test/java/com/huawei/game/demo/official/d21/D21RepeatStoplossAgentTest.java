package com.huawei.game.demo.official.d21;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class D21RepeatStoplossAgentTest {
    @Test
    void abandonsRejectedTaskAndMovesTowardGate() {
        D21RepeatStoplossAgent agent = new D21RepeatStoplossAgent(21);
        agent.onStart(start());

        JSONArray actions = actions(agent.onInquire(inquire(20, event("ACTION_REJECTED", "CLAIM_TASK",
                "OBJECT_BUSY", "T_BLOCKED", null), taskAt("T_BLOCKED", "S09"), null)));

        assertThat(first(actions).getString("action")).isEqualTo("MOVE");
        assertThat(first(actions).getString("targetNodeId")).isEqualTo("S14");
        assertThat(firstAction(actions, "CLAIM_TASK")).isNull();
    }

    @Test
    void suppressesWindowCardAfterRepeatDrawSuppressed() {
        D21RepeatStoplossAgent agent = new D21RepeatStoplossAgent(21);
        agent.onStart(start());

        JSONArray actions = actions(agent.onInquire(inquire(22, event("WINDOW_CONTEST_REPEAT_SUPPRESSED",
                "WINDOW_CARD", "REPEAT_DRAW_SUPPRESSED", null, "C_BUSY"), null, contest())));

        assertThat(firstAction(actions, "WINDOW_CARD")).isNull();
        assertThat(first(actions).getString("action")).isEqualTo("MOVE");
    }

    private JSONObject start() {
        JSONObject start = new JSONObject();
        start.put("edges", edges());
        return start;
    }

    private JSONObject inquire(int round, JSONObject event, JSONObject task, JSONObject contest) {
        JSONObject inquire = base(round, "S09", "IDLE");
        JSONArray events = new JSONArray();
        if (event != null) {
            events.add(event);
        }
        inquire.put("events", events);
        JSONArray tasks = new JSONArray();
        if (task != null) {
            tasks.add(task);
        }
        inquire.put("tasks", tasks);
        JSONArray contests = new JSONArray();
        if (contest != null) {
            contests.add(contest);
        }
        inquire.put("contests", contests);
        return inquire;
    }

    private JSONObject base(int round, String nodeId, String state) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "m-d21");
        inquire.put("round", round);
        inquire.put("phase", "NORMAL");
        inquire.put("players", players(nodeId, state));
        inquire.put("nodes", nodes(nodeId));
        inquire.put("edges", edges());
        return inquire;
    }

    private JSONArray players(String nodeId, String state) {
        JSONObject player = new JSONObject();
        player.put("playerId", 21);
        player.put("teamId", "A");
        player.put("state", state);
        player.put("currentNodeId", nodeId);
        player.put("nextNodeId", "");
        player.put("verified", false);
        player.put("delivered", false);
        player.put("freshness", 90.0D);
        player.put("goodFruit", 2);
        player.put("badFruit", 0);
        player.put("guardActionPoint", 0);
        player.put("squadAvailable", 0);
        player.put("totalScore", 0);
        player.put("resources", new JSONObject());
        player.put("buffs", new JSONArray());
        JSONArray players = new JSONArray();
        players.add(player);
        return players;
    }

    private JSONArray nodes(String nodeId) {
        JSONArray nodes = new JSONArray();
        nodes.add(node(nodeId));
        nodes.add(node("S14"));
        nodes.add(node("S15"));
        return nodes;
    }

    private JSONObject node(String nodeId) {
        JSONObject node = new JSONObject();
        node.put("nodeId", nodeId);
        node.put("resourceStock", new JSONObject());
        return node;
    }

    private JSONObject taskAt(String taskId, String nodeId) {
        JSONObject task = new JSONObject();
        task.put("taskId", taskId);
        task.put("nodeId", nodeId);
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 40);
        task.put("processRound", 1);
        task.put("expireRound", 200);
        return task;
    }

    private JSONObject contest() {
        JSONObject contest = new JSONObject();
        contest.put("contestId", "C_BUSY");
        contest.put("redPlayerId", 21);
        contest.put("bluePlayerId", 99);
        contest.put("deadlineRound", 40);
        contest.put("resolved", false);
        return contest;
    }

    private JSONObject event(String type, String action, String errorCode, String taskId, String contestId) {
        JSONObject event = new JSONObject();
        event.put("type", type);
        JSONObject payload = new JSONObject();
        payload.put("playerId", 21);
        payload.put("action", action);
        payload.put("errorCode", errorCode);
        payload.put("taskId", taskId);
        payload.put("contestId", contestId);
        event.put("payload", payload);
        return event;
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

    private JSONObject first(JSONArray actions) {
        return actions.getJSONObject(0);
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
