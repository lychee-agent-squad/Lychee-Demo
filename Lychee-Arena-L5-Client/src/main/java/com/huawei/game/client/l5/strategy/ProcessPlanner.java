package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

class ProcessPlanner {
    private static final int PROCESS_CONFLICT_BACKOFF_ROUNDS = 18;

    private final Set<String> submittedProcesses = new HashSet<>();
    private final Map<String, Integer> processConflictBackoffUntilRound = new HashMap<>();
    private String lastSubmittedProcessKey;
    private String lastSubmittedProcessNodeId;
    private int lastSubmittedProcessRound = -1;

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        JSONObject node = snapshot.node(self.getCurrentNodeId());
        if (node == null) {
            return null;
        }
        String processType = node.getString("processType");
        if (processType == null || processType.trim().isEmpty()) {
            return null;
        }
        if ("VERIFY".equals(processType)) {
            return null;
        }
        String processKey = self.getCurrentNodeId() + ":" + processType;
        rememberSilentProcessStartFailure(snapshot, self, processKey);
        rememberProcessConflict(snapshot, self, processKey);
        if (opponentProcessingSameNode(snapshot, self)) {
            return ActionCommand.waitAction();
        }
        if (isProcessConflictBackoffActive(snapshot, processKey)) {
            if (!isOwnProcessRetrySlot(snapshot, self)) {
                return ActionCommand.waitAction();
            }
            submittedProcesses.add(processKey);
            return processAction(snapshot, self, config, processType, processKey);
        }
        if (hasProcessRequiredRejection(snapshot, self)) {
            submittedProcesses.add(processKey);
            return processAction(snapshot, self, config, processType, processKey);
        }
        if (submittedProcesses.contains(processKey)) {
            String windowTaskKey = activeWindowTaskProcessKey(snapshot, self, processType);
            if (windowTaskKey == null || submittedProcesses.contains(windowTaskKey)) {
                return null;
            }
            submittedProcesses.add(windowTaskKey);
        } else {
            submittedProcesses.add(processKey);
        }
        return processAction(snapshot, self, config, processType, processKey);
    }

    private void rememberSilentProcessStartFailure(GameSnapshot snapshot, PlayerState self, String processKey) {
        if (!processKey.equals(lastSubmittedProcessKey)
                || !self.getCurrentNodeId().equals(lastSubmittedProcessNodeId)
                || snapshot.getRound() <= lastSubmittedProcessRound
                || snapshot.getRound() > lastSubmittedProcessRound + 2
                || hasProcessCompleteEvent(snapshot, self)) {
            return;
        }
        processConflictBackoffUntilRound.put(processKey, snapshot.getRound() + PROCESS_CONFLICT_BACKOFF_ROUNDS);
    }

    private void rememberProcessConflict(GameSnapshot snapshot, PlayerState self, String processKey) {
        for (JSONObject result : snapshot.getActionResults()) {
            if (result == null) {
                continue;
            }
            int playerId = result.getIntValue("playerId");
            if (playerId > 0 && playerId != self.getPlayerId()) {
                continue;
            }
            if (!"OBJECT_BUSY".equals(result.getString("errorCode"))) {
                continue;
            }
            String objectKey = result.getString("objectKey");
            String ownerProcessType = result.getString("ownerProcessType");
            if (objectKey == null || !objectKey.equals("PROCESS:" + processKey)) {
                continue;
            }
            if (ownerProcessType == null || "ROUND_CONFLICT".equals(ownerProcessType)) {
                processConflictBackoffUntilRound.put(processKey, snapshot.getRound() + PROCESS_CONFLICT_BACKOFF_ROUNDS);
            }
        }
    }

    private boolean opponentProcessingSameNode(GameSnapshot snapshot, PlayerState self) {
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null || !self.getCurrentNodeId().equals(opponent.getCurrentNodeId())) {
            return false;
        }
        return "PROCESSING".equals(opponent.getState()) || "VERIFYING".equals(opponent.getState());
    }

    private boolean isProcessConflictBackoffActive(GameSnapshot snapshot, String processKey) {
        Integer backoffUntilRound = processConflictBackoffUntilRound.get(processKey);
        if (backoffUntilRound == null) {
            return false;
        }
        if (snapshot.getRound() > backoffUntilRound) {
            processConflictBackoffUntilRound.remove(processKey);
            return false;
        }
        return true;
    }

    private boolean isOwnProcessRetrySlot(GameSnapshot snapshot, PlayerState self) {
        return Math.floorMod(snapshot.getRound(), 3) == Math.floorMod(self.getPlayerId() + 1, 3);
    }

    private boolean hasProcessCompleteEvent(GameSnapshot snapshot, PlayerState self) {
        for (JSONObject event : snapshot.getEvents()) {
            if (event == null || !"PROCESS_COMPLETE".equals(event.getString("type"))) {
                continue;
            }
            JSONObject payload = event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") == self.getPlayerId()) {
                return true;
            }
        }
        return false;
    }

    private ActionCommand processAction(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                                        String processType, String processKey) {
        ActionCommand action = null;
        if ("BOARD".equals(processType)) {
            action = ActionCommand.dock(self.getCurrentNodeId());
        } else if (config.dockProcessTypes.contains(processType) || config.normalProcessTypes.contains(processType)) {
            action = ActionCommand.process(self.getCurrentNodeId());
        }
        if (action != null) {
            lastSubmittedProcessKey = processKey;
            lastSubmittedProcessNodeId = self.getCurrentNodeId();
            lastSubmittedProcessRound = snapshot.getRound();
        }
        return action;
    }

    private boolean hasProcessRequiredRejection(GameSnapshot snapshot, PlayerState self) {
        for (JSONObject result : snapshot.getActionResults()) {
            if (result == null) {
                continue;
            }
            int playerId = result.getIntValue("playerId");
            if (playerId > 0 && playerId != self.getPlayerId()) {
                continue;
            }
            if ("PROCESS_REQUIRED".equals(result.getString("errorCode"))) {
                return true;
            }
        }
        return false;
    }

    private String activeWindowTaskProcessKey(GameSnapshot snapshot, PlayerState self, String processType) {
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || !self.getCurrentNodeId().equals(task.getString("nodeId"))
                    || !task.getBooleanValue("active")
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")) {
                continue;
            }
            String taskProcessType = task.getString("processType");
            if (taskProcessType != null && taskProcessType.startsWith("WIN_")) {
                return "WINDOW_TASK:" + self.getCurrentNodeId() + ":" + processType + ":" + task.getString("taskId");
            }
        }
        return null;
    }
}
