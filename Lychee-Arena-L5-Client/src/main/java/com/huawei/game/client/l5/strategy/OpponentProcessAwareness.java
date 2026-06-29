package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

final class OpponentProcessAwareness {
    private OpponentProcessAwareness() {
    }

    static boolean opponentProcessingTask(GameSnapshot snapshot, JSONObject task) {
        if (snapshot == null || task == null) {
            return false;
        }
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null || opponent.isDelivered() || opponent.isRetired()) {
            return false;
        }
        JSONObject process = opponent.getCurrentProcess();
        if (process == null || process.isEmpty()) {
            return false;
        }
        String processType = upper(firstNonBlank(process.getString("processType"),
                process.getString("type"), process.getString("action")));
        if (!isTaskProcess(processType)) {
            return false;
        }
        String lockedTaskId = firstNonBlank(process.getString("targetTaskId"),
                process.getString("taskId"), process.getString("objectId"));
        String taskId = task.getString("taskId");
        if (hasText(lockedTaskId) && lockedTaskId.equals(taskId)) {
            return true;
        }
        String lockedNodeId = firstNonBlank(process.getString("targetNodeId"),
                process.getString("nodeId"), process.getString("currentNodeId"));
        String taskNodeId = task.getString("nodeId");
        return hasText(lockedNodeId) && lockedNodeId.equals(taskNodeId);
    }

    private static boolean isTaskProcess(String processType) {
        return "CLAIM_TASK".equals(processType)
                || "STATION_PROCESS".equals(processType)
                || "WIN_HORSE_WINDOW".equals(processType)
                || "CLEAR_OBSTACLE_TASK".equals(processType)
                || processType.contains("TASK");
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private static String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase();
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
