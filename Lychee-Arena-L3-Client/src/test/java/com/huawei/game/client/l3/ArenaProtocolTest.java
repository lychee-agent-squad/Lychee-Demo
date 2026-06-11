package com.huawei.game.client.l3;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l3.protocol.ArenaFrame;
import com.huawei.game.client.l3.protocol.ArenaProtocol;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ArenaProtocolTest {
    @Test
    void framesRegistrationMessageWithFiveDigitLengthPrefix() {
        JSONObject payload = new JSONObject();
        payload.put("playerId", 1001);
        payload.put("playerName", "red-l3");
        payload.put("version", "L3");

        String frame = ArenaProtocol.frame("registration", payload);

        assertThat(frame.substring(0, 5)).isEqualTo(String.format("%05d", frame.substring(5).length()));
        JSONObject outer = JSONObject.parseObject(frame.substring(5));
        assertThat(outer.getString("msg_name")).isEqualTo("registration");
        assertThat(outer.getJSONObject("msg_data").getIntValue("playerId")).isEqualTo(1001);
    }

    @Test
    void drainsMultipleFramesFromOneNetworkChunk() {
        ArenaProtocol decoder = new ArenaProtocol();
        String first = ArenaProtocol.frame("start", new JSONObject());
        String second = ArenaProtocol.frame("inquire", new JSONObject());

        List<ArenaFrame> frames = decoder.receive(first + second);

        assertThat(frames).extracting(ArenaFrame::getName).containsExactly("start", "inquire");
    }
}
