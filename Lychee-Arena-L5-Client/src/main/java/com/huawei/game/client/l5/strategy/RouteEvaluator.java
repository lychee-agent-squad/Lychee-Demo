package com.huawei.game.client.l5.strategy;

import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.GameSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

class RouteEvaluator {
    private static final int UNREACHABLE = Integer.MAX_VALUE / 4;

    List<String> weightedPath(GameSnapshot snapshot, String fromNodeId, String targetNodeId,
                              boolean avoidObstacles, boolean avoidEnemyGuards, L5StrategyConfig config) {
        if (fromNodeId == null || targetNodeId == null) {
            return Collections.emptyList();
        }
        if (fromNodeId.equals(targetNodeId)) {
            return Collections.singletonList(fromNodeId);
        }

        Map<String, Integer> distance = new HashMap<>();
        Map<String, String> previous = new HashMap<>();
        Set<String> settled = new HashSet<>();
        PriorityQueue<NodeCost> queue = new PriorityQueue<>((left, right) -> Integer.compare(left.cost, right.cost));
        distance.put(fromNodeId, 0);
        queue.add(new NodeCost(fromNodeId, 0));

        while (!queue.isEmpty()) {
            NodeCost current = queue.remove();
            if (!settled.add(current.nodeId)) {
                continue;
            }
            if (current.nodeId.equals(targetNodeId)) {
                return unwindPath(fromNodeId, targetNodeId, previous);
            }
            for (GameSnapshot.EdgeInfo edge : snapshot.edgesFrom(current.nodeId)) {
                String next = edge.getToNodeId();
                if (avoidObstacles && !next.equals(targetNodeId) && snapshot.isObstacle(next)) {
                    continue;
                }
                if (avoidEnemyGuards && !next.equals(targetNodeId) && snapshot.hasActiveEnemyGuard(next)) {
                    continue;
                }
                int nextCost = current.cost + edgeCost(snapshot, edge, next, targetNodeId, config);
                if (nextCost < distance.getOrDefault(next, UNREACHABLE)) {
                    distance.put(next, nextCost);
                    previous.put(next, current.nodeId);
                    queue.add(new NodeCost(next, nextCost));
                }
            }
        }
        return Collections.emptyList();
    }

    int weightedCost(GameSnapshot snapshot, String fromNodeId, String targetNodeId,
                     boolean avoidObstacles, boolean avoidEnemyGuards, L5StrategyConfig config) {
        List<String> path = weightedPath(snapshot, fromNodeId, targetNodeId, avoidObstacles, avoidEnemyGuards, config);
        if (path.isEmpty()) {
            return UNREACHABLE;
        }
        return pathCost(snapshot, path, config);
    }

    int pathCost(GameSnapshot snapshot, List<String> path, L5StrategyConfig config) {
        if (path == null || path.size() <= 1) {
            return 0;
        }
        int cost = 0;
        for (int i = 0; i < path.size() - 1; i++) {
            GameSnapshot.EdgeInfo edge = edgeBetween(snapshot, path.get(i), path.get(i + 1));
            if (edge == null) {
                return UNREACHABLE;
            }
            cost += edgeCost(snapshot, edge, path.get(i + 1), path.get(path.size() - 1), config);
        }
        return cost;
    }

    private int edgeCost(GameSnapshot snapshot, GameSnapshot.EdgeInfo edge, String nextNodeId,
                         String targetNodeId, L5StrategyConfig config) {
        int distance = Math.max(1, edge.getDistance());
        int percent = config.routeTypeCostPercent.getOrDefault(edge.getRouteType(), 100);
        int cost = Math.max(1, distance * Math.max(1, percent) / 100);
        if (!nextNodeId.equals(targetNodeId) && snapshot.isObstacle(nextNodeId)) {
            cost += Math.max(0, config.obstacleRoutePenalty);
        }
        if (!nextNodeId.equals(targetNodeId) && snapshot.hasActiveEnemyGuard(nextNodeId)) {
            cost += Math.max(0, config.enemyGuardRoutePenalty);
        }
        return cost;
    }

    private GameSnapshot.EdgeInfo edgeBetween(GameSnapshot snapshot, String fromNodeId, String toNodeId) {
        for (GameSnapshot.EdgeInfo edge : snapshot.edgesFrom(fromNodeId)) {
            if (toNodeId.equals(edge.getToNodeId())) {
                return edge;
            }
        }
        return null;
    }

    private List<String> unwindPath(String start, String target, Map<String, String> previous) {
        List<String> path = new ArrayList<>();
        String cursor = target;
        path.add(cursor);
        while (!cursor.equals(start)) {
            cursor = previous.get(cursor);
            if (cursor == null) {
                return Collections.emptyList();
            }
            path.add(cursor);
        }
        Collections.reverse(path);
        return path;
    }

    private static class NodeCost {
        private final String nodeId;
        private final int cost;

        private NodeCost(String nodeId, int cost) {
            this.nodeId = nodeId;
            this.cost = cost;
        }
    }
}
