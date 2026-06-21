package com.huawei.game.demo.official.tier.l1;

import static org.assertj.core.api.Assertions.assertThat;

import com.huawei.game.demo.official.tier.l1.client.GameClientConfig;
import com.huawei.game.demo.official.tier.l1.strategy.Intensity;
import java.util.Map;
import org.junit.jupiter.api.Test;

class L1StarterBlockerConfigTest {
    @Test
    void commandLineOverridesEnvironmentForClientAndStrategyConfig() {
        GameClientConfig config = L1StarterBlockerConfig.fromArgs(new String[] {
                "--backend-host", "10.0.0.7",
                "--backend-port", "9010",
                "--player-id", "77",
                "--player-name", "official-l1",
                "--version", "2.0",
                "--intensity=HIGH",
                "--max-guard-attempts=4"
        }, Map.of(
                "LYCHEE_BACKEND_HOST", "192.168.1.1",
                "LYCHEE_BACKEND_PORT", "9001",
                "LYCHEE_PLAYER_ID", "66",
                "LYCHEE_PLAYER_NAME", "env-l1",
                "LYCHEE_CLIENT_VERSION", "1.5",
                "OFFICIAL_L1_INTENSITY", "LOW",
                "OFFICIAL_L1_MAX_GUARD_ATTEMPTS", "1"));

        assertThat(config.backendHost()).isEqualTo("10.0.0.7");
        assertThat(config.backendPort()).isEqualTo(9010);
        assertThat(config.playerId()).isEqualTo(77);
        assertThat(config.playerName()).isEqualTo("official-l1");
        assertThat(config.version()).isEqualTo("2.0");
        assertThat(config.strategyConfig().intensity()).isEqualTo(Intensity.HIGH);
        assertThat(config.strategyConfig().maxGuardAttempts()).isEqualTo(4);
    }

    @Test
    void defaultsAreReadyForLocalArenaServer() {
        GameClientConfig config = L1StarterBlockerConfig.fromArgs(new String[0], Map.of());

        assertThat(config.backendHost()).isEqualTo("127.0.0.1");
        assertThat(config.backendPort()).isEqualTo(30000);
        assertThat(config.playerId()).isEqualTo(1);
        assertThat(config.playerName()).isEqualTo("official-l1-starter-blocker");
        assertThat(config.version()).isEqualTo("1.0");
        assertThat(config.strategyConfig().intensity()).isEqualTo(Intensity.NORMAL);
    }
}
