package com.huawei.game.demo.official.d15;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class D15DrawDenierAgentTest {
    @Test
    void submitsDrawSeekingWindowCardWhenContestIsActive() {
        D15DrawDenierAgent agent = new D15DrawDenierAgent(15);
        agent.onStart(start());

        JSONArray actions = actions(agent.onInquire(inquire(4, contest(), new JSONArray())));

        JSONObject card = firstAction(actions, "WINDOW_CARD");
        assertThat(card).isNotNull();
        assertThat(card.getString("card")).isEqualTo("BING_ZHENG");
    }

    @Test
    void skipsWindowCardDuringDrawCooldown() {
        D15DrawDenierAgent agent = new D15DrawDenierAgent(15);
        agent.onStart(start());
        JSONArray events = new JSONArray();
        JSONObject event = new JSONObject();
        event.put("type", "WINDOW_CONTEST_DRAW");
        JSONObject payload = new JSONObject();
        payload.put("playerId", 15);
        payload.put("contestId", "contest-draw");
        event.put("payload", payload);
        events.add(event);

        JSONArray actions = actions(agent.onInquire(inquire(5, contest(), events)));

        assertThat(firstAction(actions, "WINDOW_CARD")).isNull();
    }

    @Test
    void rotatesCardWhenSecondBeatIsStillTied() {
        D15DrawDenierAgent agent = new D15DrawDenierAgent(15);
        agent.onStart(start());
        JSONObject contest = contest();
        contest.put("roundIndex", 2);
        contest.put("redPoint", 1);
        contest.put("bluePoint", 1);

        JSONArray actions = actions(agent.onInquire(inquire(8, contest, new JSONArray())));

        JSONObject card = firstAction(actions, "WINDOW_CARD");
        assertThat(card).isNotNull();
        assertThat(card.getString("card")).isEqualTo("XIAN_GONG");
    }

    private JSONObject start() {
        JSONObject start = new JSONObject();
        start.put("edges", edges());
        return start;
    }

    private JSONObject inquire(int round, JSONObject contest, JSONArray events) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match-test");
        inquire.put("round", round);
        inquire.put("phase", "NORMAL");
        inquire.put("players", players());
        inquire.put("nodes", nodes());
        inquire.put("edges", edges());
        inquire.put("contests", new JSONArray());
        inquire.getJSONArray("contests").add(contest);
        inquire.put("events", events);
        return inquire;
    }

    private JSONArray players() {
        JSONObject player = new JSONObject();
        player.put("playerId", 15);
        player.put("state", "IDLE");
        player.put("currentNodeId", "S01");
        player.put("nextNodeId", "");
        player.put("verified", false);
        player.put("delivered", false);
        player.put("freshness", 90.0D);
        player.put("goodFruit", 5);
        player.put("badFruit", 2);
        player.put("guardActionPoint", 1);
        player.put("resources", new JSONObject());
        player.put("buffs", new JSONArray());
        player.put("squadAvailable", 0);
        JSONArray players = new JSONArray();
        players.add(player);
        return players;
    }

    private JSONObject contest() {
        JSONObject contest = new JSONObject();
        contest.put("contestId", "contest-draw");
        contest.put("contestType", "RESOURCE");
        contest.put("redPlayerId", 15);
        contest.put("bluePlayerId", 99);
        contest.put("deadlineRound", 20);
        contest.put("resolved", false);
        return contest;
    }

    private JSONArray nodes() {
        JSONArray nodes = new JSONArray();
        for (String nodeId : new String[]{"S01", "S14", "S15"}) {
            JSONObject node = new JSONObject();
            node.put("nodeId", nodeId);
            nodes.add(node);
        }
        return nodes;
    }

    private JSONArray edges() {
        JSONArray edges = new JSONArray();
        edges.add(edge("S01", "S14"));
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
