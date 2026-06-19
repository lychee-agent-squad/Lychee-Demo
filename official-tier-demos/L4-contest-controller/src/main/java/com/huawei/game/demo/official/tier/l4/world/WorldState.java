package com.huawei.game.demo.official.tier.l4.world;

import com.huawei.game.demo.official.tier.l4.map.MapGraph;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class WorldState {
    private final String matchId;
    private final int round;
    private final String targetGateNodeId;
    private final String destinationNodeId;
    private final MapGraph graph;
    private final Map<String, NodeState> nodes;
    private final PlayerState self;
    private final List<PlayerState> opponents;
    private final List<TaskState> tasks;
    private final Set<String> processedProcessNodes;
    private final Set<String> processRequiredNodes;

    private WorldState(Builder builder) {
        this.matchId = builder.matchId == null ? "" : builder.matchId;
        this.round = builder.round;
        this.targetGateNodeId = builder.targetGateNodeId == null ? "S14" : builder.targetGateNodeId;
        this.destinationNodeId = builder.destinationNodeId == null ? "S15" : builder.destinationNodeId;
        this.graph = builder.graph == null ? new MapGraph() : builder.graph;
        this.nodes = builder.nodes == null ? Map.of() : Map.copyOf(builder.nodes);
        this.self = builder.self;
        this.opponents = builder.opponents == null ? List.of() : List.copyOf(builder.opponents);
        this.tasks = builder.tasks == null ? List.of() : List.copyOf(builder.tasks);
        this.processedProcessNodes = builder.processedProcessNodes == null
                ? Set.of()
                : Set.copyOf(builder.processedProcessNodes);
        this.processRequiredNodes = builder.processRequiredNodes == null
                ? Set.of()
                : Set.copyOf(builder.processRequiredNodes);
    }

    public static Builder builder() {
        return new Builder();
    }

    public String matchId() {
        return matchId;
    }

    public int round() {
        return round;
    }

    public String targetGateNodeId() {
        return targetGateNodeId;
    }

    public String destinationNodeId() {
        return destinationNodeId;
    }

    public MapGraph graph() {
        return graph;
    }

    public Map<String, NodeState> nodes() {
        return nodes;
    }

    public NodeState node(String nodeId) {
        return nodes.getOrDefault(nodeId, NodeState.builder(nodeId).build());
    }

    public PlayerState self() {
        return self;
    }

    public List<PlayerState> opponents() {
        return opponents;
    }

    public List<TaskState> tasks() {
        return tasks;
    }

    public boolean hasProcessed(String nodeId) {
        return processedProcessNodes.contains(nodeId);
    }

    public boolean requiresProcess(String nodeId) {
        return processRequiredNodes.contains(nodeId);
    }

    public static final class Builder {
        private String matchId;
        private int round;
        private String targetGateNodeId;
        private String destinationNodeId;
        private MapGraph graph;
        private Map<String, NodeState> nodes;
        private PlayerState self;
        private List<PlayerState> opponents;
        private List<TaskState> tasks;
        private Set<String> processedProcessNodes;
        private Set<String> processRequiredNodes;

        private Builder() {
        }

        public Builder matchId(String value) {
            this.matchId = value;
            return this;
        }

        public Builder round(int value) {
            this.round = value;
            return this;
        }

        public Builder targetGateNodeId(String value) {
            this.targetGateNodeId = value;
            return this;
        }

        public Builder destinationNodeId(String value) {
            this.destinationNodeId = value;
            return this;
        }

        public Builder graph(MapGraph value) {
            this.graph = value;
            return this;
        }

        public Builder nodes(Map<String, NodeState> value) {
            this.nodes = value;
            return this;
        }

        public Builder self(PlayerState value) {
            this.self = value;
            return this;
        }

        public Builder opponents(List<PlayerState> value) {
            this.opponents = value;
            return this;
        }

        public Builder tasks(List<TaskState> value) {
            this.tasks = value;
            return this;
        }

        public Builder processedProcessNodes(Set<String> value) {
            this.processedProcessNodes = value;
            return this;
        }

        public Builder processRequiredNodes(Set<String> value) {
            this.processRequiredNodes = value;
            return this;
        }

        public WorldState build() {
            return new WorldState(this);
        }
    }
}
