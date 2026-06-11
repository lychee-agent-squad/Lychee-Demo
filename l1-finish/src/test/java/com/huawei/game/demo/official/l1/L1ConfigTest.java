package com.huawei.game.demo.official.l1;

import static org.assertj.core.api.Assertions.assertThat;

import com.huawei.game.demo.official.l1.client.GameClientConfig;
import java.util.Map;
import org.junit.jupiter.api.Test;

class L1ConfigTest {
    @Test
    void commandLineArgumentsOverrideEnvironmentAndDefaults() {
        GameClientConfig config = L1Config.fromArgs(new String[] {
                "--backend-host", "10.0.0.7",
                "--backend-port", "9010",
                "--player-id", "77",
                "--player-name", "cli-l1",
                "--version", "2.0"
        }, Map.of(
                "LYCHEE_BACKEND_HOST", "192.168.1.1",
                "LYCHEE_BACKEND_PORT", "9001",
                "LYCHEE_PLAYER_ID", "66",
                "LYCHEE_PLAYER_NAME", "env-l1",
                "LYCHEE_CLIENT_VERSION", "1.5"
        ));

        assertThat(config.backendHost()).isEqualTo("10.0.0.7");
        assertThat(config.backendPort()).isEqualTo(9010);
        assertThat(config.playerId()).isEqualTo(77);
        assertThat(config.playerName()).isEqualTo("cli-l1");
        assertThat(config.version()).isEqualTo("2.0");
    }

    @Test
    void environmentOverridesDefaultsWhenCommandLineIsAbsent() {
        GameClientConfig config = L1Config.fromArgs(new String[0], Map.of(
                "LYCHEE_BACKEND_HOST", "192.168.1.8",
                "LYCHEE_BACKEND_PORT", "9020",
                "LYCHEE_PLAYER_ID", "88",
                "LYCHEE_PLAYER_NAME", "env-l1",
                "LYCHEE_CLIENT_VERSION", "3.0"
        ));

        assertThat(config.backendHost()).isEqualTo("192.168.1.8");
        assertThat(config.backendPort()).isEqualTo(9020);
        assertThat(config.playerId()).isEqualTo(88);
        assertThat(config.playerName()).isEqualTo("env-l1");
        assertThat(config.version()).isEqualTo("3.0");
    }
}
