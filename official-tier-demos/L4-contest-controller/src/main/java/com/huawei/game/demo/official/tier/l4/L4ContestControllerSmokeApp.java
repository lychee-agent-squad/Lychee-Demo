package com.huawei.game.demo.official.tier.l4;

import com.alibaba.fastjson.JSON;
import com.huawei.game.demo.official.tier.l4.strategy.L4StrategyConfig;

public final class L4ContestControllerSmokeApp {
    private L4ContestControllerSmokeApp() {
    }

    public static void main(String[] args) {
        L4StrategyConfig config = L4StrategyConfig.fromArgs(args, System.getenv());
        L4ContestControllerAgent agent = new L4ContestControllerAgent(1, config);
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

        String action = agent.onInquire(JSON.parseObject("""
                {
                  "matchId": "smoke-l4",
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
                """));
        System.out.println(action);
    }
}
