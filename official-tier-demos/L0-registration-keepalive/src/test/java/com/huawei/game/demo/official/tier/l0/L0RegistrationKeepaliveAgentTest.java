package com.huawei.game.demo.official.tier.l0;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.tier.l0.protocol.ProtocolMessages;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class L0RegistrationKeepaliveAgentTest {
    @Test
    void registersThenReadiesAndHeartbeatsUntilOver() {
        RecordingConnection connection = new RecordingConnection(List.of(
                envelope("start", "{\"matchId\":\"match-1\",\"round\":1}"),
                envelope("inquire", "{\"matchId\":\"match-1\",\"round\":1}"),
                envelope("inquire", "{\"matchId\":\"match-1\",\"round\":2}"),
                envelope("over", "{\"matchId\":\"match-1\",\"round\":3}")));
        L0RegistrationKeepaliveAgent agent = new L0RegistrationKeepaliveAgent(
                L0RegistrationKeepaliveConfig.defaults(), connection);

        agent.run();

        assertThat(connection.sentMessages()).hasSize(4);
        assertMessage(connection.sentMessages().get(0), "registration", "playerId", 1000);
        assertMessage(connection.sentMessages().get(1), "ready", "round", 1);
        assertMessage(connection.sentMessages().get(2), "action", "round", 1);
        assertMessage(connection.sentMessages().get(3), "action", "round", 2);
        assertThat(JSON.parseObject(connection.sentMessages().get(2))
                .getJSONObject("msg_data").getJSONArray("actions")).isEmpty();
    }

    @Test
    void ignoresErrorFrameWithoutThrowingSoSocketCanStayAlive() {
        RecordingConnection connection = new RecordingConnection(List.of(
                envelope("error", "{\"errorCode\":\"TEMPORARY\"}"),
                envelope("over", "{\"matchId\":\"match-1\",\"round\":1}")));
        L0RegistrationKeepaliveAgent agent = new L0RegistrationKeepaliveAgent(
                L0RegistrationKeepaliveConfig.defaults(), connection);

        agent.run();

        assertThat(connection.sentMessages()).containsExactly(
                ProtocolMessages.registration(1000, "OfficialL0", "1.0"));
    }

    private static String envelope(String name, String dataJson) {
        return "{\"msg_name\":\"" + name + "\",\"msg_data\":" + dataJson + "}";
    }

    private static void assertMessage(String json, String msgName, String intField, int value) {
        JSONObject root = JSON.parseObject(json);
        assertThat(root.getString("msg_name")).isEqualTo(msgName);
        assertThat(root.getJSONObject("msg_data").getIntValue(intField)).isEqualTo(value);
    }

    private static final class RecordingConnection implements GameConnection {
        private final List<String> incoming;
        private final List<String> sentMessages = new ArrayList<>();
        private int readIndex;

        private RecordingConnection(List<String> incoming) {
            this.incoming = incoming;
        }

        @Override
        public String read() {
            if (readIndex >= incoming.size()) {
                return null;
            }
            return incoming.get(readIndex++);
        }

        @Override
        public void write(String json) {
            sentMessages.add(json);
        }

        private List<String> sentMessages() {
            return sentMessages;
        }
    }
}
