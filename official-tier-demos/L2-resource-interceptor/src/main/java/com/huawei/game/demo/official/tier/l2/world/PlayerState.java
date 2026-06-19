package com.huawei.game.demo.official.tier.l2.world;

import java.util.Map;

public final class PlayerState {
    private final int playerId;
    private final String camp;
    private final String state;
    private final String currentNodeId;
    private final String nextNodeId;
    private final boolean verified;
    private final double freshness;
    private final int goodFruit;
    private final int badFruit;
    private final Map<String, Integer> resources;
    private final boolean activeMoveBuff;
    private final boolean delivered;

    private PlayerState(Builder builder) {
        this.playerId = builder.playerId;
        this.camp = builder.camp == null ? "" : builder.camp;
        this.state = builder.state == null ? "IDLE" : builder.state;
        this.currentNodeId = builder.currentNodeId;
        this.nextNodeId = builder.nextNodeId;
        this.verified = builder.verified;
        this.freshness = builder.freshness;
        this.goodFruit = builder.goodFruit;
        this.badFruit = builder.badFruit;
        this.resources = builder.resources == null ? Map.of() : Map.copyOf(builder.resources);
        this.activeMoveBuff = builder.activeMoveBuff;
        this.delivered = builder.delivered;
    }

    public static Builder builder(int playerId) {
        return new Builder(playerId);
    }

    public int playerId() {
        return playerId;
    }

    public String camp() {
        return camp;
    }

    public String state() {
        return state;
    }

    public String currentNodeId() {
        return currentNodeId;
    }

    public String nextNodeId() {
        return nextNodeId;
    }

    public boolean verified() {
        return verified;
    }

    public double freshness() {
        return freshness;
    }

    public int goodFruit() {
        return goodFruit;
    }

    public int badFruit() {
        return badFruit;
    }

    public Map<String, Integer> resources() {
        return resources;
    }

    public int resourceCount(String resourceType) {
        return resources.getOrDefault(resourceType, 0);
    }

    public boolean hasActiveMoveBuff() {
        return activeMoveBuff;
    }

    public boolean delivered() {
        return delivered;
    }

    public boolean isMoving() {
        return "MOVING".equalsIgnoreCase(state);
    }

    public boolean isBusy() {
        return !("IDLE".equalsIgnoreCase(state) || "WAITING".equalsIgnoreCase(state));
    }

    public static final class Builder {
        private final int playerId;
        private String camp;
        private String state;
        private String currentNodeId;
        private String nextNodeId;
        private boolean verified;
        private double freshness;
        private int goodFruit;
        private int badFruit;
        private Map<String, Integer> resources;
        private boolean activeMoveBuff;
        private boolean delivered;

        private Builder(int playerId) {
            this.playerId = playerId;
        }

        public Builder camp(String value) {
            this.camp = value;
            return this;
        }

        public Builder state(String value) {
            this.state = value;
            return this;
        }

        public Builder currentNodeId(String value) {
            this.currentNodeId = value;
            return this;
        }

        public Builder nextNodeId(String value) {
            this.nextNodeId = value;
            return this;
        }

        public Builder verified(boolean value) {
            this.verified = value;
            return this;
        }

        public Builder freshness(double value) {
            this.freshness = value;
            return this;
        }

        public Builder goodFruit(int value) {
            this.goodFruit = value;
            return this;
        }

        public Builder badFruit(int value) {
            this.badFruit = value;
            return this;
        }

        public Builder resources(Map<String, Integer> value) {
            this.resources = value;
            return this;
        }

        public Builder activeMoveBuff(boolean value) {
            this.activeMoveBuff = value;
            return this;
        }

        public Builder delivered(boolean value) {
            this.delivered = value;
            return this;
        }

        public PlayerState build() {
            return new PlayerState(this);
        }
    }
}
