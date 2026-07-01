package com.huawei.game.demo.official.tier.l0.protocol;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;

public final class ProtocolMessages {
    private ProtocolMessages() {
    }

    public static String registration(int playerId, String playerName, String version) {
        JSONObject data = new JSONObject();
        data.put("playerId", playerId);
        data.put("playerName", playerName);
        data.put("version", version);
        return envelope("registration", data);
    }

    public static String ready(String matchId, int round, int playerId) {
        JSONObject data = new JSONObject();
        data.put("matchId", matchId);
        data.put("round", round);
        data.put("playerId", playerId);
        return envelope("ready", data);
    }

    public static String emptyActionHeartbeat(String matchId, int round, int playerId) {
        JSONObject data = new JSONObject();
        data.put("matchId", matchId);
        data.put("round", round);
        data.put("playerId", playerId);
        data.put("actions", new JSONArray());
        return envelope("action", data);
    }

    private static String envelope(String msgName, JSONObject data) {
        JSONObject root = new JSONObject();
        root.put("msg_name", msgName);
        root.put("msg_data", data);
        return JSON.toJSONString(root, SerializerFeature.DisableCircularReferenceDetect);
    }
}
