package com.huawei.game.demo.official.l4;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class L4CompetitivePlannerAgentTest {
    @Test
    void plannerChoosesHighValueResourceRouteWhenExpectedValueWins() {
        L4CompetitivePlannerAgent agent = new L4CompetitivePlannerAgent(4);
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
                  "matchId": "m-plan-resource",
                  "round": 81,
                  "nodes": [
                    {"nodeId": "S07", "resourceStock": {"FAST_HORSE": 1}}
                  ],
                  "players": [
                    {
                      "playerId": 4,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S01",
                      "freshness": 94.0,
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
    void usesRushSpeedWhenRushPhaseAndDeliveryClockIsTight() {
        L4CompetitivePlannerAgent agent = new L4CompetitivePlannerAgent(4);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S14", "toNode": "S15", "distance": 30, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-rush-speed",
                  "round": 185,
                  "phase": "RUSH",
                  "players": [
                    {
                      "playerId": 4,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S14",
                      "freshness": 83.0,
                      "verified": true,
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
    void bindsBreakOrderWhenBreakingGuardDuringRush() {
        L4CompetitivePlannerAgent agent = new L4CompetitivePlannerAgent(4);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S10", "toNode": "S11", "distance": 10, "bidirectional": true},
                      {"fromNode": "S11", "toNode": "S14", "distance": 10, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-break-order",
                  "round": 186,
                  "phase": "RUSH",
                  "nodes": [
                    {
                      "nodeId": "S11",
                      "guard": {"active": true, "ownerTeamId": "RED", "defense": 6}
                    }
                  ],
                  "players": [
                    {
                      "playerId": 4,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S10",
                      "freshness": 78.0,
                      "verified": false,
                      "goodFruit": 3,
                      "badFruit": 1,
                      "rushTacticUsedCount": 0,
                      "resources": {}
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("BREAK_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S11");
        assertThat(action.getString("rushTactic")).isEqualTo("BREAK_ORDER");
    }

    @Test
    void fallsBackToStableDeliveryWhenPlannerHasNoBetterOption() {
        L4CompetitivePlannerAgent agent = new L4CompetitivePlannerAgent(4);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-deliver",
                  "round": 90,
                  "players": [
                    {
                      "playerId": 4,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S15",
                      "verified": true,
                      "delivered": false,
                      "resources": {}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("DELIVER");
    }

    @Test
    void processesCurrentConfiguredStationBeforeLeavingIt() {
        L4CompetitivePlannerAgent agent = new L4CompetitivePlannerAgent(4);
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
                  "matchId": "m-l4-process-station",
                  "round": 91,
                  "nodes": [
                    {"nodeId": "S02", "processType": "TRANSFER", "processRound": 4}
                  ],
                  "players": [
                    {
                      "playerId": 4,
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
        L4CompetitivePlannerAgent agent = new L4CompetitivePlannerAgent(40);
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
                  "matchId": "m-l4-process-yield",
                  "round": 92,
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
                      "playerId": 40,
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
    void skipsRecentlyDrawnResourceInsteadOfReopeningMirrorContest() {
        L4CompetitivePlannerAgent agent = new L4CompetitivePlannerAgent(4);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S04", "toNode": "S07", "distance": 8, "bidirectional": true},
                      {"fromNode": "S07", "toNode": "S14", "distance": 8, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-window-draw-skip",
                  "round": 75,
                  "messages": [
                    {
                      "type": "WINDOW_CONTEST_DRAW",
                      "payload": {
                        "contestType": "RESOURCE",
                        "targetNodeId": "S04",
                        "resourceType": "SHORT_HORSE"
                      }
                    }
                  ],
                  "nodes": [
                    {"nodeId": "S04", "resourceStock": {"SHORT_HORSE": 1}},
                    {"nodeId": "S07", "resourceStock": {}}
                  ],
                  "players": [
                    {
                      "playerId": 4,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S04",
                      "freshness": 94.0,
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
    void abstainsUncounterableLowValueResourceWindowToAvoidMirrorDeadlock() {
        L4CompetitivePlannerAgent agent = new L4CompetitivePlannerAgent(4);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-window-abstain",
                  "round": 72,
                  "activeContests": [
                    {
                      "contestId": "C_S04",
                      "contestType": "RESOURCE",
                      "targetNodeId": "S04",
                      "resourceType": "SHORT_HORSE",
                      "redPlayerId": 3,
                      "bluePlayerId": 4,
                      "deadlineRound": 72,
                      "roundIndex": 1,
                      "totalRounds": 3,
                      "resolved": false
                    }
                  ],
                  "players": [
                    {
                      "playerId": 4,
                      "camp": "BLUE",
                      "state": "CONTESTING",
                      "currentNodeId": "S04",
                      "freshness": 91.0,
                      "goodFruit": 1,
                      "guardActionPoint": 1,
                      "resources": {}
                    }
                  ]
                }
                """)));

        assertThat(findAction(actions(root), "WINDOW_CARD")).isNull();
    }

    private static JSONObject json(String text) {
        return JSON.parseObject(text);
    }

    private static JSONArray actions(JSONObject root) {
        return root.getJSONObject("msg_data").getJSONArray("actions");
    }

    private static JSONObject firstAction(JSONObject root) {
        return actions(root).getJSONObject(0);
    }

    private static JSONObject findAction(JSONArray actions, String actionType) {
        for (int i = 0; i < actions.size(); i++) {
            JSONObject action = actions.getJSONObject(i);
            if (actionType.equals(action.getString("action"))) {
                return action;
            }
        }
        return null;
    }
}
