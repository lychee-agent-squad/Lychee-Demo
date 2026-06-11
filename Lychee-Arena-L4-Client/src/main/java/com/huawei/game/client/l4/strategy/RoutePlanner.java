package com.huawei.game.client.l4.strategy;

import com.huawei.game.client.l4.config.L4StrategyConfig;
import com.huawei.game.client.l4.model.GameSnapshot;
import com.huawei.game.client.l4.model.PlayerState;

import java.util.List;

class RoutePlanner {
    private final TaskPlanner taskPlanner;

    RoutePlanner(TaskPlanner taskPlanner) {
        this.taskPlanner = taskPlanner;
    }

    String chooseTarget(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                        WindowObjectiveMemory windowMemory) {
        if (self.isVerified()) {
            return config.terminalNodeId;
        }
        String taskTarget = taskPlanner.bestDetourTarget(snapshot, self, config, windowMemory);
        return taskTarget == null ? config.gateNodeId : taskTarget;
    }

    String nextHop(GameSnapshot snapshot, String fromNodeId, String targetNodeId) {
        List<String> path = snapshot.path(fromNodeId, targetNodeId, true, true);
        if (path.size() > 1) {
            return path.get(1);
        }
        path = snapshot.path(fromNodeId, targetNodeId, true, false);
        if (path.size() > 1) {
            return path.get(1);
        }
        path = snapshot.path(fromNodeId, targetNodeId, false, false);
        if (path.size() > 1) {
            return path.get(1);
        }
        return null;
    }
}
