package com.huawei.game.demo.official.tier.l4.world;

import java.util.Map;
import java.util.Optional;

public final class NodeState {
    private final String nodeId;
    private final String nodeType;
    private final String processType;
    private final boolean terminal;
    private final boolean start;
    private final boolean hasObstacle;
    private final GuardState guard;
    private final int processRound;
    private final Map<String, Integer> resourceStock;

    private NodeState(Builder builder) {
        this.nodeId = builder.nodeId;
        this.nodeType = builder.nodeType == null ? "" : builder.nodeType;
        this.processType = builder.processType == null ? "" : builder.processType;
        this.terminal = builder.terminal;
        this.start = builder.start;
        this.hasObstacle = builder.hasObstacle;
        this.guard = builder.guard == null ? GuardState.none() : builder.guard;
        this.processRound = builder.processRound;
        this.resourceStock = builder.resourceStock == null ? Map.of() : Map.copyOf(builder.resourceStock);
    }

    public static Builder builder(String nodeId) {
        return new Builder(nodeId);
    }

    public String nodeId() {
        return nodeId;
    }

    public String nodeType() {
        return nodeType;
    }

    public String processType() {
        return processType;
    }

    public boolean terminal() {
        return terminal;
    }

    public boolean start() {
        return start;
    }

    public boolean hasObstacle() {
        return hasObstacle;
    }

    public GuardState guard() {
        return guard;
    }

    public int processRound() {
        return processRound;
    }

    public boolean requiresProcess() {
        return processRound > 0;
    }

    public boolean isGateCandidate() {
        return containsIgnoreCase(nodeType, "GATE")
                || containsIgnoreCase(nodeType, "VERIFY")
                || containsIgnoreCase(processType, "GATE")
                || containsIgnoreCase(processType, "VERIFY");
    }

    public boolean isDestinationCandidate() {
        return terminal
                || containsIgnoreCase(nodeType, "TERMINAL")
                || containsIgnoreCase(nodeType, "FINISH")
                || containsIgnoreCase(nodeType, "DESTINATION");
    }

    public Map<String, Integer> resourceStock() {
        return resourceStock;
    }

    public Optional<String> bestResourceType() {
        return bestResourceTypeAtLeast(1);
    }

    public Optional<String> bestResourceTypeAtLeast(int minimumValue) {
        String bestType = null;
        int bestValue = 0;
        for (Map.Entry<String, Integer> entry : resourceStock.entrySet()) {
            if (entry.getValue() == null || entry.getValue() <= 0) {
                continue;
            }
            int value = resourceValue(entry.getKey());
            if (value < minimumValue) {
                continue;
            }
            if (value > bestValue) {
                bestType = entry.getKey();
                bestValue = value;
            }
        }
        return bestType == null ? Optional.empty() : Optional.of(bestType);
    }

    public boolean hasEnemyGuard(String camp) {
        return guard.isEnemyOf(camp);
    }

    private static int resourceValue(String resourceType) {
        return switch (resourceType) {
            case "FAST_HORSE" -> 100;
            case "ICE_BOX" -> 90;
            case "SHORT_HORSE" -> 80;
            case "PASS_TOKEN", "OFFICIAL_PERMIT" -> 45;
            case "INTEL" -> 20;
            case "BOAT_RIGHT" -> 10;
            default -> 0;
        };
    }

    private static boolean containsIgnoreCase(String value, String token) {
        return value != null && value.toUpperCase(java.util.Locale.ROOT).contains(token);
    }

    public static final class Builder {
        private final String nodeId;
        private String nodeType;
        private String processType;
        private boolean terminal;
        private boolean start;
        private boolean hasObstacle;
        private GuardState guard;
        private int processRound;
        private Map<String, Integer> resourceStock;

        private Builder(String nodeId) {
            this.nodeId = nodeId;
        }

        public Builder nodeType(String value) {
            this.nodeType = value;
            return this;
        }

        public Builder processType(String value) {
            this.processType = value;
            return this;
        }

        public Builder terminal(boolean value) {
            this.terminal = value;
            return this;
        }

        public Builder start(boolean value) {
            this.start = value;
            return this;
        }

        public Builder hasObstacle(boolean value) {
            this.hasObstacle = value;
            return this;
        }

        public Builder guard(GuardState value) {
            this.guard = value;
            return this;
        }

        public Builder processRound(int value) {
            this.processRound = value;
            return this;
        }

        public Builder resourceStock(Map<String, Integer> value) {
            this.resourceStock = value;
            return this;
        }

        public NodeState build() {
            return new NodeState(this);
        }
    }
}
