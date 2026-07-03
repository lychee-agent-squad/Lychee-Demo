package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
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
        int percent = weatherAdjustedRoutePercent(snapshot, edge.getRouteType(),
                config.routeTypeCostPercent.getOrDefault(edge.getRouteType(), 100), config);
        int cost = Math.max(1, distance * Math.max(1, percent) / 100);
        if (!nextNodeId.equals(targetNodeId) && snapshot.isObstacle(nextNodeId)) {
            cost += Math.max(0, config.obstacleRoutePenalty);
        }
        if (!nextNodeId.equals(targetNodeId) && snapshot.hasActiveEnemyGuard(nextNodeId)) {
            cost += Math.max(0, config.enemyGuardRoutePenalty);
        }
        return cost;
    }

    private int weatherAdjustedRoutePercent(GameSnapshot snapshot, String routeType, int basePercent,
                                            L5StrategyConfig config) {
        int penaltyPercent = weatherRoutePenaltyPercent(snapshot, routeType, config);
        if (penaltyPercent <= 0) {
            return basePercent;
        }
        return Math.max(1, basePercent + basePercent * penaltyPercent / 100);
    }

    private int weatherRoutePenaltyPercent(GameSnapshot snapshot, String routeType, L5StrategyConfig config) {
        if (routeType == null || routeType.trim().isEmpty()) {
            return 0;
        }
        String normalizedRouteType = routeType.trim().toUpperCase();
        int penalty = 0;
        for (JSONObject weather : snapshot.getActiveWeather()) {
            penalty = Math.max(penalty, routePenaltyFromWeather(weather, normalizedRouteType, config, true));
        }
        for (JSONObject weather : snapshot.getForecastWeather()) {
            if (weatherStartsSoon(snapshot, weather, config.weatherForecastLookaheadRounds)) {
                penalty = Math.max(penalty, routePenaltyFromWeather(weather, normalizedRouteType, config, false));
            }
        }
        for (JSONObject weather : snapshot.getWeatherSchedule()) {
            if (weatherActiveOrStartsSoon(snapshot, weather, config.weatherForecastLookaheadRounds)) {
                penalty = Math.max(penalty, routePenaltyFromWeather(weather, normalizedRouteType, config, false));
            }
        }
        return penalty;
    }

    private int routePenaltyFromWeather(JSONObject weather, String routeType,
                                        L5StrategyConfig config, boolean active) {
        if (weather == null) {
            return 0;
        }
        JSONObject multiplier = weather.getJSONObject("routeCostMultiplier");
        if (multiplier != null && multiplier.getDoubleValue(routeType) > 1.0D) {
            return (int) Math.round((multiplier.getDoubleValue(routeType) - 1.0D) * 100.0D);
        }
        String type = upper(weather.getString("type"));
        String region = upper(weather.getString("region"));
        if ("WATER".equals(routeType)
                && ("HEAVY_RAIN".equals(type) || "WATER".equals(region))) {
            return Math.max(active ? 110 : 0, config.heavyRainWaterRoutePenaltyPercent);
        }
        if ("MOUNTAIN".equals(routeType)
                && ("MOUNTAIN_FOG".equals(type) || "MOUNTAIN".equals(region))) {
            return Math.max(active ? 35 : 0, config.mountainFogRoutePenaltyPercent);
        }
        if ("HOT".equals(type) || "HOT".equals(region)) {
            return hotFreshnessRiskPenalty(routeType, active);
        }
        return 0;
    }

    private int hotFreshnessRiskPenalty(String routeType, boolean active) {
        if ("BRANCH".equals(routeType)) {
            return active ? 60 : 28;
        }
        if ("MOUNTAIN".equals(routeType)) {
            return active ? 45 : 20;
        }
        if ("WATER".equals(routeType)) {
            return active ? 35 : 16;
        }
        if ("ROAD".equals(routeType)) {
            return active ? 12 : 6;
        }
        return active ? 20 : 8;
    }

    private boolean weatherStartsSoon(GameSnapshot snapshot, JSONObject weather, int lookaheadRounds) {
        int startRound = weather == null ? 0 : weather.getIntValue("startRound");
        return startRound > snapshot.getRound()
                && startRound - snapshot.getRound() <= Math.max(0, lookaheadRounds);
    }

    private boolean weatherActiveOrStartsSoon(GameSnapshot snapshot, JSONObject weather, int lookaheadRounds) {
        if (weather == null) {
            return false;
        }
        int startRound = weather.getIntValue("startRound");
        int durationRound = weather.getIntValue("durationRound");
        if (startRound <= 0) {
            return false;
        }
        if (durationRound <= 0) {
            durationRound = Math.max(1, weather.getIntValue("remainRound"));
        }
        int round = snapshot.getRound();
        if (round >= startRound && round < startRound + durationRound) {
            return true;
        }
        return startRound > round && startRound - round <= Math.max(0, lookaheadRounds);
    }

    private String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase();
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

