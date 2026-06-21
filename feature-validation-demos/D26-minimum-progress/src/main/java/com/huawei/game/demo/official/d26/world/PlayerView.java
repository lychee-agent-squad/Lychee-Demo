package com.huawei.game.demo.official.d26.world;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** 一支车队的可见状态（自研领域模型）。 */
public final class PlayerView {
    public final int playerId;
    public final String name;
    public final String teamId;
    public final int camp;
    public final String currentNodeId;
    public final String nextNodeId;
    public final String state;
    public final boolean verified;
    public final boolean delivered;
    public final double freshness;
    public final int goodFruit;
    public final int badFruit;
    public final int guardActionPoint;
    public final int squadAvailable;
    public final int totalScore;
    public final int taskScore;
    public final int edgeProgressMs;
    public final boolean breakOrderReady;
    public final boolean moveBuffActive;
    public final Map<String, Integer> resources;
    public final Set<String> scoutedNodeIds;

    private PlayerView(JSONObject j) {
        this.playerId = j.getIntValue("playerId");
        this.name = j.getString("playerName");
        this.teamId = j.getString("teamId");
        this.camp = j.getIntValue("camp");
        this.currentNodeId = j.getString("currentNodeId");
        this.nextNodeId = j.getString("nextNodeId");
        this.state = j.getString("state");
        this.verified = j.getBooleanValue("verified");
        this.delivered = j.getBooleanValue("delivered");
        this.freshness = j.getDoubleValue("freshness");
        this.goodFruit = j.getIntValue("goodFruit");
        this.badFruit = j.getIntValue("badFruit");
        this.guardActionPoint = j.getIntValue("guardActionPoint");
        this.squadAvailable = j.getIntValue("squadAvailable");
        this.totalScore = j.getIntValue("totalScore");
        this.taskScore = j.getIntValue("taskScore");
        this.edgeProgressMs = j.getIntValue("edgeProgressMs");
        this.breakOrderReady = j.getBooleanValue("breakOrderReady");
        this.moveBuffActive = parseMoveBuff(j.getJSONArray("buffs"));
        this.resources = parseResources(j.getJSONObject("resources"));
        this.scoutedNodeIds = parseSet(j.getJSONArray("scoutedNodeIds"), j.getJSONArray("scouted"));
    }

    private static boolean parseMoveBuff(JSONArray buffs) {
        if (buffs == null) {
            return false;
        }
        for (int i = 0; i < buffs.size(); i++) {
            JSONObject b = buffs.getJSONObject(i);
            if (b == null) {
                continue;
            }
            String type = b.getString("type");
            String resourceType = b.getString("resourceType");
            String effect = b.getString("effectType");
            if ("FAST_HORSE".equals(type) || "SHORT_HORSE".equals(type) || "RUSH_SPEED".equals(type)
                    || "FAST_HORSE".equals(resourceType) || "SHORT_HORSE".equals(resourceType)
                    || "MOVE_MULTIPLIER".equals(effect) || "MOVE_BUFF".equals(effect)) {
                return true;
            }
        }
        return false;
    }

    static PlayerView from(JSONObject j) {
        return j == null ? null : new PlayerView(j);
    }

    public int resource(String type) {
        return resources.getOrDefault(type, 0);
    }

    public boolean has(String type) {
        return resource(type) > 0;
    }

    public boolean moving() {
        return "MOVING".equals(state);
    }

    public boolean busy() {
        return "PROCESSING".equals(state) || "VERIFYING".equals(state) || "CONTESTING".equals(state)
                || "RESTING".equals(state) || "FORCED_PASSING".equals(state) || "RETIRED".equals(state);
    }

    public boolean atNode(String node) {
        return node != null && node.equals(currentNodeId);
    }

    private static Map<String, Integer> parseResources(JSONObject r) {
        Map<String, Integer> out = new HashMap<>();
        if (r != null) {
            for (String k : r.keySet()) {
                out.put(k, r.getIntValue(k));
            }
        }
        return out;
    }

    private static Set<String> parseSet(JSONArray a, JSONArray fallback) {
        Set<String> out = new HashSet<>();
        JSONArray src = a != null ? a : fallback;
        if (src != null) {
            for (int i = 0; i < src.size(); i++) {
                String s = src.getString(i);
                if (s != null && !s.isBlank()) {
                    out.add(s);
                }
            }
        }
        return out;
    }
}
