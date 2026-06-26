package com.huawei.game.demo.official.tier.l5.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class L5StrategyConfigTest {
    @Test
    void defaultsApplyRaisedPressureAgainstGeneratedDemos() {
        L5StrategyConfig config = L5StrategyConfig.defaultConfig();

        assertThat(config.intensity()).isEqualTo(Intensity.NORMAL);
        assertThat(config.keyGuardNodes()).containsExactly("S03", "S07", "S10", "S11", "S13", "S14");
        assertThat(config.maxGuardAttempts()).isEqualTo(5);
        assertThat(config.guardGoodFruit()).isEqualTo(1);
        assertThat(config.minGoodFruitToGuard()).isEqualTo(2);
        assertThat(config.maxTaskClaims()).isEqualTo(6);
        assertThat(config.forcePassAfterRound()).isEqualTo(45);
        assertThat(config.detourGuardEnabled()).isTrue();
    }

    @Test
    void commandLineOverridesEnvironmentForIntensityAndThresholds() {
        L5StrategyConfig config = L5StrategyConfig.fromArgs(
                new String[] {
                        "--intensity=HIGH",
                        "--max-guard-attempts=4",
                        "--max-task-claims=2",
                        "--guard-good-fruit=2",
                        "--detour-guard-enabled=false"
                },
                Map.of(
                        "OFFICIAL_L5_INTENSITY", "LOW",
                        "OFFICIAL_L5_MAX_GUARD_ATTEMPTS", "1",
                        "OFFICIAL_L5_GUARD_GOOD_FRUIT", "1",
                        "OFFICIAL_L5_DETOUR_GUARD_ENABLED", "true"));

        assertThat(config.intensity()).isEqualTo(Intensity.HIGH);
        assertThat(config.maxGuardAttempts()).isEqualTo(4);
        assertThat(config.maxTaskClaims()).isEqualTo(2);
        assertThat(config.guardGoodFruit()).isEqualTo(2);
        assertThat(config.detourGuardEnabled()).isFalse();
    }

    @Test
    void punisherProfileRaisesPressureWithoutRemovingCompletionGuardrails() {
        L5StrategyConfig config = L5StrategyConfig.builder()
                .intensity(Intensity.PUNISHER)
                .build();

        assertThat(config.maxGuardAttempts()).isGreaterThanOrEqualTo(3);
        assertThat(config.maxTaskClaims()).isGreaterThanOrEqualTo(2);
        assertThat(config.forcePassAfterRound()).isLessThanOrEqualTo(70);
        assertThat(config.minGoodFruitToGuard()).isGreaterThanOrEqualTo(config.guardGoodFruit());
    }
}
