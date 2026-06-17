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

    String nextHop(GameSnapshot snapshot, String fromNodeId, String targetNodeId, L4StrategyConfig config) {
        String preferredDeliveryHop = preferredDeliveryHop(snapshot, fromNodeId, targetNodeId, config);
        if (preferredDeliveryHop != null) {
            return preferredDeliveryHop;
        }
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

    private String preferredDeliveryHop(GameSnapshot snapshot, String fromNodeId, String targetNodeId,
                                        L4StrategyConfig config) {
        if (snapshot == null || fromNodeId == null || targetNodeId == null) {
            return null;
        }
        if (!config.gateNodeId.equals(targetNodeId) && !config.terminalNodeId.equals(targetNodeId)) {
            return null;
        }
        List<String> route = config.preferredDeliveryRoute;
        int currentIndex = route.indexOf(fromNodeId);
        if (currentIndex < 0 || currentIndex >= route.size() - 1) {
            return null;
        }
        String next = route.get(currentIndex + 1);
        return snapshot.neighbors(fromNodeId).contains(next) ? next : null;
    }
}
