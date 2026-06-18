package com.huawei.game.demo.official.l6;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class L6ChampionPlannerAgentTest {
    @Test
    void prioritizesCurrentHighValueTaskOverCurrentResource() {
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(6);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S09", "toNode": "S14", "distance": 20, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-task-before-resource",
                  "round": 90,
                  "nodes": [
                    {"nodeId": "S09", "resourceStock": {"FAST_HORSE": 1}}
                  ],
                  "tasks": [
                    {
                      "taskId": "T10_090_01",
                      "nodeId": "S09",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "DELIVER_FRESHNESS_CHECK",
                      "requiredFreshness": 80.0,
                      "score": 34,
                      "processRound": 2,
                      "expireRound": 150
                    }
                  ],
                  "players": [
                    {
                      "playerId": 6,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S09",
                      "freshness": 92.0,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("CLAIM_TASK");
        assertThat(action.getString("taskId")).isEqualTo("T10_090_01");
    }

    @Test
    void skipsLowValueIntelAtCurrentNodeAndKeepsMoving() {
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(6);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S01", "toNode": "S02", "distance": 6, "bidirectional": true},
                      {"fromNode": "S02", "toNode": "S14", "distance": 8, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-skip-intel",
                  "round": 35,
                  "nodes": [
                    {"nodeId": "S01", "resourceStock": {"INTEL": 1}}
                  ],
                  "players": [
                    {
                      "playerId": 6,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S01",
                      "freshness": 96.0,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S02");
    }

    @Test
    void doesNotSetLateGuardAtS13AfterRequiredProcessIsComplete() {
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(6);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S13", "toNode": "S14", "distance": 4, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-s13-tempo",
                  "round": 210,
                  "events": [
                    {
                      "type": "PROCESS_COMPLETE",
                      "payload": {
                        "playerId": 6,
                        "targetNodeId": "S13"
                      }
                    }
                  ],
                  "nodes": [
                    {"nodeId": "S13"}
                  ],
                  "players": [
                    {
                      "playerId": 6,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S13",
                      "freshness": 88.0,
                      "verified": false,
                      "goodFruit": 4,
                      "guardActionPoint": 1,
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
    void usesRushSpeedAtChampionPregateThreshold() {
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(6);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S09", "toNode": "S14", "distance": 24, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-pregate-rush",
                  "round": 185,
                  "phase": "RUSH",
                  "players": [
                    {
                      "playerId": 6,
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
    void usesIceBoxBeforeFreshnessDropsIntoDangerZone() {
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(6);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S09", "toNode": "S14", "distance": 20, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-early-icebox",
                  "round": 160,
                  "players": [
                    {
                      "playerId": 6,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S09",
                      "freshness": 79.0,
                      "verified": false,
                      "resources": {"ICE_BOX": 1}
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("USE_RESOURCE");
        assertThat(action.getString("resourceType")).isEqualTo("ICE_BOX");
    }

    @Test
    void processesRequiredStationBeforeLeavingAndMovesAfterCompletion() {
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(6);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S02", "toNode": "S03", "distance": 5, "bidirectional": true},
                      {"fromNode": "S03", "toNode": "S14", "distance": 8, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject first = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-process-required",
                  "round": 20,
                  "players": [
                    {
                      "playerId": 6,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "freshness": 97.0,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(first).getString("action")).isEqualTo("PROCESS");
        assertThat(firstAction(first).getString("targetNodeId")).isEqualTo("S02");

        JSONObject second = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-process-required",
                  "round": 26,
                  "events": [
                    {
                      "type": "PROCESS_COMPLETE",
                      "payload": {
                        "playerId": 6,
                        "targetNodeId": "S02"
                      }
                    }
                  ],
                  "players": [
                    {
                      "playerId": 6,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "freshness": 96.7,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(second).getString("action")).isEqualTo("MOVE");
        assertThat(firstAction(second).getString("targetNodeId")).isEqualTo("S03");
    }

    @Test
    void retriesProcessWhenNoLowerPriorityOpponentIsVisible() {
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(7);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S02", "toNode": "S03", "distance": 5, "bidirectional": true},
                      {"fromNode": "S03", "toNode": "S14", "distance": 8, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject first = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-process-backoff",
                  "round": 30,
                  "messages": [
                    {
                      "type": "ACTION_REJECTED",
                      "payload": {
                        "playerId": 7,
                        "action": "PROCESS",
                        "errorCode": "OBJECT_BUSY",
                        "targetNodeId": "S02"
                      }
                    }
                  ],
                  "players": [
                    {
                      "playerId": 7,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "freshness": 96.0,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(first).getString("action")).isEqualTo("PROCESS");

        JSONObject second = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-process-backoff",
                  "round": 32,
                  "players": [
                    {
                      "playerId": 7,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "freshness": 95.8,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(second).getString("action")).isEqualTo("PROCESS");
    }

    @Test
    void ignoresBusyEventsWithoutTargetNodeWhenUpdatingProcessBackoff() {
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(6);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S02", "toNode": "S03", "distance": 5, "bidirectional": true}
                    ]
                  }
                }
                """));

        assertThatCode(() -> agent.onInquire(json("""
                {
                  "matchId": "m-l6-busy-missing-target",
                  "round": 370,
                  "messages": [
                    {
                      "type": "ACTION_REJECTED",
                      "payload": {
                        "playerId": 6,
                        "action": "CLAIM_TASK",
                        "errorCode": "OBJECT_BUSY"
                      }
                    }
                  ],
                  "players": [
                    {
                      "playerId": 6,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "freshness": 94.0,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """))).doesNotThrowAnyException();
    }

    @Test
    void lowerPlayerIdRetriesProcessImmediatelyAfterRoundConflict() {
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(10);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S02", "toNode": "S03", "distance": 5, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-process-low-id-breaks-lockstep",
                  "round": 11,
                  "actionResults": [
                    {
                      "playerId": 10,
                      "action": "PROCESS",
                      "errorCode": "OBJECT_BUSY",
                      "targetNodeId": "S02"
                    }
                  ],
                  "nodes": [
                    {"nodeId": "S02", "processRound": 4}
                  ],
                  "players": [
                    {
                      "playerId": 10,
                      "camp": "RED",
                      "state": "WAITING",
                      "currentNodeId": "S02",
                      "freshness": 96.0,
                      "verified": false,
                      "resources": {}
                    },
                    {
                      "playerId": 20,
                      "camp": "BLUE",
                      "state": "WAITING",
                      "currentNodeId": "S02",
                      "freshness": 96.0,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("PROCESS");
    }

    @Test
    void higherPlayerIdYieldsFullProcessWindowAfterRoundConflict() {
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(20);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S02", "toNode": "S03", "distance": 5, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject first = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-process-high-id-yields",
                  "round": 11,
                  "actionResults": [
                    {
                      "playerId": 20,
                      "action": "PROCESS",
                      "errorCode": "OBJECT_BUSY",
                      "targetNodeId": "S02"
                    }
                  ],
                  "nodes": [
                    {"nodeId": "S02", "processRound": 4}
                  ],
                  "players": [
                    {
                      "playerId": 10,
                      "camp": "RED",
                      "state": "WAITING",
                      "currentNodeId": "S02",
                      "freshness": 96.0,
                      "verified": false,
                      "resources": {}
                    },
                    {
                      "playerId": 20,
                      "camp": "BLUE",
                      "state": "WAITING",
                      "currentNodeId": "S02",
                      "freshness": 96.0,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(first).getString("action")).isEqualTo("WAIT");

        JSONObject second = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-process-high-id-yields",
                  "round": 13,
                  "nodes": [
                    {"nodeId": "S02", "processRound": 4}
                  ],
                  "players": [
                    {
                      "playerId": 10,
                      "camp": "RED",
                      "state": "PROCESSING",
                      "currentNodeId": "S02",
                      "freshness": 95.9,
                      "verified": false,
                      "resources": {}
                    },
                    {
                      "playerId": 20,
                      "camp": "BLUE",
                      "state": "WAITING",
                      "currentNodeId": "S02",
                      "freshness": 95.9,
                      "verified": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(second).getString("action")).isEqualTo("WAIT");
    }

    @Test
    void claimsDynamicFreshnessTaskTemplateWhenCurrentNodeIsEligible() {
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(5);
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
                  "matchId": "m-l6-dynamic-task",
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
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(5);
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
                  "matchId": "m-l6-task-detour",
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
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(5);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-delivered",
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
    void unverifiedPlayerAtTerminalReturnsToGateInsteadOfClaimingTerminalOpportunity() {
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(5);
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
                  "matchId": "m-l6-s15-risk-gate",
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
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(5);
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
                  "matchId": "m-l6-pregate-rush",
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
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(5);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-gate-window-break-order",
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
        L6ChampionPlannerAgent agent = new L6ChampionPlannerAgent(5);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject first = json(agent.onInquire(json("""
                {
                  "matchId": "m-l6-stagger-gate",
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
                  "matchId": "m-l6-stagger-gate",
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
