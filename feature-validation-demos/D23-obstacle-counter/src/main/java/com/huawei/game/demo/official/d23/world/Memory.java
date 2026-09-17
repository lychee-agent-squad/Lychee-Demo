package com.huawei.game.demo.official.d23.world;

import com.alibaba.fastjson.JSONObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 跨帧的本地记忆。真相来自服务端事件流：
 * - PROCESS_COMPLETE → 标记该站点已处理（可离站）。
 * - ACTION_REJECTED / INVALID_ACTION → 按 playerId 错峰退避，并拉黑被拒的领取/任务（反 livelock）。
 */
public final class Memory {
    public final Set<String> processedStations = new HashSet<>();
    public final Set<String> abandonedClaims = new HashSet<>();
    public final Set<String> abandonedTasks = new HashSet<>();
    public final Set<String> scoutedLocally = new HashSet<>();
    public final Set<String> resourceShortageObstacles = new HashSet<>();
    public final Map<String, Integer> counters = new HashMap<>();
    public int rejectBackoffUntilRound;

    public void reset() {
        processedStations.clear();
        abandonedClaims.clear();
        abandonedTasks.clear();
        scoutedLocally.clear();
        resourceShortageObstacles.clear();
        counters.clear();
        rejectBackoffUntilRound = 0;
    }

    public void update(World world, int myId) {
        for (JSONObject event : world.events) {
            String type = event.getString("type");
            JSONObject payload = event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != myId) {
                continue;
            }
            if ("PROCESS_COMPLETE".equals(type)) {
                String node = payload.getString("targetNodeId");
                if (has(node)) {
                    processedStations.add(node);
                }
            } else if ("ACTION_REJECTED".equals(type) || "INVALID_ACTION".equals(type)) {
                // 服务端要求重新处理本站（离站后又回到该处理站）→ 清掉本地"已处理"标记，下一拍重新 PROCESS。
                if ("PROCESS_REQUIRED".equals(payload.getString("errorCode"))
                        && world.me != null && has(world.me.currentNodeId)) {
                    processedStations.remove(world.me.currentNodeId);
                    rejectBackoffUntilRound = Math.max(rejectBackoffUntilRound, world.round + 1);
                }
                String action = payload.getString("action");
                String errorCode = payload.getString("errorCode");
                String resourceType = payload.getString("resourceType");
                String node = payload.getString("targetNodeId");
                String taskId = payload.getString("taskId");
                if (has(action) && has(node)) {
                    bump("failed#" + action + "#" + node);
                }
                if ("CLEAR".equals(action) && "RESOURCE_NOT_ENOUGH".equals(errorCode) && has(node)) {
                    resourceShortageObstacles.add(node);
                }
                if (has(resourceType) && has(node)) {
                    abandonedClaims.add(node + "#" + resourceType);
                }
                if (has(taskId)) {
                    abandonedTasks.add(taskId);
                }
            }
        }
    }

    public boolean backingOff(int round) {
        return round < rejectBackoffUntilRound;
    }

    public boolean claimAbandoned(String node, String resourceType) {
        return abandonedClaims.contains(node + "#" + resourceType);
    }

    public int bump(String key) {
        int v = counters.getOrDefault(key, 0) + 1;
        counters.put(key, v);
        return v;
    }

    public boolean failed(String action, String targetNodeId) {
        return counters.getOrDefault("failed#" + action + "#" + targetNodeId, 0) > 0;
    }

    private static boolean has(String s) {
        return s != null && !s.isBlank();
    }
}
