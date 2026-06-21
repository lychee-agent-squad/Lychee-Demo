package com.huawei.game.demo.official.tier.l3.world;

public final class TaskState {
    private final String taskId;
    private final String nodeId;
    private final int score;
    private final boolean active;
    private final boolean completed;
    private final boolean failed;
    private final int expireRound;
    private final int processRound;
    private final String processType;

    private TaskState(Builder builder) {
        this.taskId = builder.taskId;
        this.nodeId = builder.nodeId == null ? "" : builder.nodeId;
        this.score = builder.score;
        this.active = builder.active;
        this.completed = builder.completed;
        this.failed = builder.failed;
        this.expireRound = builder.expireRound;
        this.processRound = builder.processRound;
        this.processType = builder.processType == null ? "" : builder.processType;
    }

    public static Builder builder(String taskId) {
        return new Builder(taskId);
    }

    public String taskId() {
        return taskId;
    }

    public String nodeId() {
        return nodeId;
    }

    public int score() {
        return score;
    }

    public boolean active() {
        return active;
    }

    public boolean completed() {
        return completed;
    }

    public boolean failed() {
        return failed;
    }

    public int expireRound() {
        return expireRound;
    }

    public int processRound() {
        return processRound;
    }

    public String processType() {
        return processType;
    }

    public boolean isLowRiskAt(String currentNodeId, int round) {
        if (!active || completed || failed || !nodeId.equals(currentNodeId)) {
            return false;
        }
        if (expireRound > 0 && round + Math.max(1, processRound) > expireRound) {
            return false;
        }
        return switch (processType) {
            case "CLAIM_TASK", "STATION_PROCESS", "PASS_NODE", "CLEAR_OBSTACLE", "PERMIT_PROCESS" -> true;
            default -> false;
        };
    }

    public static final class Builder {
        private final String taskId;
        private String nodeId;
        private int score;
        private boolean active;
        private boolean completed;
        private boolean failed;
        private int expireRound;
        private int processRound;
        private String processType;

        private Builder(String taskId) {
            this.taskId = taskId;
        }

        public Builder nodeId(String value) {
            this.nodeId = value;
            return this;
        }

        public Builder score(int value) {
            this.score = value;
            return this;
        }

        public Builder active(boolean value) {
            this.active = value;
            return this;
        }

        public Builder completed(boolean value) {
            this.completed = value;
            return this;
        }

        public Builder failed(boolean value) {
            this.failed = value;
            return this;
        }

        public Builder expireRound(int value) {
            this.expireRound = value;
            return this;
        }

        public Builder processRound(int value) {
            this.processRound = value;
            return this;
        }

        public Builder processType(String value) {
            this.processType = value;
            return this;
        }

        public TaskState build() {
            return new TaskState(this);
        }
    }
}
