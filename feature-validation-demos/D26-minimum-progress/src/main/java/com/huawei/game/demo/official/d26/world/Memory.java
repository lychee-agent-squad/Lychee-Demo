package com.huawei.game.demo.official.d26.world;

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
    public final Map<String, Integer> counters = new HashMap<>();
    public int rejectBackoffUntilRound;
    public int noProgressTicks;
    private String lastNodeId;
    private String lastNextNodeId;
    private int lastEdgeProgressMs;
    private int lastTotalScore;
    private int lastTaskScore;

    public void reset() {
        processedStations.clear();
        abandonedClaims.clear();
        abandonedTasks.clear();
        scoutedLocally.clear();
        counters.clear();
        rejectBackoffUntilRound = 0;
        noProgressTicks = 0;
        lastNodeId = null;
        lastNextNodeId = null;
        lastEdgeProgressMs = 0;
        lastTotalScore = 0;
        lastTaskScore = 0;
    }

    public void update(World world, int myId) {
        updateProgress(world);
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
                // 短退避错峰即可（处理/宫门同站争夺由 SafetyNet 的让行避免，不靠长退避）。
                rejectBackoffUntilRound = Math.max(rejectBackoffUntilRound, world.round + 1 + (myId % 8));
                // 服务端要求重新处理本站（离站后又回到该处理站）→ 清掉本地"已处理"标记，下一拍重新 PROCESS。
                if ("PROCESS_REQUIRED".equals(payload.getString("errorCode"))
                        && world.me != null && has(world.me.currentNodeId)) {
                    processedStations.remove(world.me.currentNodeId);
                }
                String resourceType = payload.getString("resourceType");
                String node = payload.getString("targetNodeId");
                String taskId = payload.getString("taskId");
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

    private void updateProgress(World world) {
        if (world.me == null) {
            return;
        }
        String currentNodeId = world.me.currentNodeId;
        String nextNodeId = world.me.nextNodeId;
        int edgeProgressMs = world.me.edgeProgressMs;
        int totalScore = world.me.totalScore;
        int taskScore = world.me.taskScore;
        if (lastNodeId == null) {
            noProgressTicks = 0;
        } else if (!same(lastNodeId, currentNodeId) || !same(lastNextNodeId, nextNodeId)
                || edgeProgressMs > lastEdgeProgressMs || totalScore > lastTotalScore
                || taskScore > lastTaskScore) {
            noProgressTicks = 0;
        } else {
            noProgressTicks++;
        }
        lastNodeId = currentNodeId;
        lastNextNodeId = nextNodeId;
        lastEdgeProgressMs = edgeProgressMs;
        lastTotalScore = Math.max(lastTotalScore, totalScore);
        lastTaskScore = Math.max(lastTaskScore, taskScore);
    }

    private static boolean has(String s) {
        return s != null && !s.isBlank();
    }

    private static boolean same(String a, String b) {
        if (!has(a) && !has(b)) {
            return true;
        }
        return a != null && a.equals(b);
    }
}
