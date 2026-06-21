package com.huawei.game.demo.official.l3.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class L3ProtocolMessagesTest {
    @Test
    void readyCarriesMatchIdAndRoundForStrictBackendValidation() {
        JSONObject ready = JSON.parseObject(ProtocolMessages.ready(3, "match-3", 1));

        JSONObject data = ready.getJSONObject("msg_data");
        assertThat(ready.getString("msg_name")).isEqualTo("ready");
        assertThat(data.getIntValue("playerId")).isEqualTo(3);
        assertThat(data.getString("matchId")).isEqualTo("match-3");
        assertThat(data.getIntValue("round")).isEqualTo(1);
    }
}
