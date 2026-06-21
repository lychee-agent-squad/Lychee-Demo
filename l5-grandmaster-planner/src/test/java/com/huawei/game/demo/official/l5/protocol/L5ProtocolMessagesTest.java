package com.huawei.game.demo.official.l5.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class L5ProtocolMessagesTest {
    @Test
    void readyCarriesMatchIdAndRoundForStrictBackendValidation() {
        JSONObject ready = JSON.parseObject(ProtocolMessages.ready(5, "match-5", 1));

        JSONObject data = ready.getJSONObject("msg_data");
        assertThat(ready.getString("msg_name")).isEqualTo("ready");
        assertThat(data.getIntValue("playerId")).isEqualTo(5);
        assertThat(data.getString("matchId")).isEqualTo("match-5");
        assertThat(data.getIntValue("round")).isEqualTo(1);
    }
}
