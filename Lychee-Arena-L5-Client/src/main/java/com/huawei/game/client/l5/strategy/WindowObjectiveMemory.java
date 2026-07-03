package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.model.GameSnapshot;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

class WindowObjectiveMemory {
    private static final int DRAW_RETRY_LIMIT = 2;
    private final Set<String> observedEventIds = new HashSet<>();
    private final Map<String, Integer> drawCounts = new HashMap<>();
    private final Map<String, String> contestObjectKeys = new HashMap<>();
    private final Set<String> resolvedResourceKeys = new HashSet<>();
    private final Set<String> lostTaskKeys = new HashSet<>();

    void observe(GameSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        for (JSONObject event : snapshot.getEvents()) {
            if (event == null || !observedEventIds.add(eventIdentity(event))) {
                continue;
            }
            String eventType = firstText(event.getString("type"), event.getString("eventType"));
            JSONObject data = event.getJSONObject("payload");
            if (data == null) {
                data = event;
            }
            if ("WINDOW_CONTEST_START".equals(eventType)) {
                rememberContestObject(data);
                continue;
            }
            if ("WINDOW_CONTEST_END".equals(eventType)) {
                rememberResolvedResource(data);
                continue;
            }
            if ("RESOURCE_CONTEST_WIN".equals(eventType)) {
                rememberResourceContestResult(data, snapshot);
                continue;
            }
            if ("ACTION_REJECTED".equals(eventType)) {
                rememberRejectedObject(data);
                continue;
            }
            if ("TASK_CONTEST_WIN".equals(eventType)) {
                rememberLostTask(data, snapshot);
                continue;
            }
            if (!"WINDOW_CONTEST_DRAW".equals(eventType)) {
                continue;
            }
            String key = objectKey(data);
            if (key != null) {
                drawCounts.put(key, drawCounts.getOrDefault(key, 0) + 1);
            }
        }
        for (JSONObject result : snapshot.getActionResults()) {
            if (result != null && observedEventIds.add("ACTION_RESULT:" + eventIdentity(result))) {
                rememberRejectedObject(result);
            }
        }
        for (JSONObject contest : snapshot.getContests()) {
            rememberSuppressedObject(contest);
        }
    }

    int drawCount(JSONObject contest) {
        String key = objectKey(contest);
        return key == null ? 0 : drawCounts.getOrDefault(key, 0);
    }

    boolean shouldAvoidTask(String taskId) {
        String key = taskKey(taskId);
        return drawCounts.getOrDefault(key, 0) >= DRAW_RETRY_LIMIT
                || lostTaskKeys.contains(key);
    }

    boolean shouldAvoidResource(String nodeId, String resourceType) {
        String key = resourceKey(nodeId, resourceType);
        return drawCounts.getOrDefault(key, 0) >= DRAW_RETRY_LIMIT || resolvedResourceKeys.contains(key);
    }

    boolean hasResourceDrawAtNode(String nodeId) {
        if (!hasText(nodeId)) {
            return false;
        }
        String prefix = "RESOURCE:" + nodeId + ":";
        for (Map.Entry<String, Integer> entry : drawCounts.entrySet()) {
            if (entry.getValue() > 0 && entry.getKey().startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    boolean shouldAvoidSpeedResourceAtNode(String nodeId) {
        return shouldAvoidResource(nodeId, "FAST_HORSE") || shouldAvoidResource(nodeId, "SHORT_HORSE");
    }

    private void rememberContestObject(JSONObject data) {
        String contestId = data.getString("contestId");
        String key = objectKey(data);
        if (hasText(contestId) && hasText(key)) {
            contestObjectKeys.put(contestId, key);
        }
    }

    private void rememberResolvedResource(JSONObject data) {
        String key = objectKey(data);
        if (!hasText(key)) {
            key = contestObjectKeys.get(data.getString("contestId"));
        }
        if (hasText(key) && key.startsWith("RESOURCE:")) {
            resolvedResourceKeys.add(key);
        }
    }

    private void rememberResourceContestResult(JSONObject data, GameSnapshot snapshot) {
        if (data == null || snapshot == null || snapshot.getSelf() == null) {
            return;
        }
        int winnerPlayerId = data.getIntValue("playerId");
        String key = resourceKey(data.getString("targetNodeId"), data.getString("resourceType"));
        if (winnerPlayerId > 0 && winnerPlayerId != snapshot.getSelf().getPlayerId() && hasText(key)) {
            resolvedResourceKeys.add(key);
        }
    }

    private void rememberRejectedObject(JSONObject data) {
        if (data == null) {
            return;
        }
        String errorCode = data.getString("errorCode");
        if (!"WINDOW_DRAW_RETRY_LIMIT".equals(errorCode) && !"OBJECT_BUSY".equals(errorCode)) {
            return;
        }
        String key = normalizedObjectKey(data);
        if (!hasText(key)) {
            return;
        }
        if (key.startsWith("RESOURCE:")) {
            resolvedResourceKeys.add(key);
        } else if (key.startsWith("TASK:")) {
            drawCounts.put(key, Math.max(DRAW_RETRY_LIMIT, drawCounts.getOrDefault(key, 0)));
        }
    }

    private void rememberSuppressedObject(JSONObject data) {
        if (data == null || !"SUPPRESSED".equals(firstText(data.getString("status"), "").trim().toUpperCase())) {
            return;
        }
        String key = normalizedObjectKey(data);
        if (!hasText(key)) {
            return;
        }
        if (key.startsWith("RESOURCE:")) {
            resolvedResourceKeys.add(key);
        } else if (key.startsWith("TASK:")) {
            drawCounts.put(key, Math.max(DRAW_RETRY_LIMIT, drawCounts.getOrDefault(key, 0)));
        }
    }

    private String normalizedObjectKey(JSONObject data) {
        String key = data.getString("objectKey");
        if (!hasText(key)) {
            key = objectKey(data);
        }
        return key;
    }

    private void rememberLostTask(JSONObject data, GameSnapshot snapshot) {
        if (data == null || snapshot == null || snapshot.getSelf() == null) {
            return;
        }
        String taskId = data.getString("taskId");
        int winnerPlayerId = data.getIntValue("playerId");
        if (hasText(taskId) && winnerPlayerId > 0 && winnerPlayerId != snapshot.getSelf().getPlayerId()) {
            lostTaskKeys.add(taskKey(taskId));
        }
    }

    private String objectKey(JSONObject source) {
        if (source == null) {
            return null;
        }
        String contestType = source.getString("contestType");
        if ("TASK".equals(contestType)) {
            return taskKey(source.getString("taskId"));
        }
        if ("RESOURCE".equals(contestType)) {
            return resourceKey(source.getString("targetNodeId"), source.getString("resourceType"));
        }
        String targetNodeId = source.getString("targetNodeId");
        return hasText(contestType) && hasText(targetNodeId) ? contestType + ":" + targetNodeId : null;
    }

    private String taskKey(String taskId) {
        return hasText(taskId) ? "TASK:" + taskId : "";
    }

    private String resourceKey(String nodeId, String resourceType) {
        return hasText(nodeId) && hasText(resourceType) ? "RESOURCE:" + nodeId + ":" + resourceType : "";
    }

    private String eventIdentity(JSONObject event) {
        String eventId = event.getString("eventId");
        return hasText(eventId) ? eventId : event.toJSONString();
    }

    private String firstText(String first, String second) {
        return hasText(first) ? first : second;
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}

