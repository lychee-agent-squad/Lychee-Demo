package com.huawei.game.client.l4.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l4.model.GameSnapshot;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

class WindowObjectiveMemory {
    private static final int DRAW_RETRY_LIMIT = 2;
    private final Set<String> observedEventIds = new HashSet<>();
    private final Map<String, Integer> drawCounts = new HashMap<>();

    void observe(GameSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        for (JSONObject event : snapshot.getEvents()) {
            if (event == null || !observedEventIds.add(eventIdentity(event))) {
                continue;
            }
            String eventType = firstText(event.getString("type"), event.getString("eventType"));
            if (!"WINDOW_CONTEST_DRAW".equals(eventType)) {
                continue;
            }
            JSONObject data = event.getJSONObject("payload");
            if (data == null) {
                data = event;
            }
            String key = objectKey(data);
            if (key != null) {
                drawCounts.put(key, drawCounts.getOrDefault(key, 0) + 1);
            }
        }
    }

    int drawCount(JSONObject contest) {
        String key = objectKey(contest);
        return key == null ? 0 : drawCounts.getOrDefault(key, 0);
    }

    boolean shouldAvoidTask(String taskId) {
        return drawCounts.getOrDefault(taskKey(taskId), 0) >= DRAW_RETRY_LIMIT;
    }

    boolean shouldAvoidResource(String nodeId, String resourceType) {
        return drawCounts.getOrDefault(resourceKey(nodeId, resourceType), 0) >= DRAW_RETRY_LIMIT;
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
