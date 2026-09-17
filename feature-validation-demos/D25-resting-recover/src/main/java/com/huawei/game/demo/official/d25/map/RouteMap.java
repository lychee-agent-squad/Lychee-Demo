package com.huawei.game.demo.official.d25.map;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * 自研多路线地图：带路型/天气权重的最短路（Dijkstra）。
 * 受罚路线类型（暴雨→WATER、山雾→MOUNTAIN）成本翻倍，有替代路线时自动避开。
 */
public final class RouteMap {
    private static final int PENALTY_MULTIPLIER = 3;
    /** 路型时间倍率（来自服务端 routeCost）：按"时间"找最短路，而非生距离——否则会选到又短又慢的山路。 */
    private static final Map<String, Double> ROUTE_COST = Map.of(
            "ROAD", 1.35, "OFFICIAL_ROAD", 1.35, "PALACE_ROAD", 1.35,
            "WATER", 1.2, "BRANCH", 1.6, "MOUNTAIN", 1.87);
    private static final double DEFAULT_COST = 1.4;
    private final Map<String, List<Edge>> adjacency = new HashMap<>();

    public static RouteMap fromStart(JSONObject start) {
        RouteMap map = new RouteMap();
        if (start != null) {
            map.addEdges(start.getJSONArray("edges"));
        }
        return map;
    }

    public void addEdges(JSONArray edges) {
        if (edges == null) {
            return;
        }
        for (int i = 0; i < edges.size(); i++) {
            JSONObject e = edges.getJSONObject(i);
            if (e == null) {
                continue;
            }
            String from = e.getString("fromNodeId");
            String to = e.getString("toNodeId");
            if (from == null || to == null) {
                continue;
            }
            int distance = Math.max(1, e.getIntValue("distance"));
            String routeType = e.getString("routeType");
            boolean bidirectional = !e.containsKey("bidirectional") || e.getBooleanValue("bidirectional");
            link(from, to, distance, routeType);
            if (bidirectional) {
                link(to, from, distance, routeType);
            }
        }
    }

    /** 下一跳（朝 target 的最短路第一步）。 */
    public Optional<String> nextHop(String from, String to, Set<String> penalizedRouteTypes) {
        return search(from, to, penalizedRouteTypes, null)
                .map(r -> r.path.size() > 1 ? r.path.get(1) : r.path.get(0));
    }

    /** 下一跳，但绕开 avoid 集合里的节点（用于绕开敌方设卡）；绕不开返回空。 */
    public Optional<String> nextHopAvoiding(String from, String to, Set<String> penalizedRouteTypes,
                                            Set<String> avoid) {
        return search(from, to, penalizedRouteTypes, avoid)
                .map(r -> r.path.size() > 1 ? r.path.get(1) : r.path.get(0));
    }

    /** from→to 的加权最短距离。 */
    public OptionalInt distance(String from, String to, Set<String> penalizedRouteTypes) {
        Optional<Result> r = search(from, to, penalizedRouteTypes, null);
        return r.map(value -> OptionalInt.of(value.cost)).orElseGet(OptionalInt::empty);
    }

    public boolean reachable(String from, String to, Set<String> penalizedRouteTypes) {
        return search(from, to, penalizedRouteTypes, null).isPresent();
    }

    private void link(String from, String to, int distance, String routeType) {
        List<Edge> list = adjacency.computeIfAbsent(from, k -> new ArrayList<>());
        for (Edge existing : list) {
            if (existing.to.equals(to)) {
                return;
            }
        }
        list.add(new Edge(to, distance, routeType));
    }

    private Optional<Result> search(String from, String to, Set<String> penalized, Set<String> avoid) {
        if (from == null || to == null) {
            return Optional.empty();
        }
        if (from.equals(to)) {
            return Optional.of(new Result(List.of(from), 0));
        }
        Map<String, Integer> dist = new HashMap<>();
        Map<String, String> prev = new HashMap<>();
        PriorityQueue<QueueNode> pq = new PriorityQueue<>(Comparator.comparingInt(q -> q.cost));
        dist.put(from, 0);
        pq.add(new QueueNode(from, 0));
        while (!pq.isEmpty()) {
            QueueNode top = pq.poll();
            String u = top.node;
            if (top.cost > dist.getOrDefault(u, Integer.MAX_VALUE)) {
                continue;
            }
            if (u.equals(to)) {
                break;
            }
            for (Edge e : adjacency.getOrDefault(u, List.of())) {
                if (avoid != null && avoid.contains(e.to) && !e.to.equals(to)) {
                    continue;
                }
                int weight = (int) Math.round(e.distance * ROUTE_COST.getOrDefault(e.routeType, DEFAULT_COST));
                if (penalized != null && penalized.contains(e.routeType)) {
                    weight *= PENALTY_MULTIPLIER;
                }
                int nd = top.cost + weight;
                if (nd < dist.getOrDefault(e.to, Integer.MAX_VALUE)) {
                    dist.put(e.to, nd);
                    prev.put(e.to, u);
                    pq.add(new QueueNode(e.to, nd));
                }
            }
        }
        if (!dist.containsKey(to)) {
            return Optional.empty();
        }
        LinkedList<String> path = new LinkedList<>();
        for (String cur = to; cur != null; cur = prev.get(cur)) {
            path.addFirst(cur);
        }
        return Optional.of(new Result(path, dist.get(to)));
    }

    private static final class QueueNode {
        private final String node;
        private final int cost;

        private QueueNode(String node, int cost) {
            this.node = node;
            this.cost = cost;
        }
    }

    private static final class Edge {
        private final String to;
        private final int distance;
        private final String routeType;

        private Edge(String to, int distance, String routeType) {
            this.to = to;
            this.distance = distance;
            this.routeType = routeType;
        }
    }

    private static final class Result {
        private final List<String> path;
        private final int cost;

        private Result(List<String> path, int cost) {
            this.path = path;
            this.cost = cost;
        }
    }
}
