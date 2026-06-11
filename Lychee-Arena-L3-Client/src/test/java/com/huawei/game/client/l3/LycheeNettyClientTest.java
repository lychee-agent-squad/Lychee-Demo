package com.huawei.game.client.l3;

import com.huawei.game.client.l3.model.ActionCommand;
import org.junit.jupiter.api.Test;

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
}
