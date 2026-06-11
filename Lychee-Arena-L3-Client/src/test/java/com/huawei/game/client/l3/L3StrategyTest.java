package com.huawei.game.client.l3;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l3.model.ActionCommand;
import com.huawei.game.client.l3.model.GameSnapshot;
import com.huawei.game.client.l3.strategy.L3Strategy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class L3StrategyTest {
    @Test
    void movesTowardGateUsingRouteGraph() {
        GameSnapshot snapshot = snapshotAt("S01", false, false, null);
        snapshot.updateStart(startWithEdges("S01", "S02", "S14", "S15"));

        ActionCommand action = new L3Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void continuesCurrentMoveUntilNodeEntered() {
        GameSnapshot snapshot = snapshotAt("S01", false, false, "S02");

        ActionCommand action = new L3Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void clearsObstacleWhenNextHopIsBlocked() {
        GameSnapshot snapshot = snapshotAt("S01", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S02");
        node.put("hasObstacle", true);
        snapshot.getNodes().put("S02", node);

        ActionCommand action = new L3Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLEAR");
        assertThat(action.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void prefersOpenAlternativeBeforeClearingObstacle() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S01", "S06", "S14"),
                "S01", false, false, null);
        snapshot.updateStart(startWithEdges("S01", "S02", "S14"));
        JSONObject obstacle = new JSONObject();
        obstacle.put("nodeId", "S06");
        obstacle.put("hasObstacle", true);
        snapshot.getNodes().put("S06", obstacle);

        ActionCommand action = new L3Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void verifiesGateBeforeDelivery() {
        GameSnapshot snapshot = snapshotAt("S14", false, false, null);

        ActionCommand action = new L3Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("VERIFY_GATE");
        assertThat(action.getTargetNodeId()).isEqualTo("S14");
    }

    @Test
    void deliversAtTerminalAfterGateVerified() {
        GameSnapshot snapshot = snapshotAt("S15", true, false, null);

        ActionCommand action = new L3Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("DELIVER");
    }

    private GameSnapshot snapshotAt(String currentNodeId, boolean verified, boolean delivered, String nextNodeId) {
        return snapshotAtWithStart(startWithEdges("S01", "S02", "S14", "S15"),
                currentNodeId, verified, delivered, nextNodeId);
    }

    private GameSnapshot snapshotAtWithStart(JSONObject start, String currentNodeId, boolean verified,
                                             boolean delivered, String nextNodeId) {
        GameSnapshot snapshot = new GameSnapshot(1001);
        snapshot.updateStart(start);
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match_001");
        inquire.put("round", 7);
        JSONArray players = new JSONArray();
        JSONObject self = new JSONObject();
        self.put("playerId", 1001);
        self.put("currentNodeId", currentNodeId);
        self.put("nextNodeId", nextNodeId);
        self.put("verified", verified);
        self.put("delivered", delivered);
        self.put("freshness", 100.0D);
        self.put("goodFruit", 100);
        self.put("badFruit", 0);
        self.put("state", nextNodeId == null ? "IDLE" : "MOVING");
        self.put("resources", new JSONObject());
        self.put("buffs", new JSONArray());
        players.add(self);
        inquire.put("players", players);
        snapshot.updateInquire(inquire);
        return snapshot;
    }

    private JSONObject startWithEdges(String... nodes) {
        JSONObject start = new JSONObject();
        start.put("matchId", "match_001");
        JSONArray edges = new JSONArray();
        for (int i = 0; i < nodes.length - 1; i++) {
            JSONObject edge = new JSONObject();
            edge.put("edgeId", nodes[i] + "_" + nodes[i + 1]);
            edge.put("fromNode", nodes[i]);
            edge.put("toNode", nodes[i + 1]);
            edge.put("bidirectional", true);
            edges.add(edge);
        }
        start.put("edges", edges);
        return start;
    }
}
