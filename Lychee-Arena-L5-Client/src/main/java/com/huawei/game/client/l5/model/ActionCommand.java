package com.huawei.game.client.l5.model;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ActionCommand {
    private final String action;
    private String targetNodeId;
    private String resourceType;
    private String taskId;
    private String rushTactic;
    private String contestId;
    private String card;
    private int extraGoodFruit;
    private int goodFruit;
    private int badFruit;
    private final List<ActionCommand> supplementalActions = new ArrayList<>();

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

    public static ActionCommand rushSpeed() {
        return new ActionCommand("RUSH_SPEED");
    }

    public static ActionCommand rushProtect() {
        return new ActionCommand("RUSH_PROTECT");
    }

    public static ActionCommand useResource(String resourceType) {
        ActionCommand command = new ActionCommand("USE_RESOURCE");
        command.resourceType = resourceType;
        return command;
    }

    public static ActionCommand useResource(String resourceType, String targetNodeId) {
        ActionCommand command = useResource(resourceType);
        command.targetNodeId = targetNodeId;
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

    public static ActionCommand process(String targetNodeId) {
        ActionCommand command = new ActionCommand("PROCESS");
        command.targetNodeId = targetNodeId;
        return command;
    }

    public static ActionCommand dock(String targetNodeId) {
        ActionCommand command = new ActionCommand("dock");
        command.targetNodeId = targetNodeId;
        return command;
    }

    public static ActionCommand setGuard(String targetNodeId, int extraGoodFruit) {
        ActionCommand command = new ActionCommand("SET_GUARD");
        command.targetNodeId = targetNodeId;
        command.extraGoodFruit = clamp(extraGoodFruit, 0, 2);
        return command;
    }

    public static ActionCommand breakGuard(String targetNodeId, int goodFruit, int badFruit) {
        ActionCommand command = new ActionCommand("BREAK_GUARD");
        command.targetNodeId = targetNodeId;
        command.goodFruit = clamp(goodFruit, 0, 2);
        command.badFruit = clamp(badFruit, 0, 2);
        return command;
    }

    public static ActionCommand forcedPass(String targetNodeId) {
        ActionCommand command = new ActionCommand("FORCED_PASS");
        command.targetNodeId = targetNodeId;
        return command;
    }

    public static ActionCommand windowCard(String contestId, String card) {
        ActionCommand command = new ActionCommand("WINDOW_CARD");
        command.contestId = contestId;
        command.card = card;
        return command;
    }

    public static ActionCommand squadScout(String targetNodeId) {
        return squadAction("SQUAD_SCOUT", targetNodeId);
    }

    public static ActionCommand squadClear(String targetNodeId) {
        return squadAction("SQUAD_CLEAR", targetNodeId);
    }

    public static ActionCommand squadReinforce(String targetNodeId) {
        return squadAction("SQUAD_REINFORCE", targetNodeId);
    }

    public static ActionCommand squadWeaken(String targetNodeId) {
        return squadAction("SQUAD_WEAKEN", targetNodeId);
    }

    private static ActionCommand squadAction(String action, String targetNodeId) {
        ActionCommand command = new ActionCommand(action);
        command.targetNodeId = targetNodeId;
        return command;
    }

    public ActionCommand withRushTactic(String rushTactic) {
        this.rushTactic = rushTactic;
        return this;
    }

    public ActionCommand withSupplemental(ActionCommand command) {
        if (command != null) {
            supplementalActions.add(command);
        }
        return this;
    }

    public JSONObject toGameActions(String matchId, int playerId, int round) {
        JSONObject gameActions = new JSONObject(true);
        gameActions.put("matchId", matchId);
        gameActions.put("playerId", playerId);
        gameActions.put("round", round);
        JSONArray actions = new JSONArray();
        actions.add(toRoleAction());
        for (ActionCommand supplementalAction : supplementalActions) {
            actions.add(supplementalAction.toRoleAction());
        }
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
        putIfNotBlank(roleAction, "contestId", contestId);
        putIfNotBlank(roleAction, "card", card);
        if (extraGoodFruit > 0 || "SET_GUARD".equals(action)) {
            roleAction.put("extraGoodFruit", extraGoodFruit);
        }
        if (goodFruit > 0 || "BREAK_GUARD".equals(action)) {
            roleAction.put("goodFruit", goodFruit);
        }
        if (badFruit > 0 || "BREAK_GUARD".equals(action)) {
            roleAction.put("badFruit", badFruit);
        }
        return roleAction;
    }

    private void putIfNotBlank(JSONObject object, String key, String value) {
        if (value != null && !value.trim().isEmpty()) {
            object.put(key, value);
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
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

    public String getContestId() {
        return contestId;
    }

    public String getCard() {
        return card;
    }

    public int getExtraGoodFruit() {
        return extraGoodFruit;
    }

    public int getGoodFruit() {
        return goodFruit;
    }

    public int getBadFruit() {
        return badFruit;
    }

    public List<ActionCommand> getSupplementalActions() {
        return Collections.unmodifiableList(supplementalActions);
    }
}
