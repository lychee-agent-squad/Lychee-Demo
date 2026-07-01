package com.huawei.game.demo.official.tier.l0.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class ProtocolMessagesTest {
    @Test
    void buildsRegistrationEnvelope() {
        JSONObject root = JSON.parseObject(ProtocolMessages.registration(1001, "L0Keepalive", "1.0"));
        JSONObject data = root.getJSONObject("msg_data");

        assertThat(root.getString("msg_name")).isEqualTo("registration");
        assertThat(data.getIntValue("playerId")).isEqualTo(1001);
        assertThat(data.getString("playerName")).isEqualTo("L0Keepalive");
        assertThat(data.getString("version")).isEqualTo("1.0");
    }

    @Test
    void buildsReadyEnvelopeUsingStartRound() {
        JSONObject root = JSON.parseObject(ProtocolMessages.ready("match-1", 7, 1001));
        JSONObject data = root.getJSONObject("msg_data");

        assertThat(root.getString("msg_name")).isEqualTo("ready");
        assertThat(data.getString("matchId")).isEqualTo("match-1");
        assertThat(data.getIntValue("round")).isEqualTo(7);
        assertThat(data.getIntValue("playerId")).isEqualTo(1001);
    }

    @Test
    void buildsEmptyActionHeartbeat() {
        JSONObject root = JSON.parseObject(ProtocolMessages.emptyActionHeartbeat("match-1", 13, 1001));
        JSONObject data = root.getJSONObject("msg_data");

        assertThat(root.getString("msg_name")).isEqualTo("action");
        assertThat(data.getString("matchId")).isEqualTo("match-1");
        assertThat(data.getIntValue("round")).isEqualTo(13);
        assertThat(data.getIntValue("playerId")).isEqualTo(1001);
        assertThat(data.getJSONArray("actions")).isEmpty();
    }
}
