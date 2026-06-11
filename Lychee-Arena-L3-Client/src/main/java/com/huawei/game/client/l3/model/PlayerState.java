package com.huawei.game.client.l3.model;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class PlayerState {
    private int playerId;
    private String state = "WAITING";
    private String currentNodeId = "S01";
    private String nextNodeId;
    private boolean verified;
    private boolean delivered;
    private boolean retired;
    private double freshness = 100.0D;
    private int goodFruit = 100;
    private int badFruit;
    private boolean breakOrderReady;
    private int rushTacticUsedCount;
    private JSONObject currentProcess;
    private final Map<String, Integer> resources = new HashMap<>();
    private final Set<String> buffTypes = new HashSet<>();

    public static PlayerState fromJson(JSONObject source) {
        PlayerState state = new PlayerState();
        state.playerId = source.getIntValue("playerId");
        state.state = source.getString("state");
        state.currentNodeId = source.getString("currentNodeId");
        state.nextNodeId = source.getString("nextNodeId");
        state.verified = source.getBooleanValue("verified");
        state.delivered = source.getBooleanValue("delivered");
        state.retired = source.getBooleanValue("retired");
        state.freshness = source.getDoubleValue("freshness");
        state.goodFruit = source.getIntValue("goodFruit");
        state.badFruit = source.getIntValue("badFruit");
        state.breakOrderReady = source.getBooleanValue("breakOrderReady");
        state.rushTacticUsedCount = source.getIntValue("rushTacticUsedCount");
        state.currentProcess = source.getJSONObject("currentProcess");
        JSONObject resources = source.getJSONObject("resources");
        if (resources != null) {
            for (String key : resources.keySet()) {
                state.resources.put(key, resources.getIntValue(key));
            }
        }
        JSONArray buffs = source.getJSONArray("buffs");
        if (buffs != null) {
            for (int i = 0; i < buffs.size(); i++) {
                JSONObject buff = buffs.getJSONObject(i);
                if (buff != null && buff.getString("type") != null) {
                    state.buffTypes.add(buff.getString("type"));
                }
            }
        }
        return state;
    }

    public boolean isBusy() {
        if (currentProcess != null) {
            return true;
        }
        return "PROCESSING".equals(state)
                || "VERIFYING".equals(state)
                || "CONTESTING".equals(state)
                || "RESTING".equals(state)
                || "FORCED_PASSING".equals(state);
    }

    public boolean hasResource(String resourceType) {
        return resources.getOrDefault(resourceType, 0) > 0;
    }

    public boolean hasAnyBuff(String... types) {
        for (String type : types) {
            if (buffTypes.contains(type)) {
                return true;
            }
        }
        return false;
    }

    public int getPlayerId() {
        return playerId;
    }

    public String getState() {
        return state;
    }

    public String getCurrentNodeId() {
        return currentNodeId;
    }

    public String getNextNodeId() {
        return nextNodeId;
    }

    public boolean isVerified() {
        return verified;
    }

    public boolean isDelivered() {
        return delivered;
    }

    public boolean isRetired() {
        return retired;
    }

    public double getFreshness() {
        return freshness;
    }

    public int getGoodFruit() {
        return goodFruit;
    }

    public int getBadFruit() {
        return badFruit;
    }

    public boolean isBreakOrderReady() {
        return breakOrderReady;
    }

    public void setBreakOrderReady(boolean breakOrderReady) {
        this.breakOrderReady = breakOrderReady;
    }

    public int getRushTacticUsedCount() {
        return rushTacticUsedCount;
    }

    public Map<String, Integer> getResources() {
        return resources;
    }
}
