package com.huawei.game.demo.official.tier.l1.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class L1StrategyConfigTest {
    @Test
    void defaultsAreConservativeButStillBlockOpponents() {
        L1StrategyConfig config = L1StrategyConfig.defaultConfig();

        assertThat(config.intensity()).isEqualTo(Intensity.NORMAL);
        assertThat(config.keyGuardNodes()).containsExactly("S10", "S11", "S13", "S14");
        assertThat(config.maxGuardAttempts()).isEqualTo(2);
        assertThat(config.guardGoodFruit()).isEqualTo(1);
        assertThat(config.minGoodFruitToGuard()).isEqualTo(2);
        assertThat(config.maxTaskClaims()).isEqualTo(1);
        assertThat(config.detourGuardEnabled()).isTrue();
    }

    @Test
    void commandLineOverridesEnvironmentForIntensityAndThresholds() {
        L1StrategyConfig config = L1StrategyConfig.fromArgs(
                new String[] {
                        "--intensity=HIGH",
                        "--max-guard-attempts=4",
                        "--max-task-claims=2",
                        "--guard-good-fruit=2",
                        "--detour-guard-enabled=false"
                },
                Map.of(
                        "OFFICIAL_L1_INTENSITY", "LOW",
                        "OFFICIAL_L1_MAX_GUARD_ATTEMPTS", "1",
                        "OFFICIAL_L1_GUARD_GOOD_FRUIT", "1",
                        "OFFICIAL_L1_DETOUR_GUARD_ENABLED", "true"));

        assertThat(config.intensity()).isEqualTo(Intensity.HIGH);
        assertThat(config.maxGuardAttempts()).isEqualTo(4);
        assertThat(config.maxTaskClaims()).isEqualTo(2);
        assertThat(config.guardGoodFruit()).isEqualTo(2);
        assertThat(config.detourGuardEnabled()).isFalse();
    }

    @Test
    void punisherProfileRaisesPressureWithoutRemovingCompletionGuardrails() {
        L1StrategyConfig config = L1StrategyConfig.builder()
                .intensity(Intensity.PUNISHER)
                .build();

        assertThat(config.maxGuardAttempts()).isGreaterThanOrEqualTo(3);
        assertThat(config.maxTaskClaims()).isGreaterThanOrEqualTo(2);
        assertThat(config.forcePassAfterRound()).isLessThanOrEqualTo(70);
        assertThat(config.minGoodFruitToGuard()).isGreaterThanOrEqualTo(config.guardGoodFruit());
    }
}
