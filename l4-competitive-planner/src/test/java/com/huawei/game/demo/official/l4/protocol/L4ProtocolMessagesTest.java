package com.huawei.game.demo.official.l4.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class L4ProtocolMessagesTest {
    @Test
    void readyCarriesMatchIdAndRoundForStrictBackendValidation() {
        JSONObject ready = JSON.parseObject(ProtocolMessages.ready(4, "match-4", 1));

        JSONObject data = ready.getJSONObject("msg_data");
        assertThat(ready.getString("msg_name")).isEqualTo("ready");
        assertThat(data.getIntValue("playerId")).isEqualTo(4);
        assertThat(data.getString("matchId")).isEqualTo("match-4");
        assertThat(data.getIntValue("round")).isEqualTo(1);
    }
}
