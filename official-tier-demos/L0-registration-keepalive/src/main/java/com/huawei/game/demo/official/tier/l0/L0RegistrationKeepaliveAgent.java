package com.huawei.game.demo.official.tier.l0;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.tier.l0.protocol.ProtocolMessages;

public final class L0RegistrationKeepaliveAgent {
    private final L0RegistrationKeepaliveConfig config;
    private final GameConnection connection;
    private String matchId = "";

    public L0RegistrationKeepaliveAgent(L0RegistrationKeepaliveConfig config, GameConnection connection) {
        this.config = config;
        this.connection = connection;
    }

    public void run() {
        connection.write(ProtocolMessages.registration(config.playerId(), config.playerName(), config.version()));
        while (true) {
            String frame = connection.read();
            if (frame == null) {
                return;
            }
            if (!handleFrame(frame)) {
                return;
            }
        }
    }

    private boolean handleFrame(String frame) {
        JSONObject root = JSON.parseObject(frame);
        String msgName = root.getString("msg_name");
        JSONObject data = root.getJSONObject("msg_data");
        if ("start".equals(msgName)) {
            handleStart(data);
            return true;
        }
        if ("inquire".equals(msgName)) {
            handleInquire(data);
            return true;
        }
        if ("over".equals(msgName)) {
            System.out.println("[L0] over received, exit normally");
            return false;
        }
        if ("error".equals(msgName)) {
            System.err.println("[L0] error frame received: " + frame);
            return true;
        }
        System.out.println("[L0] ignored msg_name=" + msgName);
        return true;
    }

    private void handleStart(JSONObject data) {
        matchId = data.getString("matchId");
        int round = data.getIntValue("round");
        if (round <= 0) {
            round = 1;
        }
        System.out.printf("[L0] start match=%s round=%d -> ready%n", matchId, round);
        connection.write(ProtocolMessages.ready(matchId, round, config.playerId()));
    }

    private void handleInquire(JSONObject data) {
        int round = data.getIntValue("round");
        System.out.printf("[L0] inquire round=%d -> empty heartbeat%n", round);
        connection.write(ProtocolMessages.emptyActionHeartbeat(matchId, round, config.playerId()));
    }
}
