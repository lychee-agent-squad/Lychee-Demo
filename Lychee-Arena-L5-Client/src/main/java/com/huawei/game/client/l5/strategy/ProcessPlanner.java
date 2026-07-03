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
    private static final int PROCESS_CONFLICT_BACKOFF_ROUNDS = 6;

    private final Set<String> submittedProcesses = new HashSet<>();
    private final Map<String, Integer> completedProcessRounds = new HashMap<>();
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
        rememberCompletedProcess(snapshot, self, processKey, processType);
        forgetCompletedProcessAfterFreshNodeEntry(snapshot, self, processKey);
        boolean processRequired = hasFreshProcessRequiredRejection(snapshot, self, processKey);
        if (!processRequired && completedProcessRounds.containsKey(processKey)) {
            processConflictBackoffUntilRound.remove(processKey);
            return null;
        }
        rememberSilentProcessStartFailure(snapshot, self, processKey);
        rememberProcessConflict(snapshot, self, processKey);
        if (opponentProcessingSameNode(snapshot, self)) {
            return ActionCommand.waitAction();
        }
        if (opponentWaitingAtSameProcessNode(snapshot, self) && !isOwnProcessRetrySlot(snapshot, self, processKey)) {
            return ActionCommand.waitAction();
        }
        if (isProcessConflictBackoffActive(snapshot, processKey)) {
            if (!isOwnProcessRetrySlot(snapshot, self, processKey)) {
                return ActionCommand.waitAction();
            }
            submittedProcesses.add(processKey);
            return processAction(snapshot, self, config, processType, processKey);
        }
        if (processRequired) {
            completedProcessRounds.remove(processKey);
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

    boolean hasSubmittedOrCompletedProcess(String nodeId, String processType) {
        if (nodeId == null || processType == null || processType.trim().isEmpty()) {
            return false;
        }
        String processKey = nodeId + ":" + processType;
        return submittedProcesses.contains(processKey) || completedProcessRounds.containsKey(processKey);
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

    private boolean opponentWaitingAtSameProcessNode(GameSnapshot snapshot, PlayerState self) {
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null || !self.getCurrentNodeId().equals(opponent.getCurrentNodeId())) {
            return false;
        }
        String opponentState = opponent.getState();
        return opponentState == null
                || "IDLE".equals(opponentState)
                || "WAITING".equals(opponentState)
                || "RESTING".equals(opponentState);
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

    private boolean isOwnProcessRetrySlot(GameSnapshot snapshot, PlayerState self, String processKey) {
        int ownSlot = retrySlot(snapshot, processKey, self.getPlayerId());
        PlayerState opponent = snapshot.getOpponent();
        if (opponent != null
                && opponent.getPlayerId() != self.getPlayerId()
                && self.getCurrentNodeId().equals(opponent.getCurrentNodeId())
                && ownSlot == retrySlot(snapshot, processKey, opponent.getPlayerId())) {
            int baseSlot = Math.floorMod(stableHash(snapshot.getMatchId() + ":" + processKey), 3);
            long ownRank = unsignedHash(snapshot.getMatchId() + ":" + processKey + ":" + self.getPlayerId());
            long opponentRank = unsignedHash(snapshot.getMatchId() + ":" + processKey + ":" + opponent.getPlayerId());
            ownSlot = Math.floorMod(baseSlot + (Long.compareUnsigned(ownRank, opponentRank) <= 0 ? 0 : 1), 3);
        }
        return Math.floorMod(snapshot.getRound(), 3) == ownSlot;
    }

    private int retrySlot(GameSnapshot snapshot, String processKey, int playerId) {
        return Math.floorMod(stableHash(snapshot.getMatchId() + ":" + processKey + ":" + playerId), 3);
    }

    private long unsignedHash(String value) {
        return Integer.toUnsignedLong(stableHash(value));
    }

    private int stableHash(String value) {
        int hash = 17;
        if (value == null) {
            return hash;
        }
        for (int i = 0; i < value.length(); i++) {
            hash = 31 * hash + value.charAt(i);
        }
        return hash;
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

    private void rememberCompletedProcess(GameSnapshot snapshot, PlayerState self, String processKey, String processType) {
        for (JSONObject event : snapshot.getEvents()) {
            if (event == null || !"PROCESS_COMPLETE".equals(event.getString("type"))) {
                continue;
            }
            JSONObject payload = event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != self.getPlayerId()) {
                continue;
            }
            if (!self.getCurrentNodeId().equals(payload.getString("targetNodeId"))) {
                continue;
            }
            String completedType = payload.getString("processType");
            if (completedType != null && !completedType.equals(processType)) {
                continue;
            }
            completedProcessRounds.put(processKey, snapshot.getRound());
            processConflictBackoffUntilRound.remove(processKey);
        }
    }

    private void forgetCompletedProcessAfterFreshNodeEntry(GameSnapshot snapshot, PlayerState self, String processKey) {
        Integer completedRound = completedProcessRounds.get(processKey);
        if (completedRound == null) {
            return;
        }
        for (JSONObject event : snapshot.getEvents()) {
            if (event == null || !"NODE_ENTER".equals(event.getString("type"))) {
                continue;
            }
            JSONObject payload = event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != self.getPlayerId()) {
                continue;
            }
            if (!self.getCurrentNodeId().equals(payload.getString("nodeId"))) {
                continue;
            }
            int eventRound = event.containsKey("round") ? event.getIntValue("round") : snapshot.getRound();
            if (eventRound <= completedRound) {
                continue;
            }
            completedProcessRounds.remove(processKey);
            submittedProcesses.remove(processKey);
            processConflictBackoffUntilRound.remove(processKey);
            return;
        }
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

    private boolean hasFreshProcessRequiredRejection(GameSnapshot snapshot, PlayerState self, String processKey) {
        int completedRound = completedProcessRounds.getOrDefault(processKey, -1);
        for (JSONObject result : snapshot.getActionResults()) {
            if (result == null) {
                continue;
            }
            int playerId = result.getIntValue("playerId");
            if (playerId > 0 && playerId != self.getPlayerId()) {
                continue;
            }
            if ("PROCESS_REQUIRED".equals(result.getString("errorCode"))) {
                return result.getIntValue("round") > completedRound;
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

