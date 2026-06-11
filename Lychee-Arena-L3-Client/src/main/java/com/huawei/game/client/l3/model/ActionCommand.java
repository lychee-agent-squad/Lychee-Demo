package com.huawei.game.client.l3.model;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

public class ActionCommand {
    private final String action;
    private String targetNodeId;
    private String resourceType;
    private String taskId;
    private String rushTactic;

    private ActionCommand(String action) {
        this.action = action;
    }

    public static ActionCommand waitAction() {
        return new ActionCommand("WAIT");
    }

    public static ActionCommand move(String targetNodeId) {
        ActionCommand command = new ActionCommand("MOVE");
        command.targetNodeId = targetNodeId;
        return command;
    }

    public static ActionCommand verifyGate(String targetNodeId) {
        ActionCommand command = new ActionCommand("VERIFY_GATE");
        command.targetNodeId = targetNodeId;
        return command;
    }

    public static ActionCommand deliver() {
        return new ActionCommand("DELIVER");
    }

    public static ActionCommand useResource(String resourceType) {
        ActionCommand command = new ActionCommand("USE_RESOURCE");
        command.resourceType = resourceType;
        return command;
    }

    public static ActionCommand claimResource(String targetNodeId, String resourceType) {
        ActionCommand command = new ActionCommand("CLAIM_RESOURCE");
        command.targetNodeId = targetNodeId;
        command.resourceType = resourceType;
        return command;
    }

    public static ActionCommand claimTask(String taskId) {
        ActionCommand command = new ActionCommand("CLAIM_TASK");
        command.taskId = taskId;
        return command;
    }

    public static ActionCommand clear(String targetNodeId) {
        ActionCommand command = new ActionCommand("CLEAR");
        command.targetNodeId = targetNodeId;
        return command;
    }

    public ActionCommand withRushTactic(String rushTactic) {
        this.rushTactic = rushTactic;
        return this;
    }

    public JSONObject toGameActions(String matchId, int playerId, int round) {
        JSONObject gameActions = new JSONObject(true);
        gameActions.put("matchId", matchId);
        gameActions.put("playerId", playerId);
        gameActions.put("round", round);
        JSONArray actions = new JSONArray();
        actions.add(toRoleAction());
        gameActions.put("actions", actions);
        return gameActions;
    }

    public JSONObject toRoleAction() {
        JSONObject roleAction = new JSONObject(true);
        roleAction.put("action", action);
        putIfNotBlank(roleAction, "targetNodeId", targetNodeId);
        putIfNotBlank(roleAction, "resourceType", resourceType);
        putIfNotBlank(roleAction, "taskId", taskId);
        putIfNotBlank(roleAction, "rushTactic", rushTactic);
        return roleAction;
    }

    private void putIfNotBlank(JSONObject object, String key, String value) {
        if (value != null && !value.trim().isEmpty()) {
            object.put(key, value);
        }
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

    public String getRushTactic() {
        return rushTactic;
    }
}
