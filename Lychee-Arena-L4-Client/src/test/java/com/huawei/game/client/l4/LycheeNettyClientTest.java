package com.huawei.game.client.l4;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l4.model.ActionCommand;
import com.huawei.game.client.l4.model.GameSnapshot;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.jupiter.api.Assertions.assertTimeout;

class LycheeNettyClientTest {
    @Test
    void doesNotThrowWhenServerIsUnavailableAfterConfiguredAttempts() {
        ClientOptions options = ClientOptions.parse(new String[]{
                "--host=127.0.0.1",
                "--port=1",
                "--connectRetryAttempts=1",
                "--connectRetryDelayMillis=0"
        });

        assertTimeout(Duration.ofSeconds(5), () ->
                assertThatCode(() -> new LycheeNettyClient(options, snapshot -> ActionCommand.waitAction()).runUntilClosed())
                        .doesNotThrowAnyException()
        );
    }

    @Test
    void readyPayloadConfirmsCurrentMatchAndOpeningRound() throws Exception {
        Object handler = newClientHandler(ClientOptions.parse(new String[]{"--playerId=2002"}));
        GameSnapshot snapshot = snapshotOf(handler);
        JSONObject start = new JSONObject();
        start.put("matchId", "match_ready_test");
        snapshot.updateStart(start);

        JSONObject ready = invokeReadyPayload(handler);

        assertThatCode(() -> {
            org.assertj.core.api.Assertions.assertThat(ready.getIntValue("playerId")).isEqualTo(2002);
            org.assertj.core.api.Assertions.assertThat(ready.getString("matchId")).isEqualTo("match_ready_test");
            org.assertj.core.api.Assertions.assertThat(ready.getIntValue("round")).isEqualTo(1);
        }).doesNotThrowAnyException();
    }

    @Test
    void postOverHeartbeatFlagIsOptIn() {
        org.assertj.core.api.Assertions.assertThat(ClientOptions.parse(new String[]{}).isPostOverHeartbeatOnce())
                .isFalse();
        org.assertj.core.api.Assertions.assertThat(ClientOptions.parse(
                new String[]{"--post-over-heartbeat-once=true"}).isPostOverHeartbeatOnce())
                .isTrue();
    }

    private Object newClientHandler(ClientOptions options) throws Exception {
        Class<?> handlerClass = Class.forName("com.huawei.game.client.l4.LycheeNettyClient$ClientHandler");
        Constructor<?> constructor = handlerClass.getDeclaredConstructor(ClientOptions.class, com.huawei.game.client.l4.strategy.ClientStrategy.class);
        constructor.setAccessible(true);
        return constructor.newInstance(options, (com.huawei.game.client.l4.strategy.ClientStrategy) snapshot -> ActionCommand.waitAction());
    }

    private GameSnapshot snapshotOf(Object handler) throws Exception {
        Field field = handler.getClass().getDeclaredField("snapshot");
        field.setAccessible(true);
        return (GameSnapshot) field.get(handler);
    }

    private JSONObject invokeReadyPayload(Object handler) throws Exception {
        Method method = handler.getClass().getDeclaredMethod("readyPayload");
        method.setAccessible(true);
        return (JSONObject) method.invoke(handler);
    }
}
