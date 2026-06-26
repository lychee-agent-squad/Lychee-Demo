package com.huawei.game.demo.official.l5;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class L5GrandmasterPlannerAgentTest {
    @Test
    void claimsDynamicFreshnessTaskTemplateWhenCurrentNodeIsEligible() {
        L5GrandmasterPlannerAgent agent = new L5GrandmasterPlannerAgent(5);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S09", "toNode": "S14", "distance": 20, "bidirectional": true}
                    ]
                  },
                  "taskTemplates": [
                    {
                      "taskTemplateId": "T03",
                      "processType": "FRESHNESS_CHECK",
                      "candidateNodeIds": ["S09", "S14"],
                      "requiredFreshness": 80.0,
                      "score": 15
                    }
                  ]
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l5-dynamic-task",
                  "round": 95,
                  "tasks": [
                    {
                      "taskId": "T03_095_01",
                      "taskTemplateId": "T03",
                      "nodeId": "S09",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "FRESHNESS_CHECK",
                      "requiredFreshness": 80.0,
                      "score": 15,
                      "processRound": 4,
                      "expireRound": 180
                    }
                  ],
                  "players": [
                    {
                      "playerId": 5,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S09",
                      "freshness": 86.0,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("CLAIM_TASK");
        assertThat(action.getString("taskId")).isEqualTo("T03_095_01");
    }

    @Test
    void movesTowardHighValueDynamicTaskWhenDetourIsAffordable() {
        L5GrandmasterPlannerAgent agent = new L5GrandmasterPlannerAgent(5);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S01", "toNode": "S02", "distance": 8, "bidirectional": true},
                      {"fromNode": "S02", "toNode": "S14", "distance": 8, "bidirectional": true},
                      {"fromNode": "S01", "toNode": "S07", "distance": 9, "bidirectional": true},
                      {"fromNode": "S07", "toNode": "S14", "distance": 9, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l5-task-detour",
                  "round": 50,
                  "tasks": [
                    {
                      "taskId": "T10_050_01",
                      "taskTemplateId": "T10",
                      "nodeId": "S07",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "DELIVER_FRESHNESS_CHECK",
                      "requiredFreshness": 80.0,
                      "score": 30,
                      "processRound": 2,
                      "expireRound": 120
                    }
                  ],
                  "players": [
                    {
                      "playerId": 5,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S01",
                      "freshness": 92.0,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S07");
    }

    @Test
    void deliveredStateAlwaysRiskGatesToSingleWaitAction() {
        L5GrandmasterPlannerAgent agent = new L5GrandmasterPlannerAgent(5);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l5-delivered",
                  "round": 501,
                  "phase": "RUSH",
                  "activeContests": [
                    {"contestId": "C1", "playerId": 5, "resolved": false}
                  ],
                  "players": [
                    {
                      "playerId": 5,
                      "camp": "BLUE",
                      "state": "DELIVERED",
                      "currentNodeId": "S15",
                      "verified": true,
                      "delivered": true,
                      "goodFruit": 90,
                      "resources": {"PASS_TOKEN": 1}
                    }
                  ]
                }
                """)));

        assertThat(root.getJSONObject("msg_data").getJSONArray("actions")).hasSize(1);
        assertThat(firstAction(root).getString("action")).isEqualTo("WAIT");
    }

    @Test
    void processesCurrentConfiguredStationBeforeLeavingIt() {
        L5GrandmasterPlannerAgent agent = new L5GrandmasterPlannerAgent(5);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S02", "toNode": "S14", "distance": 30, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l5-process-station",
                  "round": 96,
                  "nodes": [
                    {"nodeId": "S02", "processType": "TRANSFER", "processRound": 4}
                  ],
                  "players": [
                    {
                      "playerId": 5,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "freshness": 90.0,
                      "verified": false,
                      "resources": {}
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
        L5GrandmasterPlannerAgent agent = new L5GrandmasterPlannerAgent(50);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S02", "toNode": "S14", "distance": 30, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l5-process-yield",
                  "round": 97,
                  "nodes": [
                    {"nodeId": "S02", "processType": "TRANSFER", "processRound": 4}
                  ],
                  "players": [
                    {
                      "playerId": 10,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "freshness": 90.0,
                      "verified": false,
                      "resources": {}
                    },
                    {
                      "playerId": 50,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "freshness": 90.0,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("WAIT");
    }

    @Test
    void unverifiedPlayerAtTerminalReturnsToGateInsteadOfClaimingTerminalOpportunity() {
        L5GrandmasterPlannerAgent agent = new L5GrandmasterPlannerAgent(5);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S14", "toNode": "S15", "distance": 2, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l5-s15-risk-gate",
                  "round": 120,
                  "nodes": [
                    {"nodeId": "S15", "resourceStock": {"FAST_HORSE": 1}}
                  ],
                  "tasks": [
                    {
                      "taskId": "T10_120_01",
                      "nodeId": "S15",
                      "active": true,
                      "processType": "DELIVER_FRESHNESS_CHECK",
                      "score": 40,
                      "processRound": 1,
                      "expireRound": 200
                    }
                  ],
                  "players": [
                    {
                      "playerId": 5,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S15",
                      "freshness": 95.0,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void usesRushSpeedBeforeGateWhenRushPhaseAndGateDistanceIsLong() {
        L5GrandmasterPlannerAgent agent = new L5GrandmasterPlannerAgent(5);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S09", "toNode": "S14", "distance": 50, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l5-pregate-rush",
                  "round": 185,
                  "phase": "RUSH",
                  "players": [
                    {
                      "playerId": 5,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S09",
                      "freshness": 85.0,
                      "verified": false,
                      "goodFruit": 3,
                      "rushTacticUsedCount": 0,
                      "resources": {}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("RUSH_SPEED");
    }

    @Test
    void bindsBreakOrderToGateWindowCardDuringRushContest() {
        L5GrandmasterPlannerAgent agent = new L5GrandmasterPlannerAgent(5);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l5-gate-window-break-order",
                  "round": 421,
                  "phase": "RUSH",
                  "activeContests": [
                    {
                      "contestId": "C_420_002",
                      "contestType": "GATE",
                      "redPlayerId": 5,
                      "bluePlayerId": 6,
                      "roundIndex": 1,
                      "deadlineRound": 422,
                      "resolved": false
                    }
                  ],
                  "players": [
                    {
                      "playerId": 5,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S14",
                      "freshness": 72.0,
                      "verified": false,
                      "goodFruit": 91,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "resources": {}
                    }
                  ]
                }
                """)));

        JSONObject windowAction = root.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(1);
        assertThat(windowAction.getString("action")).isEqualTo("WINDOW_CARD");
        assertThat(windowAction.getString("contestId")).isEqualTo("C_420_002");
        assertThat(windowAction.getString("card")).isEqualTo("BING_ZHENG");
        assertThat(windowAction.getString("rushTactic")).isEqualTo("BREAK_ORDER");
    }

    @Test
    void staggersGateVerifyThenBindsBreakOrderWhenOpponentIsAlsoAtGate() {
        L5GrandmasterPlannerAgent agent = new L5GrandmasterPlannerAgent(5);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject first = json(agent.onInquire(json("""
                {
                  "matchId": "m-l5-stagger-gate",
                  "round": 412,
                  "phase": "RUSH",
                  "players": [
                    {
                      "playerId": 5,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S14",
                      "freshness": 69.0,
                      "verified": false,
                      "goodFruit": 91,
                      "rushTacticUsedCount": 0,
                      "resources": {}
                    },
                    {
                      "playerId": 6,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S14",
                      "freshness": 69.0,
                      "verified": false,
                      "goodFruit": 91,
                      "rushTacticUsedCount": 0,
                      "resources": {}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(first).getString("action")).isEqualTo("WAIT");

        JSONObject second = json(agent.onInquire(json("""
                {
                  "matchId": "m-l5-stagger-gate",
                  "round": 413,
                  "phase": "RUSH",
                  "players": [
                    {
                      "playerId": 5,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S14",
                      "freshness": 68.9,
                      "verified": false,
                      "goodFruit": 91,
                      "rushTacticUsedCount": 0,
                      "resources": {}
                    },
                    {
                      "playerId": 6,
                      "camp": "BLUE",
                      "state": "VERIFYING",
                      "currentNodeId": "S14",
                      "freshness": 68.9,
                      "verified": false,
                      "goodFruit": 91,
                      "rushTacticUsedCount": 0,
                      "resources": {}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(second).getString("action")).isEqualTo("VERIFY_GATE");
        assertThat(firstAction(second).getString("rushTactic")).isEqualTo("BREAK_ORDER");
    }

    private static JSONObject json(String text) {
        return JSON.parseObject(text);
    }

    private static JSONObject firstAction(JSONObject root) {
        return root.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
    }
}
