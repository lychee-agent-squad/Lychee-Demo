package com.huawei.game.demo.official.l2.protocol;

public final class RoleActionCommand {
    private final String action;
    private final String targetNodeId;
    private final String resourceType;
    private final String taskId;

    private RoleActionCommand(String action, String targetNodeId, String resourceType, String taskId) {
        this.action = action;
        this.targetNodeId = targetNodeId;
        this.resourceType = resourceType;
        this.taskId = taskId;
    }

    public static RoleActionCommand waitAction() {
        return new RoleActionCommand("WAIT", null, null, null);
    }

    public static RoleActionCommand moveTo(String targetNodeId) {
        return new RoleActionCommand("MOVE", targetNodeId, null, null);
    }

    public static RoleActionCommand clearObstacle(String targetNodeId) {
        return new RoleActionCommand("CLEAR", targetNodeId, null, null);
    }

    public static RoleActionCommand process(String targetNodeId) {
        return new RoleActionCommand("PROCESS", targetNodeId, null, null);
    }

    public static RoleActionCommand verifyGate(String targetNodeId) {
        return new RoleActionCommand("VERIFY_GATE", targetNodeId, null, null);
    }

    public static RoleActionCommand deliver() {
        return new RoleActionCommand("DELIVER", null, null, null);
    }

    public static RoleActionCommand claimResource(String targetNodeId, String resourceType) {
        return new RoleActionCommand("CLAIM_RESOURCE", targetNodeId, resourceType, null);
    }

    public static RoleActionCommand useResource(String resourceType) {
        return new RoleActionCommand("USE_RESOURCE", null, resourceType, null);
    }

    public static RoleActionCommand claimTask(String taskId) {
        return new RoleActionCommand("CLAIM_TASK", null, null, taskId);
    }

    public String getAction() {
        return action;
    }

    public String getTargetNodeId() {
        return targetNodeId;
    }

    public String getResourceType() {
        return resourceType;
    }

    public String getTaskId() {
        return taskId;
    }
}
