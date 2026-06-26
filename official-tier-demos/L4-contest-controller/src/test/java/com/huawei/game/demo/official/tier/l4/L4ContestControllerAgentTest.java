package com.huawei.game.demo.official.tier.l4;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.tier.l4.strategy.L4StrategyConfig;
import org.junit.jupiter.api.Test;

class L4ContestControllerAgentTest {
    @Test
    void convertsServerJsonIntoGuardDecisionEnvelope() {
        L4ContestControllerAgent agent = new L4ContestControllerAgent(1, L4StrategyConfig.defaultConfig());
        agent.onStart(JSON.parseObject("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S01", "toNode": "S10", "distance": 10, "bidirectional": true},
                      {"fromNode": "S10", "toNode": "S11", "distance": 10, "bidirectional": true},
                      {"fromNode": "S11", "toNode": "S14", "distance": 10, "bidirectional": true},
                      {"fromNode": "S14", "toNode": "S15", "distance": 10, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = JSON.parseObject(agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "m-agent",
                  "round": 12,
                  "players": [
                    {
                      "playerId": 1,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S10",
                      "goodFruit": 3,
                      "badFruit": 1
                    },
                    {
                      "playerId": 2,
                      "camp": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S01"
                    }
                  ],
                  "nodes": []
                }
                """)));

        JSONObject data = root.getJSONObject("msg_data");
        JSONObject action = data.getJSONArray("actions").getJSONObject(0);

        assertThat(root.getString("msg_name")).isEqualTo("action");
        assertThat(data.getString("matchId")).isEqualTo("m-agent");
        assertThat(data.getIntValue("playerId")).isEqualTo(1);
        assertThat(action.getString("action")).isEqualTo("SET_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
    }

    @Test
    void submitsWaitWhenSelfStateIsMissing() {
        L4ContestControllerAgent agent = new L4ContestControllerAgent(99, L4StrategyConfig.defaultConfig());
        agent.onStart(JSON.parseObject("{\"map\":{\"edges\":[]}}"));

        JSONObject root = JSON.parseObject(agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "m-missing",
                  "round": 1,
                  "players": [
                    {"playerId": 2, "camp": "BLUE", "state": "IDLE", "currentNodeId": "S01"}
                  ]
                }
                """)));

