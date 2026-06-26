package com.huawei.game.demo.official.l1.protocol;

public final class RoleActionCommand {
    private final String action;
    private final String targetNodeId;

    private RoleActionCommand(String action, String targetNodeId) {
        this.action = action;
        this.targetNodeId = targetNodeId;
    }

    public static RoleActionCommand waitAction() {
        return new RoleActionCommand("WAIT", null);
    }

    public static RoleActionCommand moveTo(String targetNodeId) {
        return new RoleActionCommand("MOVE", targetNodeId);
    }

    public static RoleActionCommand clearObstacle(String targetNodeId) {
        return new RoleActionCommand("CLEAR", targetNodeId);
    }

    public static RoleActionCommand process(String targetNodeId) {
        return new RoleActionCommand("PROCESS", targetNodeId);
    }

    public static RoleActionCommand verifyGate(String targetNodeId) {
        return new RoleActionCommand("VERIFY_GATE", targetNodeId);
    }

    public static RoleActionCommand deliver() {
        return new RoleActionCommand("DELIVER", null);
    }

    public String getAction() {
        return action;
    }

    public String getTargetNodeId() {
        return targetNodeId;
    }
}
