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

        JSONArray actions = actions(agent.onInquire(inquire(processCompleteEvents(), new JSONArray(), nodes(), 0)));

        assertThat(firstAction(actions, "RUSH_PROTECT")).isNotNull();
    }

    @Test
    void doesNotAppendRushProtectWhileStartingRequiredProcess() {
        D20GrandmasterHybridAgent agent = new D20GrandmasterHybridAgent(20);
        agent.onStart(start());

        JSONArray actions = actions(agent.onInquire(inquire(new JSONArray(), new JSONArray(), nodes(), 1)));

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("PROCESS");
        assertThat(firstAction(actions, "RUSH_PROTECT")).isNull();
    }

    @Test
    void prioritizesCurrentTaskOverResourceInTaskScoreMode() {
        D20GrandmasterHybridAgent agent = new D20GrandmasterHybridAgent(20);
        agent.onStart(start());

        JSONObject first = actions(agent.onInquire(inquireAtS07(taskAtCurrentNode(), resourceNodeAtS07())))
                .getJSONObject(0);

        assertThat(first.getString("action")).isEqualTo("CLAIM_TASK");
        assertThat(first.getString("taskId")).isEqualTo("task-t06-s07");
    }

    @Test
    void skipsLateS13GuardAndKeepsMovingTowardGate() {
        D20GrandmasterHybridAgent agent = new D20GrandmasterHybridAgent(20);
        agent.onStart(start());

        JSONObject first = actions(agent.onInquire(inquireAt(
                playerAt("S13", 86.0D, 3, 1, 1),
                processCompleteEvents("S13"),
                new JSONArray(),
                nodes(),
                edges(),
                260,
                "NORMAL")))
                .getJSONObject(0);

        assertThat(first.getString("action")).isEqualTo("MOVE");
        assertThat(first.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void acceptsLargerFastHorseDetourBeforeGate() {
        D20GrandmasterHybridAgent agent = new D20GrandmasterHybridAgent(20);
        agent.onStart(startWithEdges(resourceDetourEdges()));

        JSONObject first = actions(agent.onInquire(inquireAt(
                playerAt("S01", 92.0D, 3, 0, 0),
                new JSONArray(),
                new JSONArray(),
                resourceDetourNodes(),
                resourceDetourEdges(),
                80,
                "NORMAL")))
                .getJSONObject(0);

        assertThat(first.getString("action")).isEqualTo("MOVE");
        assertThat(first.getString("targetNodeId")).isEqualTo("S07");
    }

    @Test
    void usesIceBoxBeforeFreshnessFallsTooLow() {
        D20GrandmasterHybridAgent agent = new D20GrandmasterHybridAgent(20);
        agent.onStart(start());
        JSONObject resources = new JSONObject();
        resources.put("ICE_BOX", 1);

        JSONObject first = actions(agent.onInquire(inquireAt(
                playerAt("S13", 82.0D, 3, 0, 0, resources),
                processCompleteEvents("S13"),
                new JSONArray(),
                nodes(),
                edges(),
                300,
                "NORMAL")))
                .getJSONObject(0);

        assertThat(first.getString("action")).isEqualTo("USE_RESOURCE");
        assertThat(first.getString("resourceType")).isEqualTo("ICE_BOX");
    }

    @Test
    void prefersRushSpeedWhileMovingWithAcceptableFreshness() {
        D20GrandmasterHybridAgent agent = new D20GrandmasterHybridAgent(20);
        agent.onStart(start());

        JSONArray actions = actions(agent.onInquire(inquireAt(
                playerAt("S13", 76.0D, 3, 0, 0),
                processCompleteEvents("S13"),
                new JSONArray(),
                nodes(),
                edges(),
                520,
                "RUSH")));

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("MOVE");
        assertThat(firstAction(actions, "RUSH_SPEED")).isNotNull();
        assertThat(firstAction(actions, "RUSH_PROTECT")).isNull();
    }

    @Test
    void turnsMoveBlockedByGuardIntoForcedPassInsteadOfWaiting() {
        D20GrandmasterHybridAgent agent = new D20GrandmasterHybridAgent(20);
        agent.onStart(start());

        JSONObject first = actions(agent.onInquire(inquireAt(
                playerAt("S13", 88.0D, 3, 1, 0),
                moveBlockedByGuardEvent("S14"),
                new JSONArray(),
                nodes(),
                edges(),
                330,
                "NORMAL")))
                .getJSONObject(0);

        assertThat(first.getString("action")).isEqualTo("FORCED_PASS");
        assertThat(first.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void skipsLowValueCurrentResourceNearGate() {
        D20GrandmasterHybridAgent agent = new D20GrandmasterHybridAgent(20);
        agent.onStart(start());

        JSONObject first = actions(agent.onInquire(inquireAt(
                playerAt("S13", 82.0D, 3, 0, 0),
                processCompleteEvents("S13"),
                new JSONArray(),
                lowValueResourceNodesAtS13(),
                edges(),
                430,
                "NORMAL")))
                .getJSONObject(0);

        assertThat(first.getString("action")).isEqualTo("MOVE");
        assertThat(first.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void retriesSoonAfterNonCriticalRejectBackoff() {
        D20GrandmasterHybridAgent agent = new D20GrandmasterHybridAgent(20);
        agent.onStart(start());

        actions(agent.onInquire(inquireAt(
                playerAt("S13", 86.0D, 3, 0, 0),
                rejectedObjectBusyEvent("S13"),
                new JSONArray(),
                nodes(),
                edges(),
                100,
                "NORMAL")));

        JSONObject retry = actions(agent.onInquire(inquireAt(
                playerAt("S13", 85.5D, 3, 0, 0),
                processCompleteEvents("S13"),
                new JSONArray(),
                nodes(),
                edges(),
                103,
                "NORMAL")))
                .getJSONObject(0);

        assertThat(retry.getString("action")).isEqualTo("MOVE");
        assertThat(retry.getString("targetNodeId")).isEqualTo("S14");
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

    private JSONObject startWithEdges(JSONArray edges) {
        JSONObject start = new JSONObject();
        start.put("edges", edges);
        return start;
    }

    private JSONObject inquire(JSONArray events, JSONArray tasks, JSONArray nodes, int guardActionPoint) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match-test");
        inquire.put("round", 130);
        inquire.put("phase", "RUSH");
        inquire.put("players", players(guardActionPoint));
        inquire.put("nodes", nodes);
        inquire.put("edges", edges());
        inquire.put("tasks", tasks);
        inquire.put("events", events);
        return inquire;
    }

    private JSONObject inquireAt(JSONObject player, JSONArray events, JSONArray tasks, JSONArray nodes,
                                 JSONArray edges, int round, String phase) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match-test");
        inquire.put("round", round);
        inquire.put("phase", phase);
        JSONArray players = new JSONArray();
        players.add(player);
        inquire.put("players", players);
        inquire.put("nodes", nodes);
        inquire.put("edges", edges);
        inquire.put("tasks", tasks);
        inquire.put("events", events);
        return inquire;
    }

    private JSONObject inquireAtS07(JSONArray tasks, JSONArray nodes) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match-test");
        inquire.put("round", 130);
        inquire.put("phase", "NORMAL");
        inquire.put("players", playersAtS07());
        inquire.put("nodes", nodes);
        inquire.put("edges", edgesAtS07());
        inquire.put("tasks", tasks);
        inquire.put("events", new JSONArray());
        return inquire;
    }

    private JSONArray players(int guardActionPoint) {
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
        player.put("guardActionPoint", guardActionPoint);
        player.put("rushTacticUsedCount", 0);
        player.put("resources", new JSONObject());
        player.put("buffs", new JSONArray());
        player.put("squadAvailable", 0);
        JSONArray players = new JSONArray();
        players.add(player);
        return players;
    }

    private JSONArray playersAtS07() {
        JSONArray players = new JSONArray();
        players.add(playerAt("S07", 90.0D, 3, 1, 1));
        return players;
    }

    private JSONObject playerAt(String nodeId, double freshness, int goodFruit, int badFruit, int guardActionPoint) {
        return playerAt(nodeId, freshness, goodFruit, badFruit, guardActionPoint, new JSONObject());
    }

    private JSONObject playerAt(String nodeId, double freshness, int goodFruit, int badFruit, int guardActionPoint,
                                JSONObject resources) {
        JSONObject player = new JSONObject();
        player.put("playerId", 20);
        player.put("state", "IDLE");
        player.put("currentNodeId", nodeId);
        player.put("nextNodeId", "");
        player.put("verified", false);
        player.put("delivered", false);
        player.put("freshness", freshness);
        player.put("goodFruit", goodFruit);
        player.put("badFruit", badFruit);
        player.put("guardActionPoint", guardActionPoint);
        player.put("rushTacticUsedCount", 0);
        player.put("resources", resources);
        player.put("buffs", new JSONArray());
        player.put("squadAvailable", 0);
        return player;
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

    private JSONArray resourceNodeAtS07() {
        JSONArray nodes = new JSONArray();
        JSONObject node = new JSONObject();
        node.put("nodeId", "S07");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        nodes.add(node);
        nodes.add(node("S14"));
        nodes.add(node("S15"));
        return nodes;
    }

    private JSONObject node(String nodeId) {
        JSONObject node = new JSONObject();
        node.put("nodeId", nodeId);
        return node;
    }

    private JSONArray taskAtCurrentNode() {
        JSONObject task = new JSONObject();
        task.put("taskId", "task-t06-s07");
        task.put("taskType", "T06");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("processRound", 3);
        task.put("expireRound", 200);
        task.put("processType", "STATION_PROCESS");
        task.put("score", 25);
        JSONArray tasks = new JSONArray();
        tasks.add(task);
        return tasks;
    }

    private JSONArray edges() {
        JSONArray edges = new JSONArray();
        edges.add(edge("S13", "S14"));
        edges.add(edge("S14", "S15"));
        return edges;
    }

    private JSONArray edgesAtS07() {
        JSONArray edges = new JSONArray();
        edges.add(edge("S07", "S14"));
        edges.add(edge("S14", "S15"));
        return edges;
    }

    private JSONArray processCompleteEvents() {
        return processCompleteEvents("S13");
    }

    private JSONArray processCompleteEvents(String nodeId) {
        JSONArray events = new JSONArray();
        JSONObject event = new JSONObject();
        event.put("type", "PROCESS_COMPLETE");
        JSONObject payload = new JSONObject();
        payload.put("playerId", 20);
        payload.put("targetNodeId", nodeId);
        event.put("payload", payload);
        events.add(event);
        return events;
    }

    private JSONArray moveBlockedByGuardEvent(String targetNodeId) {
        JSONArray events = processCompleteEvents("S13");
        JSONObject event = new JSONObject();
        event.put("type", "INVALID_ACTION");
        JSONObject payload = new JSONObject();
        payload.put("playerId", 20);
        payload.put("targetNodeId", targetNodeId);
        payload.put("errorCode", "MOVE_BLOCKED_BY_GUARD");
        event.put("payload", payload);
        events.add(event);
        return events;
    }

    private JSONArray rejectedObjectBusyEvent(String targetNodeId) {
        JSONArray events = processCompleteEvents("S13");
        JSONObject event = new JSONObject();
        event.put("type", "ACTION_REJECTED");
        JSONObject payload = new JSONObject();
        payload.put("playerId", 20);
        payload.put("targetNodeId", targetNodeId);
        payload.put("errorCode", "OBJECT_BUSY");
        event.put("payload", payload);
        events.add(event);
        return events;
    }

    private JSONArray resourceDetourNodes() {
        JSONArray nodes = new JSONArray();
        nodes.add(node("S01"));
        nodes.add(node("S02"));
        JSONObject resourceNode = node("S07");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        resourceNode.put("resourceStock", stock);
        nodes.add(resourceNode);
        nodes.add(node("S14"));
        nodes.add(node("S15"));
        return nodes;
    }

    private JSONArray lowValueResourceNodesAtS13() {
        JSONArray nodes = nodes();
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if ("S13".equals(node.getString("nodeId"))) {
                JSONObject stock = new JSONObject();
                stock.put("INTEL", 1);
                node.put("resourceStock", stock);
            }
        }
        return nodes;
    }

    private JSONArray resourceDetourEdges() {
        JSONArray edges = new JSONArray();
        edges.add(edge("S01", "S02", 1));
        edges.add(edge("S02", "S14", 9));
        edges.add(edge("S01", "S07", 8));
        edges.add(edge("S07", "S14", 12));
        edges.add(edge("S14", "S15", 1));
        return edges;
    }

    private JSONObject edge(String from, String to) {
        return edge(from, to, 1);
    }

    private JSONObject edge(String from, String to, int distance) {
        JSONObject edge = new JSONObject();
        edge.put("fromNodeId", from);
        edge.put("toNodeId", to);
        edge.put("distance", distance);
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