        JSONObject action = root.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        assertThat(action.getString("action")).isEqualTo("WAIT");
    }

    @Test
    void remembersProcessCompleteEventBeforeLeavingMandatoryStation() {
        L4ContestControllerAgent agent = new L4ContestControllerAgent(1, L4StrategyConfig.defaultConfig());
        agent.onStart(JSON.parseObject("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S11", "toNode": "S12", "distance": 10, "bidirectional": true},
                      {"fromNode": "S12", "toNode": "S14", "distance": 10, "bidirectional": true},
                      {"fromNode": "S14", "toNode": "S15", "distance": 10, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = JSON.parseObject(agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "m-process",
                  "round": 40,
                  "players": [
                    {
                      "playerId": 1,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S11",
                      "goodFruit": 4,
                      "badFruit": 1
                    }
                  ],
                  "nodes": [
                    {"nodeId": "S11", "processRound": 5}
                  ]
                }
                """)));
        assertThat(firstAction(root).getString("action")).isEqualTo("PROCESS");

        JSONObject afterProcess = JSON.parseObject(agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "m-process",
                  "round": 46,
                  "players": [
                    {
                      "playerId": 1,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S11",
                      "goodFruit": 4,
                      "badFruit": 1
                    }
                  ],
                  "nodes": [
                    {"nodeId": "S11", "processRound": 5}
                  ],
                  "events": [
                    {
                      "type": "PROCESS_COMPLETE",
                      "payload": {"playerId": 1, "targetNodeId": "S11"}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(afterProcess).getString("action")).isEqualTo("MOVE");
        assertThat(firstAction(afterProcess).getString("targetNodeId")).isEqualTo("S12");
    }

    @Test
    void remembersProcessRequiredRejectionAndProcessesCurrentNode() {
        L4ContestControllerAgent agent = new L4ContestControllerAgent(1, L4StrategyConfig.defaultConfig());
        agent.onStart(JSON.parseObject("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S02", "toNode": "S04", "distance": 20, "bidirectional": true},
                      {"fromNode": "S04", "toNode": "S14", "distance": 20, "bidirectional": true},
                      {"fromNode": "S14", "toNode": "S15", "distance": 10, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = JSON.parseObject(agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "m-process-required",
                  "round": 200,
                  "targetGateNodeId": "S14",
                  "destinationNodeId": "S15",
                  "players": [
                    {
                      "playerId": 1,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "goodFruit": 5,
                      "badFruit": 1
                    }
                  ],
                  "nodes": [],
                  "events": [
                    {
                      "type": "ACTION_REJECTED",
                      "payload": {"playerId": 1, "errorCode": "PROCESS_REQUIRED"}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("PROCESS");
        assertThat(firstAction(root).getString("targetNodeId")).isEqualTo("S02");
    }

    @Test
    void remembersProcessRequiredActionResultAndProcessesCurrentNode() {
        L4ContestControllerAgent agent = new L4ContestControllerAgent(1, L4StrategyConfig.defaultConfig());
        agent.onStart(JSON.parseObject("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S02", "toNode": "S04", "distance": 20, "bidirectional": true},
                      {"fromNode": "S04", "toNode": "S14", "distance": 20, "bidirectional": true},
                      {"fromNode": "S14", "toNode": "S15", "distance": 10, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = JSON.parseObject(agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "m-process-required-result",
                  "round": 200,
                  "targetGateNodeId": "S14",
                  "destinationNodeId": "S15",
                  "players": [
                    {
                      "playerId": 1,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "goodFruit": 5,
                      "badFruit": 1
                    }
                  ],
                  "nodes": [],
                  "actionResults": [
                    {"playerId": 1, "errorCode": "PROCESS_REQUIRED"}
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("PROCESS");
        assertThat(firstAction(root).getString("targetNodeId")).isEqualTo("S02");
    }

    @Test
    void parsesNodeResourceStockAndClaimsHighValueCurrentResource() {
        L4ContestControllerAgent agent = new L4ContestControllerAgent(1, L4StrategyConfig.defaultConfig());
        agent.onStart(defaultStartMap());

        JSONObject root = JSON.parseObject(agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "m-resource",
                  "round": 18,
                  "players": [
                    {
                      "playerId": 1,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S10",
                      "goodFruit": 5,
                      "badFruit": 1
                    }
                  ],
                  "nodes": [
                    {
                      "nodeId": "S10",
                      "resourceStock": {"FAST_HORSE": 1}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("CLAIM_RESOURCE");
        assertThat(firstAction(root).getString("targetNodeId")).isEqualTo("S10");
        assertThat(firstAction(root).getString("resourceType")).isEqualTo("FAST_HORSE");
    }

    @Test
    void doesNotTrustReportedResourceInventoryBeforeOwnClaimIsObserved() {
        L4ContestControllerAgent agent = new L4ContestControllerAgent(1, L4StrategyConfig.defaultConfig());
        agent.onStart(defaultStartMap());

        JSONObject root = JSON.parseObject(agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "m-use-resource",
                  "round": 18,
                  "players": [
                    {
                      "playerId": 1,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S01",
                      "goodFruit": 5,
                      "badFruit": 1,
                      "resources": {"FAST_HORSE": 1}
                    }
                  ],
                  "nodes": []
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("MOVE");
        assertThat(firstAction(root).getString("targetNodeId")).isEqualTo("S10");
    }

    @Test
    void remembersOwnResourceClaimEventAndUsesHorse() {
        L4ContestControllerAgent agent = new L4ContestControllerAgent(1, L4StrategyConfig.defaultConfig());
        agent.onStart(defaultStartMap());

        JSONObject root = JSON.parseObject(agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "m-use-resource",
                  "round": 19,
                  "players": [
                    {
                      "playerId": 1,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S01",
                      "goodFruit": 5,
                      "badFruit": 1
                    }
                  ],
                  "nodes": [],
                  "events": [
                    {
                      "type": "RESOURCE_CLAIM",
                      "payload": {"playerId": 1, "resourceType": "FAST_HORSE"}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("USE_RESOURCE");
        assertThat(firstAction(root).getString("resourceType")).isEqualTo("FAST_HORSE");
    }

    @Test
    void remembersMoveBlockedByGuardRejectionAndBreaksTheLastMoveTarget() {
        L4ContestControllerAgent agent = new L4ContestControllerAgent(1, L4StrategyConfig.defaultConfig());
        agent.onStart(defaultStartMap());

        JSONObject first = JSON.parseObject(agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "m-guard-reject",
                  "round": 360,
                  "players": [
                    {
                      "playerId": 1,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S10",
                      "goodFruit": 5,
                      "badFruit": 1
                    }
                  ],
                  "nodes": [
                    {"nodeId": "S10"},
                    {"nodeId": "S11"},
                    {"nodeId": "S14"},
                    {"nodeId": "S15"}
                  ]
                }
                """)));
        assertThat(firstAction(first).getString("action")).isEqualTo("MOVE");
        assertThat(firstAction(first).getString("targetNodeId")).isEqualTo("S11");

        JSONObject afterRejectedMove = JSON.parseObject(agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "m-guard-reject",
                  "round": 361,
                  "players": [
                    {
                      "playerId": 1,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S10",
                      "goodFruit": 5,
                      "badFruit": 1
                    }
                  ],
                  "nodes": [
                    {"nodeId": "S10"},
                    {"nodeId": "S11"},
                    {"nodeId": "S14"},
                    {"nodeId": "S15"}
                  ],
                  "events": [
                    {
                      "type": "ACTION_REJECTED",
                      "payload": {"playerId": 1, "errorCode": "MOVE_BLOCKED_BY_GUARD"}
                    }
                  ]
                }
                """)));

        assertThat(firstAction(afterRejectedMove).getString("action")).isEqualTo("BREAK_GUARD");
        assertThat(firstAction(afterRejectedMove).getString("targetNodeId")).isEqualTo("S11");
    }

    @Test
    void parsesTasksAndClaimsLowRiskCurrentTask() {
        L4ContestControllerAgent agent = new L4ContestControllerAgent(1, L4StrategyConfig.defaultConfig());
        agent.onStart(defaultStartMap());

        JSONObject root = JSON.parseObject(agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "m-task",
                  "round": 18,
                  "players": [
                    {
                      "playerId": 1,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S10",
                      "goodFruit": 5,
                      "badFruit": 1
                    }
                  ],
                  "nodes": [],
                  "tasks": [
                    {
                      "taskId": "task-1",
                      "nodeId": "S10",
                      "score": 50,
                      "active": true,
                      "expireRound": 80,
                      "processRound": 1,
                      "processType": "PASS_NODE"
                    }
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("CLAIM_TASK");
        assertThat(firstAction(root).getString("taskId")).isEqualTo("task-1");
    }

    @Test
    void infersGateAndDestinationFromNodeMetadataWhenMapNodeIdsChange() {
        L4ContestControllerAgent agent = new L4ContestControllerAgent(1, L4StrategyConfig.defaultConfig());
        agent.onStart(JSON.parseObject("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "START_A", "toNode": "CROSS_A", "distance": 10, "bidirectional": true},
                      {"fromNode": "CROSS_A", "toNode": "GATE_A", "distance": 10, "bidirectional": true},
                      {"fromNode": "GATE_A", "toNode": "FINISH_A", "distance": 10, "bidirectional": true}
                    ]
                  }
                }
                """));

        JSONObject root = JSON.parseObject(agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "m-dynamic-map",
                  "round": 20,
                  "players": [
                    {
                      "playerId": 1,
                      "camp": "RED",
                      "state": "IDLE",
                      "currentNodeId": "GATE_A",
                      "goodFruit": 3
                    }
                  ],
                  "nodes": [
                    {"nodeId": "GATE_A", "nodeType": "GATE"},
                    {"nodeId": "FINISH_A", "terminal": true}
                  ]
                }
                """)));

        assertThat(firstAction(root).getString("action")).isEqualTo("VERIFY_GATE");
        assertThat(firstAction(root).getString("targetNodeId")).isEqualTo("GATE_A");
    }

    private static JSONObject firstAction(JSONObject root) {
        return root.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
    }

    private static JSONObject defaultStartMap() {
        return JSON.parseObject("""
                {
                  "map": {
                    "edges": [
                      {"fromNode": "S01", "toNode": "S10", "distance": 10, "bidirectional": true},
                      {"fromNode": "S10", "toNode": "S11", "distance": 10, "bidirectional": true},
                      {"fromNode": "S11", "toNode": "S14", "distance": 10, "bidirectional": true},
                      {"fromNode": "S14", "toNode": "S15", "distance": 10, "bidirectional": true}
                    ]
                  }
                }
                """);
    }
}
