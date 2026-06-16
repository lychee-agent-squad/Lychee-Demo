package com.huawei.game.client.l5;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.protocol.ArenaFrame;
import com.huawei.game.client.l5.protocol.ArenaProtocol;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ArenaProtocolTest {
    @Test
    void framesActionMessageWithFiveDigitLengthPrefix() {
        JSONObject payload = new JSONObject();
        payload.put("playerId", 2002);
        payload.put("round", 9);

        String frame = ArenaProtocol.frame("action", payload);

        assertThat(frame.substring(0, 5)).isEqualTo(String.format("%05d", frame.substring(5).length()));
        JSONObject outer = JSONObject.parseObject(frame.substring(5));
        assertThat(outer.getString("msg_name")).isEqualTo("action");
        assertThat(outer.getJSONObject("msg_data").getIntValue("playerId")).isEqualTo(2002);
    }

    @Test
    void preservesBufferedPartialFrameUntilComplete() {
        ArenaProtocol decoder = new ArenaProtocol();
        String frame = ArenaProtocol.frame("inquire", new JSONObject());

        assertThat(decoder.receive(frame.substring(0, 8))).isEmpty();
        List<ArenaFrame> frames = decoder.receive(frame.substring(8));

        assertThat(frames).extracting(ArenaFrame::getName).containsExactly("inquire");
    }

    @Test
    void decodesServerFrameWhoseLengthPrefixUsesUtf8Bytes() {
        ArenaProtocol decoder = new ArenaProtocol();
        String body = "{\"msg_name\":\"start\",\"msg_data\":{\"matchId\":\"match_test\",\"name\":\"岭南果园\"}}";
        String frame = String.format("%05d%s", body.getBytes(StandardCharsets.UTF_8).length, body);

        List<ArenaFrame> frames = decoder.receive(frame);

        assertThat(frames).extracting(ArenaFrame::getName).containsExactly("start");
        assertThat(frames.get(0).getDataObject().getString("matchId")).isEqualTo("match_test");
    }
}
