package com.huawei.game.demo.official.tier.l2.map;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.PriorityQueue;
import java.util.Set;

public final class MapGraph {
    private final Map<String, List<Edge>> adjacency = new HashMap<>();

    public void addBidirectionalEdge(String fromNodeId, String toNodeId, int distance) {
        addDirectedEdge(fromNodeId, toNodeId, distance);
        addDirectedEdge(toNodeId, fromNodeId, distance);
    }

    public void addDirectedEdge(String fromNodeId, String toNodeId, int distance) {
        adjacency.computeIfAbsent(fromNodeId, ignored -> new ArrayList<>())
                .add(new Edge(toNodeId, distance));
        adjacency.computeIfAbsent(toNodeId, ignored -> new ArrayList<>());
    }

    public Optional<String> nextHop(String fromNodeId, String targetNodeId, Map<String, Integer> nodePenalties) {
        List<String> path = shortestPath(fromNodeId, targetNodeId, nodePenalties);
        if (path.size() < 2) {
            return Optional.empty();
        }
        return Optional.of(path.get(1));
    }

    public OptionalInt distance(String fromNodeId, String targetNodeId, Map<String, Integer> nodePenalties) {
        if (fromNodeId == null || targetNodeId == null) {
            return OptionalInt.empty();
        }
        if (fromNodeId.equals(targetNodeId)) {
            return OptionalInt.of(0);
        }

        Map<String, Integer> distance = new HashMap<>();
        Set<String> settled = new HashSet<>();
        PriorityQueue<NodeDistance> queue = new PriorityQueue<>();
        distance.put(fromNodeId, 0);
        queue.add(new NodeDistance(fromNodeId, 0));

        while (!queue.isEmpty()) {
            NodeDistance current = queue.poll();
            if (!settled.add(current.nodeId())) {
                continue;
            }
            if (targetNodeId.equals(current.nodeId())) {
                return OptionalInt.of(current.distance());
            }
            for (Edge edge : adjacency.getOrDefault(current.nodeId(), List.of())) {
                int penalty = nodePenalties.getOrDefault(edge.toNodeId(), 0);
                int candidate = current.distance() + edge.distance() + penalty;
                int known = distance.getOrDefault(edge.toNodeId(), Integer.MAX_VALUE);
                if (candidate < known) {
                    distance.put(edge.toNodeId(), candidate);
                    queue.add(new NodeDistance(edge.toNodeId(), candidate));
                }
            }
        }

        return OptionalInt.empty();
    }

    public List<String> shortestPath(String fromNodeId, String targetNodeId, Map<String, Integer> nodePenalties) {
        if (fromNodeId == null || targetNodeId == null) {
            return List.of();
        }
        if (fromNodeId.equals(targetNodeId)) {
            return List.of(fromNodeId);
        }

        Map<String, Integer> distance = new HashMap<>();
        Map<String, String> previous = new HashMap<>();
        Set<String> settled = new HashSet<>();
        PriorityQueue<NodeDistance> queue = new PriorityQueue<>();
        distance.put(fromNodeId, 0);
        queue.add(new NodeDistance(fromNodeId, 0));

        while (!queue.isEmpty()) {
            NodeDistance current = queue.poll();
            if (!settled.add(current.nodeId())) {
                continue;
            }
            if (targetNodeId.equals(current.nodeId())) {
                break;
            }
            for (Edge edge : adjacency.getOrDefault(current.nodeId(), List.of())) {
                int penalty = nodePenalties.getOrDefault(edge.toNodeId(), 0);
                int candidate = current.distance() + edge.distance() + penalty;
                int known = distance.getOrDefault(edge.toNodeId(), Integer.MAX_VALUE);
                if (candidate < known) {
                    distance.put(edge.toNodeId(), candidate);
                    previous.put(edge.toNodeId(), current.nodeId());
                    queue.add(new NodeDistance(edge.toNodeId(), candidate));
                }
            }
        }

        if (!distance.containsKey(targetNodeId)) {
            return List.of();
        }
        List<String> reversed = new ArrayList<>();
        String cursor = targetNodeId;
        while (cursor != null) {
            reversed.add(cursor);
            cursor = previous.get(cursor);
        }
        Collections.reverse(reversed);
        if (!fromNodeId.equals(reversed.get(0))) {
            return List.of();
        }
        return reversed;
    }

    private record Edge(String toNodeId, int distance) {
    }

    private record NodeDistance(String nodeId, int distance) implements Comparable<NodeDistance> {
        @Override
        public int compareTo(NodeDistance other) {
            int distanceCompare = Integer.compare(distance, other.distance);
            if (distanceCompare != 0) {
                return distanceCompare;
            }
            return nodeId.compareTo(other.nodeId);
        }
    }
}
