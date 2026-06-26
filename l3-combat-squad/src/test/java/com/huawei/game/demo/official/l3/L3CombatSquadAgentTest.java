package com.huawei.game.demo.official.l3;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class L3CombatSquadAgentTest {
    @Test
    void setsGuardAtKeyNodeWhenResourcesAllow() {
        L3CombatSquadAgent agent = new L3CombatSquadAgent(3);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-guard",
                  "round": 61,
                  "nodes": [
                    {"nodeId": "S11"}
                  ],
                  "players": [
                    {
                      "playerId": 3,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S11",
                      "freshness": 92.0,
                      "verified": false,
                      "goodFruit": 3,
                      "badFruit": 1,
                      "guardActionPoint": 4,
                      "resources": {}
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("SET_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S11");
        assertThat(action.getIntValue("extraGoodFruit")).isGreaterThanOrEqualTo(1);
    }

    @Test
    void breaksEnemyGuardOnNextHopBeforeMovingIntoIt() {
        L3CombatSquadAgent agent = new L3CombatSquadAgent(3);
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
                  "matchId": "m-break",
                  "round": 62,
                  "nodes": [
                    {
                      "nodeId": "S11",
                      "guard": {"active": true, "ownerTeamId": "BLUE", "defense": 4}
                    }
                  ],
                  "players": [
                    {
                      "playerId": 3,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S10",
                      "freshness": 90.0,
                      "verified": false,
                      "goodFruit": 1,
                      "badFruit": 1,
                      "guardActionPoint": 3,
                      "resources": {}
                    }
                  ]
                }
                """)));

        JSONObject action = firstAction(root);
        assertThat(action.getString("action")).isEqualTo("BREAK_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S11");
        assertThat(action.getIntValue("goodFruit")).isEqualTo(1);
        assertThat(action.getIntValue("badFruit")).isEqualTo(1);
    }

    @Test
    void processesCurrentConfiguredStationBeforeLeavingIt() {
        L3CombatSquadAgent agent = new L3CombatSquadAgent(3);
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
                  "matchId": "m-l3-process-station",
                  "round": 65,
                  "nodes": [
                    {"nodeId": "S02", "processType": "TRANSFER", "processRound": 4}
                  ],
                  "players": [
                    {
                      "playerId": 3,
                      "camp": "RED",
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
        L3CombatSquadAgent agent = new L3CombatSquadAgent(30);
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
                  "matchId": "m-l3-process-yield",
                  "round": 66,
                  "nodes": [
                    {"nodeId": "S02", "processType": "TRANSFER", "processRound": 4}
                  ],
                  "players": [
                    {
                      "playerId": 10,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "freshness": 90.0,
                      "verified": false,
                      "resources": {}
                    },
                    {
                      "playerId": 30,
                      "camp": "RED",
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
    void dispatchesSquadClearForFutureObstacleWhileMainActionKeepsMoving() {
        L3CombatSquadAgent agent = new L3CombatSquadAgent(3);
        agent.onStart(json("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S01", "toNode": "S02", "distance": 10, "bidirectional": true},
                      {"fromNode": "S02", "toNode": "S11", "distance": 10, "bidirectional": true},
                      {"fromNode": "S11", "toNode": "S14", "distance": 10, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-squad-clear",
                  "round": 63,
                  "nodes": [
                    {"nodeId": "S11", "hasObstacle": true}
                  ],
                  "players": [
                    {
                      "playerId": 3,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S01",
                      "freshness": 90.0,
                      "verified": false,
                      "squadAvailable": 8,
                      "resources": {}
                    }
                  ]
                }
                """)));

        JSONArray actions = actions(root);
        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("MOVE");
        assertThat(actions.getJSONObject(0).getString("targetNodeId")).isEqualTo("S02");
        assertThat(findAction(actions, "SQUAD_CLEAR").getString("targetNodeId")).isEqualTo("S11");
    }

    @Test
    void playsWindowCardWithContestIdAndAffordableCard() {
        L3CombatSquadAgent agent = new L3CombatSquadAgent(3);
        agent.onStart(json("{\"map\":{\"edges\":[]}}"));

        JSONObject root = json(agent.onInquire(json("""
                {
                  "matchId": "m-window",
                  "round": 64,
                  "activeContests": [
                    {
                      "contestId": "C001",
                      "redPlayerId": 3,
                      "bluePlayerId": 4,
                      "deadlineRound": 64,
                      "roundIndex": 1,
                      "totalRounds": 3,
                      "resolved": false
                    }
                  ],
                  "players": [
                    {
                      "playerId": 3,
                      "camp": "RED",
                      "state": "CONTESTING",
                      "currentNodeId": "S10",
                      "freshness": 88.0,
                      "goodFruit": 1,
                      "guardActionPoint": 1,
                      "resources": {"PASS_TOKEN": 1}
                    }
                  ]
                }
                """)));

        JSONObject card = findAction(actions(root), "WINDOW_CARD");
        assertThat(card.getString("contestId")).isEqualTo("C001");
        assertThat(card.getString("card")).isEqualTo("YAN_DIE");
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
        throw new AssertionError("missing action " + actionType + " in " + actions);
    }
}
