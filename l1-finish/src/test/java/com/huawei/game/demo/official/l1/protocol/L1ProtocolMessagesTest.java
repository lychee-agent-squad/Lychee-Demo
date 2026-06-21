package com.huawei.game.demo.official.l1.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import java.util.List;
import org.junit.jupiter.api.Test;

class L1ProtocolMessagesTest {
    @Test
    void buildsRegistrationReadyAndActionWithBackendFieldNames() {
        JSONObject registration = JSON.parseObject(ProtocolMessages.registration(2, "demo-l1-java", "1.0"));
        JSONObject ready = JSON.parseObject(ProtocolMessages.ready(2, "match-1", 1));
        JSONObject action = JSON.parseObject(ProtocolMessages.action("match-1", 2, 7,
                List.of(RoleActionCommand.moveTo("S14"))));

        assertThat(registration.getString("msg_name")).isEqualTo("registration");
        assertThat(registration.getJSONObject("msg_data").getIntValue("playerId")).isEqualTo(2);
        assertThat(ready.getString("msg_name")).isEqualTo("ready");
        JSONObject readyData = ready.getJSONObject("msg_data");
        assertThat(readyData.getIntValue("playerId")).isEqualTo(2);
        assertThat(readyData.getString("matchId")).isEqualTo("match-1");
        assertThat(readyData.getIntValue("round")).isEqualTo(1);
        assertThat(action.getString("msg_name")).isEqualTo("action");
        JSONObject actionData = action.getJSONObject("msg_data");
        assertThat(actionData.getJSONArray("actions").getJSONObject(0).getString("action")).isEqualTo("MOVE");
        assertThat(actionData.getJSONArray("actions").getJSONObject(0).getString("targetNodeId")).isEqualTo("S14");
        assertThat(action.containsKey("messageName")).isFalse();
        assertThat(action.containsKey("messageData")).isFalse();
    }

    @Test
    void buildsVerifyGateAndDeliverActions() {
        JSONObject verify = JSON.parseObject(ProtocolMessages.action("match-2", 2, 8,
                List.of(RoleActionCommand.verifyGate("S14"))));
        JSONObject deliver = JSON.parseObject(ProtocolMessages.action("match-2", 2, 9,
                List.of(RoleActionCommand.deliver())));

        JSONObject verifyAction = verify.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        JSONObject deliverAction = deliver.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        assertThat(verifyAction.getString("action")).isEqualTo("VERIFY_GATE");
        assertThat(verifyAction.getString("targetNodeId")).isEqualTo("S14");
        assertThat(deliverAction.getString("action")).isEqualTo("DELIVER");
        assertThat(deliverAction.containsKey("targetNodeId")).isFalse();
    }

    @Test
    void framesJsonWithFiveDigitLengthAndEscapesNonAsciiLikeServer() {
        String framed = LengthPrefixedJson.frame("{\"playerName\":\"荔枝\"}");

        assertThat(framed.substring(0, 5)).isEqualTo("00029");
        assertThat(framed.substring(5)).isEqualTo("{\"playerName\":\"\\u8354\\u679d\"}");
    }
}
