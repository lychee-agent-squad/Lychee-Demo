package com.huawei.game.demo.official.l1;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class L1FinishAgentTest {
    @Test
    void movesToNextHopTowardVerifyGateBeforeVerified() {
        L1FinishAgent agent = new L1FinishAgent(2);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S01", "toNode": "S02", "bidirectional": true},
                      {"fromNode": "S02", "toNode": "S14", "bidirectional": true},
                      {"fromNode": "S14", "toNode": "S15", "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-1",
                  "round": 5,
                  "players": [
                    {"playerId": 2, "currentNodeId": "S01", "verified": false}
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S02");
    }

    @Test
    void choosesLowerDistancePathWhenEdgesHaveWeights() {
        L1FinishAgent agent = new L1FinishAgent(2);
        agent.onStart(json("""
                {
                  "edges": [
                    {"fromNodeId": "S01", "toNodeId": "S02", "distance": 100, "bidirectional": true},
                    {"fromNodeId": "S02", "toNodeId": "S14", "distance": 100, "bidirectional": true},
                    {"fromNodeId": "S01", "toNodeId": "S03", "distance": 10, "bidirectional": true},
                    {"fromNodeId": "S03", "toNodeId": "S14", "distance": 10, "bidirectional": true}
                  ]
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-weight",
                  "round": 1,
                  "players": [
                    {"playerId": 2, "currentNodeId": "S01", "verified": false}
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S03");
    }

    @Test
    void avoidsObstacleNodesWhenMovingTowardVerifyGate() {
        L1FinishAgent agent = new L1FinishAgent(2);
        agent.onStart(json("""
                {
                  "edges": [
                    {"fromNode": "S01", "toNode": "S02", "bidirectional": true},
                    {"fromNode": "S02", "toNode": "S03", "bidirectional": true},
                    {"fromNode": "S03", "toNode": "S07", "bidirectional": true},
                    {"fromNode": "S07", "toNode": "S09", "bidirectional": true},
                    {"fromNode": "S09", "toNode": "S14", "bidirectional": true},
                    {"fromNode": "S01", "toNode": "S06", "bidirectional": true},
                    {"fromNode": "S06", "toNode": "S08", "bidirectional": true},
                    {"fromNode": "S08", "toNode": "S14", "bidirectional": true}
                  ]
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-obstacle",
                  "round": 1,
                  "nodes": [
                    {"nodeId": "S06", "hasObstacle": true},
                    {"nodeId": "S08", "hasObstacle": true}
                  ],
                  "players": [
                    {"playerId": 2, "currentNodeId": "S01", "verified": false}
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S02");
    }

    @Test
    void keepsMovingWhenOnlyFutureObstacleBlocksVerifyGateRoute() {
        L1FinishAgent agent = new L1FinishAgent(2);
        agent.onStart(json("""
                {
                  "edges": [
                    {"fromNodeId": "S01", "toNodeId": "S02", "distance": 30, "bidirectional": true},
                    {"fromNodeId": "S02", "toNodeId": "S10", "distance": 30, "bidirectional": true},
                    {"fromNodeId": "S10", "toNodeId": "S11", "distance": 30, "bidirectional": true},
                    {"fromNodeId": "S11", "toNodeId": "S14", "distance": 30, "bidirectional": true}
                  ]
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-future-obstacle",
                  "round": 1,
                  "nodes": [
                    {"nodeId": "S11", "hasObstacle": true}
                  ],
                  "players": [
                    {"playerId": 2, "state": "WAITING", "currentNodeId": "S01", "verified": false}
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S02");
    }

    @Test
    void processesCurrentConfiguredStationBeforeLeavingIt() {
        L1FinishAgent agent = new L1FinishAgent(2);
        agent.onStart(json("""
                {
                  "edges": [
                    {"fromNodeId": "S02", "toNodeId": "S14", "distance": 30, "bidirectional": true}
                  ]
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-process-station",
                  "round": 2,
                  "nodes": [
                    {"nodeId": "S02", "processType": "TRANSFER", "processRound": 4}
                  ],
                  "players": [
                    {"playerId": 2, "state": "IDLE", "currentNodeId": "S02", "verified": false}
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("PROCESS");
        assertThat(action.getString("targetNodeId")).isEqualTo("S02");
    }

    @Test
    void yieldsProcessStationToLowerPlayerIdAtSameNode() {
        L1FinishAgent agent = new L1FinishAgent(20);
        agent.onStart(json("""
                {
                  "edges": [
                    {"fromNodeId": "S02", "toNodeId": "S14", "distance": 30, "bidirectional": true}
                  ]
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-process-yield",
                  "round": 2,
                  "nodes": [
                    {"nodeId": "S02", "processType": "TRANSFER", "processRound": 4}
                  ],
                  "players": [
                    {"playerId": 10, "state": "IDLE", "currentNodeId": "S02", "verified": false},
                    {"playerId": 20, "state": "IDLE", "currentNodeId": "S02", "verified": false}
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("WAIT");
    }

    @Test
    void clearsAdjacentObstacleOnRequiredVerifyGateRoute() {
        L1FinishAgent agent = new L1FinishAgent(2);
        agent.onStart(json("""
                {
                  "edges": [
                    {"fromNodeId": "S10", "toNodeId": "S11", "distance": 30, "bidirectional": true},
                    {"fromNodeId": "S11", "toNodeId": "S14", "distance": 30, "bidirectional": true}
                  ]
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-clear-obstacle",
                  "round": 1,
                  "nodes": [
                    {"nodeId": "S11", "hasObstacle": true}
                  ],
                  "players": [
                    {"playerId": 2, "state": "WAITING", "currentNodeId": "S10", "verified": false}
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("CLEAR");
        assertThat(action.getString("targetNodeId")).isEqualTo("S11");
    }

    @Test
    void continuesCurrentMoveWhenAlreadyMoving() {
        L1FinishAgent agent = new L1FinishAgent(2);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S01", "toNode": "S02", "bidirectional": true},
                      {"fromNode": "S02", "toNode": "S14", "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-moving",
                  "round": 3,
                  "players": [
                    {
                      "playerId": 2,
                      "state": "MOVING",
                      "currentNodeId": "S01",
                      "nextNodeId": "S02",
                      "verified": false
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S02");
    }

    @Test
    void waitsWhileVerifyGateIsProcessing() {
        L1FinishAgent agent = new L1FinishAgent(2);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-verifying",
                  "round": 6,
                  "players": [
                    {"playerId": 2, "state": "VERIFYING", "currentNodeId": "S14", "verified": false}
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("WAIT");
    }

    @Test
    void verifiesGateAtS14BeforeMovingToTerminal() {
        L1FinishAgent agent = new L1FinishAgent(2);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-2",
                  "round": 6,
                  "players": [
                    {"playerId": 2, "currentNodeId": "S14", "verified": false}
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("VERIFY_GATE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void movesToS15AfterVerified() {
        L1FinishAgent agent = new L1FinishAgent(2);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S14", "toNode": "S15", "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-3",
                  "round": 7,
                  "players": [
                    {"playerId": 2, "currentNodeId": "S14", "verified": true}
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S15");
    }

    @Test
    void deliversAtS15AfterVerified() {
        L1FinishAgent agent = new L1FinishAgent(2);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-4",
                  "round": 8,
                  "players": [
                    {"playerId": 2, "currentNodeId": "S15", "verified": true, "delivered": false}
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("DELIVER");
    }

    @Test
    void waitsAfterDelivered() {
        L1FinishAgent agent = new L1FinishAgent(2);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-5",
                  "round": 9,
                  "players": [
                    {"playerId": 2, "currentNodeId": "S15", "verified": true, "delivered": true}
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("WAIT");
    }

    @Test
    void waitsWhenTargetIsUnreachable() {
        L1FinishAgent agent = new L1FinishAgent(2);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S01", "toNode": "S02", "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-3",
                  "round": 7,
                  "players": [
                    {"playerId": 2, "currentNodeId": "S01", "verified": false}
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("WAIT");
    }

    private static JSONObject json(String text) {
        return JSON.parseObject(text);
    }

    private static JSONObject firstAction(JSONObject root) {
        return root.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
    }
}
