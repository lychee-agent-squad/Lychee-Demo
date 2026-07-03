package com.huawei.game.client.l5.strategy;

import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

import java.util.List;

class RoutePlanner {
    private final RouteEvaluator routeEvaluator = new RouteEvaluator();
    private final ObjectivePlanner objectivePlanner = new ObjectivePlanner(routeEvaluator);

    RoutePlanner(TaskPlanner taskPlanner) {
    }

    String chooseTarget(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                        WindowObjectiveMemory windowMemory) {
        return objectivePlanner.chooseTarget(snapshot, self, config, windowMemory);
    }

    String chooseScoreTaskTarget(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                 WindowObjectiveMemory windowMemory) {
        return objectivePlanner.chooseScoreTaskTarget(snapshot, self, config, windowMemory);
    }

    String nextHop(GameSnapshot snapshot, String fromNodeId, String targetNodeId) {
        L5StrategyConfig config = L5StrategyConfig.defaults();
        return nextHop(snapshot, fromNodeId, targetNodeId, config);
    }

    String nextHop(GameSnapshot snapshot, String fromNodeId, String targetNodeId, L5StrategyConfig config) {
        List<String> path = routeEvaluator.weightedPath(snapshot, fromNodeId, targetNodeId, true, true, config);
        if (path.size() > 1) {
            return path.get(1);
        }
        path = routeEvaluator.weightedPath(snapshot, fromNodeId, targetNodeId, true, false, config);
        if (path.size() > 1) {
            return path.get(1);
        }
        path = routeEvaluator.weightedPath(snapshot, fromNodeId, targetNodeId, false, false, config);
        if (path.size() > 1) {
            return path.get(1);
        }
        return null;
    }
}

