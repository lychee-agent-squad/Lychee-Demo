package com.huawei.game.demo.official.l2;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class L2ResourceRouteAgentTest {
    @Test
    void usesIceBoxWhenFreshnessIsLow() {
        L2ResourceRouteAgent agent = new L2ResourceRouteAgent(2);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-ice",
                  "round": 40,
                  "players": [
                    {
                      "playerId": 2,
                      "state": "IDLE",
                      "currentNodeId": "S07",
                      "freshness": 71.5,
                      "resources": {"ICE_BOX": 1},
                      "verified": false
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("USE_RESOURCE");
        assertThat(action.getString("resourceType")).isEqualTo("ICE_BOX");
    }

    @Test
    void claimsHighValueResourceAtCurrentNode() {
        L2ResourceRouteAgent agent = new L2ResourceRouteAgent(2);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-resource",
                  "round": 41,
                  "nodes": [
                    {
                      "nodeId": "S07",
                      "resourceStock": {"FAST_HORSE": 1, "INTEL": 1}
                    }
                  ],
                  "players": [
                    {
                      "playerId": 2,
                      "state": "IDLE",
                      "currentNodeId": "S07",
                      "freshness": 90.0,
                      "resources": {},
                      "verified": false
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S07");
        assertThat(action.getString("resourceType")).isEqualTo("FAST_HORSE");
    }

    @Test
    void yieldsCurrentResourceClaimToLowerPlayerIdAtSameNode() {
        L2ResourceRouteAgent agent = new L2ResourceRouteAgent(20);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-resource-yield",
                  "round": 41,
                  "nodes": [
                    {
                      "nodeId": "S07",
                      "resourceStock": {"FAST_HORSE": 1}
                    }
                  ],
                  "players": [
                    {
                      "playerId": 10,
                      "state": "IDLE",
                      "currentNodeId": "S07",
                      "freshness": 90.0,
                      "resources": {},
                      "verified": false
                    },
                    {
                      "playerId": 20,
                      "state": "IDLE",
                      "currentNodeId": "S07",
                      "freshness": 90.0,
                      "resources": {},
                      "verified": false
                    }
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("WAIT");
    }

    @Test
    void ignoresLowValueCurrentResourceToKeepDeliveryRouteMoving() {
        L2ResourceRouteAgent agent = new L2ResourceRouteAgent(2);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S04", "toNode": "S14", "distance": 20, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-low-resource",
                  "round": 41,
                  "nodes": [
                    {
                      "nodeId": "S04",
                      "resourceStock": {"BOAT_RIGHT": 1}
                    }
                  ],
                  "players": [
                    {
                      "playerId": 2,
                      "state": "IDLE",
                      "currentNodeId": "S04",
                      "freshness": 90.0,
                      "resources": {},
                      "verified": false
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void claimsActiveLowRiskTaskAtCurrentNode() {
        L2ResourceRouteAgent agent = new L2ResourceRouteAgent(2);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-task",
                  "round": 42,
                  "tasks": [
                    {
                      "taskId": "T02_001",
                      "nodeId": "S07",
                      "processType": "STATION_PROCESS",
                      "processRound": 4,
                      "score": 15,
                      "active": true,
                      "completed": false,
                      "expireRound": 80
                    }
                  ],
                  "players": [
                    {
                      "playerId": 2,
                      "state": "IDLE",
                      "currentNodeId": "S07",
                      "freshness": 90.0,
                      "resources": {},
                      "verified": false
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("CLAIM_TASK");
        assertThat(action.getString("taskId")).isEqualTo("T02_001");
    }

    @Test
    void prefersResourceDetourWhenItIsCloseToShortestPath() {
        L2ResourceRouteAgent agent = new L2ResourceRouteAgent(2);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S01", "toNode": "S02", "distance": 10, "bidirectional": true},
                      {"fromNode": "S02", "toNode": "S14", "distance": 10, "bidirectional": true},
                      {"fromNode": "S01", "toNode": "S07", "distance": 11, "bidirectional": true},
                      {"fromNode": "S07", "toNode": "S14", "distance": 11, "bidirectional": true},
                      {"fromNode": "S14", "toNode": "S15", "distance": 2, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-detour",
                  "round": 43,
                  "nodes": [
                    {"nodeId": "S07", "resourceStock": {"FAST_HORSE": 1}}
                  ],
                  "players": [
                    {
                      "playerId": 2,
                      "state": "IDLE",
                      "currentNodeId": "S01",
                      "freshness": 90.0,
                      "resources": {},
                      "verified": false
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S07");
    }

    @Test
    void avoidsWaterDetourWhenHeavyRainIsForecast() {
        L2ResourceRouteAgent agent = new L2ResourceRouteAgent(2);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S01", "toNode": "S02", "distance": 10, "routeType": "OFFICIAL", "bidirectional": true},
                      {"fromNode": "S02", "toNode": "S14", "distance": 10, "routeType": "OFFICIAL", "bidirectional": true},
                      {"fromNode": "S01", "toNode": "S04", "distance": 9, "routeType": "WATER", "bidirectional": true},
                      {"fromNode": "S04", "toNode": "S14", "distance": 9, "routeType": "WATER", "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-rain",
                  "round": 44,
                  "weather": {
                    "forecast": [
                      {"type": "HEAVY_RAIN", "region": "WATER", "startRound": 50, "durationRound": 60}
                    ]
                  },
                  "nodes": [
                    {"nodeId": "S04", "resourceStock": {"BOAT_RIGHT": 1}}
                  ],
                  "players": [
                    {
                      "playerId": 2,
                      "state": "IDLE",
                      "currentNodeId": "S01",
                      "freshness": 90.0,
                      "resources": {},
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
    void processesCurrentConfiguredStationBeforeLeavingIt() {
        L2ResourceRouteAgent agent = new L2ResourceRouteAgent(2);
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
                  "round": 49,
                  "nodes": [
                    {"nodeId": "S02", "processType": "TRANSFER", "processRound": 4}
                  ],
                  "players": [
                    {
                      "playerId": 2,
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "freshness": 90.0,
                      "resources": {},
                      "verified": false
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("PROCESS");
        assertThat(action.getString("targetNodeId")).isEqualTo("S02");
    }

    @Test
    void yieldsProcessStationToLowerPlayerIdAtSameNode() {
        L2ResourceRouteAgent agent = new L2ResourceRouteAgent(20);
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
                  "round": 49,
                  "nodes": [
                    {"nodeId": "S02", "processType": "TRANSFER", "processRound": 4}
                  ],
                  "players": [
                    {
                      "playerId": 10,
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "freshness": 90.0,
                      "resources": {},
                      "verified": false
                    },
                    {
                      "playerId": 20,
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "freshness": 90.0,
                      "resources": {},
                      "verified": false
                    }
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("WAIT");
    }

    @Test
    void keepsMovingWhenOnlyFutureObstacleBlocksVerifyGateRoute() {
        L2ResourceRouteAgent agent = new L2ResourceRouteAgent(2);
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
                  "round": 47,
                  "nodes": [
                    {"nodeId": "S11", "hasObstacle": true}
                  ],
                  "players": [
                    {
                      "playerId": 2,
                      "state": "WAITING",
                      "currentNodeId": "S01",
                      "freshness": 90.0,
                      "resources": {},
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
    void clearsAdjacentObstacleOnRequiredVerifyGateRoute() {
        L2ResourceRouteAgent agent = new L2ResourceRouteAgent(2);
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
                  "round": 48,
                  "nodes": [
                    {"nodeId": "S11", "hasObstacle": true}
                  ],
                  "players": [
                    {
                      "playerId": 2,
                      "state": "WAITING",
                      "currentNodeId": "S10",
                      "freshness": 90.0,
                      "resources": {},
                      "verified": false
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("CLEAR");
        assertThat(action.getString("targetNodeId")).isEqualTo("S11");
    }

    @Test
    void stillVerifiesAndDeliversAfterResourceRouting() {
        L2ResourceRouteAgent agent = new L2ResourceRouteAgent(2);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S14", "toNode": "S15", "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject verify = json(agent.onInquire(json("""
                {
                  "matchId": "m-verify",
                  "round": 45,
                  "players": [
                    {"playerId": 2, "state": "IDLE", "currentNodeId": "S14", "verified": false}
                  ]
                }
                """)));
        assertThat(firstAction(verify).getString("action")).isEqualTo("VERIFY_GATE");

        JSONObject deliver = json(agent.onInquire(json("""
                {
                  "matchId": "m-deliver",
                  "round": 46,
                  "players": [
                    {"playerId": 2, "state": "IDLE", "currentNodeId": "S15", "verified": true}
                  ]
                }
                """)));
        assertThat(firstAction(deliver).getString("action")).isEqualTo("DELIVER");
    }

    private static JSONObject json(String text) {
        return JSON.parseObject(text);
    }

    private static JSONObject firstAction(JSONObject root) {
        return root.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
    }
}
