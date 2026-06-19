package com.huawei.game.demo.official.tier.l3.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProtocolMessagesTest {
    @Test
    void buildsReadyEnvelopeWithMatchIdAndStartRound() {
        String message = ProtocolMessages.ready(7, "match-1", 1);

        JSONObject root = JSON.parseObject(message);
        JSONObject data = root.getJSONObject("msg_data");

        assertThat(root.getString("msg_name")).isEqualTo("ready");
        assertThat(data.getIntValue("playerId")).isEqualTo(7);
        assertThat(data.getString("matchId")).isEqualTo("match-1");
        assertThat(data.getIntValue("round")).isEqualTo(1);
    }

    @Test
    void buildsActionEnvelopeWithServerGeneratedMissingActionFlag() {
        String message = ProtocolMessages.action(
                "m-1",
                7,
                13,
                List.of(RoleActionCommand.setGuard("S10", 2)));

        JSONObject root = JSON.parseObject(message);
        JSONObject data = root.getJSONObject("msg_data");
        JSONObject action = data.getJSONArray("actions").getJSONObject(0);

        assertThat(root.getString("msg_name")).isEqualTo("action");
        assertThat(data.getString("matchId")).isEqualTo("m-1");
        assertThat(data.getIntValue("playerId")).isEqualTo(7);
        assertThat(data.getIntValue("round")).isEqualTo(13);
        assertThat(data.getBooleanValue("serverGeneratedMissingAction")).isFalse();
        assertThat(action.getString("action")).isEqualTo("SET_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
        assertThat(action.getIntValue("extraGoodFruit")).isEqualTo(2);
    }

    @Test
    void buildsResourceAndTaskActionFields() {
        String message = ProtocolMessages.action(
                "m-economy",
                7,
                21,
                List.of(
                        RoleActionCommand.claimResource("S10", "FAST_HORSE"),
                        RoleActionCommand.useResource("FAST_HORSE"),
                        RoleActionCommand.claimTask("task-1")));

        JSONObject root = JSON.parseObject(message);
        JSONObject claimResource = root.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        JSONObject useResource = root.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(1);
        JSONObject claimTask = root.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(2);

        assertThat(claimResource.getString("action")).isEqualTo("CLAIM_RESOURCE");
        assertThat(claimResource.getString("targetNodeId")).isEqualTo("S10");
        assertThat(claimResource.getString("resourceType")).isEqualTo("FAST_HORSE");
        assertThat(useResource.getString("action")).isEqualTo("USE_RESOURCE");
        assertThat(useResource.getString("resourceType")).isEqualTo("FAST_HORSE");
        assertThat(claimTask.getString("action")).isEqualTo("CLAIM_TASK");
        assertThat(claimTask.getString("taskId")).isEqualTo("task-1");
    }
}
