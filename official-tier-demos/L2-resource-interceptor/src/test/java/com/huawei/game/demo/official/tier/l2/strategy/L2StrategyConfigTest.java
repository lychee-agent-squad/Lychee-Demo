package com.huawei.game.demo.official.tier.l2.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class L2StrategyConfigTest {
    @Test
    void defaultsApplyRaisedPressureAgainstGeneratedDemos() {
        L2StrategyConfig config = L2StrategyConfig.defaultConfig();

        assertThat(config.intensity()).isEqualTo(Intensity.NORMAL);
        assertThat(config.keyGuardNodes()).containsExactly("S03", "S07", "S10", "S11", "S13", "S14");
        assertThat(config.maxGuardAttempts()).isEqualTo(3);
        assertThat(config.guardGoodFruit()).isEqualTo(1);
        assertThat(config.minGoodFruitToGuard()).isEqualTo(2);
        assertThat(config.maxTaskClaims()).isEqualTo(3);
        assertThat(config.forcePassAfterRound()).isEqualTo(60);
        assertThat(config.detourGuardEnabled()).isTrue();
    }

    @Test
    void commandLineOverridesEnvironmentForIntensityAndThresholds() {
        L2StrategyConfig config = L2StrategyConfig.fromArgs(
                new String[] {
                        "--intensity=HIGH",
                        "--max-guard-attempts=4",
                        "--max-task-claims=2",
                        "--guard-good-fruit=2",
                        "--detour-guard-enabled=false"
                },
                Map.of(
                        "OFFICIAL_L2_INTENSITY", "LOW",
                        "OFFICIAL_L2_MAX_GUARD_ATTEMPTS", "1",
                        "OFFICIAL_L2_GUARD_GOOD_FRUIT", "1",
                        "OFFICIAL_L2_DETOUR_GUARD_ENABLED", "true"));

        assertThat(config.intensity()).isEqualTo(Intensity.HIGH);
        assertThat(config.maxGuardAttempts()).isEqualTo(4);
        assertThat(config.maxTaskClaims()).isEqualTo(2);
        assertThat(config.guardGoodFruit()).isEqualTo(2);
        assertThat(config.detourGuardEnabled()).isFalse();
    }

    @Test
    void punisherProfileRaisesPressureWithoutRemovingCompletionGuardrails() {
        L2StrategyConfig config = L2StrategyConfig.builder()
                .intensity(Intensity.PUNISHER)
                .build();

        assertThat(config.maxGuardAttempts()).isGreaterThanOrEqualTo(3);
        assertThat(config.maxTaskClaims()).isGreaterThanOrEqualTo(2);
        assertThat(config.forcePassAfterRound()).isLessThanOrEqualTo(70);
        assertThat(config.minGoodFruitToGuard()).isGreaterThanOrEqualTo(config.guardGoodFruit());
    }
}
