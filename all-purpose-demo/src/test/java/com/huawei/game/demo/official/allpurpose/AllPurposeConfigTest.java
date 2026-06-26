package com.huawei.game.demo.official.allpurpose;

import static org.assertj.core.api.Assertions.assertThat;

import com.huawei.game.demo.official.allpurpose.client.GameClientConfig;
import com.huawei.game.demo.official.allpurpose.strategy.AllPurposeStrategyTables;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AllPurposeConfigTest {
    @Test
    void acceptsServerStylePositionalArguments() {
        GameClientConfig config = AllPurposeConfig.fromArgs(new String[]{"10042", "10.0.0.8", "31099"}, Map.of());

        assertThat(config.playerId()).isEqualTo(10042);
        assertThat(config.backendHost()).isEqualTo("10.0.0.8");
        assertThat(config.backendPort()).isEqualTo(31099);
        assertThat(config.playerName()).isEqualTo("all-purpose-demo");
    }

    @Test
    void acceptsAllPurposeStrategyEnvironmentOverrides() {
        AllPurposeConfig.RuntimeConfig config = AllPurposeConfig.runtimeFromArgs(new String[]{
                "--backend-host=127.0.0.2",
                "--backend-port=32001",
                "--player-id=77"
        }, Map.of(
                "ALL_PURPOSE_PROFILE", "aggressive",
                "ALL_PURPOSE_STRENGTH", "88",
                "ALL_PURPOSE_CONFIG", "/tmp/custom-all-purpose.json"
        ));

        assertThat(config.client().playerId()).isEqualTo(77);
        assertThat(config.client().backendHost()).isEqualTo("127.0.0.2");
        assertThat(config.client().backendPort()).isEqualTo(32001);
        assertThat(config.profile()).isEqualTo("aggressive");
        assertThat(config.requestedStrength()).isEqualTo(88);
        assertThat(config.strengthOverrideProvided()).isTrue();
        assertThat(config.configPath()).isEqualTo("/tmp/custom-all-purpose.json");
    }

    @Test
    void distinguishesDefaultStrengthFromExplicitStrengthOverride() {
        AllPurposeConfig.RuntimeConfig defaultProfileConfig = AllPurposeConfig.runtimeFromArgs(new String[]{}, Map.of(
                "ALL_PURPOSE_PROFILE", "contest-controller"
        ));
        AllPurposeConfig.RuntimeConfig explicitStrengthConfig = AllPurposeConfig.runtimeFromArgs(new String[]{}, Map.of(
                "ALL_PURPOSE_PROFILE", "contest-controller",
                "ALL_PURPOSE_STRENGTH", "100"
        ));

        assertThat(defaultProfileConfig.requestedStrength()).isEqualTo(100);
        assertThat(defaultProfileConfig.strengthOverrideProvided()).isFalse();
        assertThat(explicitStrengthConfig.requestedStrength()).isEqualTo(100);
        assertThat(explicitStrengthConfig.strengthOverrideProvided()).isTrue();
    }

    @Test
    void advancedRuntimeProfileUsesPresetStrengthUnlessStrengthIsExplicitlyProvided() {
        AllPurposeConfig.RuntimeConfig defaultAdvancedConfig = AllPurposeConfig.runtimeFromArgs(new String[]{}, Map.of(
                "ALL_PURPOSE_PROFILE", "advanced-full-rules"
        ));
        AllPurposeConfig.RuntimeConfig explicitAdvancedConfig = AllPurposeConfig.runtimeFromArgs(new String[]{}, Map.of(
                "ALL_PURPOSE_PROFILE", "advanced-full-rules",
                "ALL_PURPOSE_STRENGTH", "100"
        ));

        AllPurposeStrategyTables defaultAdvanced = AllPurposeStrategyTables.load(defaultAdvancedConfig.configPath(),
                defaultAdvancedConfig.profile(), defaultAdvancedConfig.requestedStrength(),
                defaultAdvancedConfig.strengthOverrideProvided());
        AllPurposeStrategyTables explicitAdvanced = AllPurposeStrategyTables.load(explicitAdvancedConfig.configPath(),
                explicitAdvancedConfig.profile(), explicitAdvancedConfig.requestedStrength(),
                explicitAdvancedConfig.strengthOverrideProvided());
        AllPurposeStrategyTables champion = AllPurposeStrategyTables.loadProfilePreset("", "winrate");

        assertThat(defaultAdvanced.strength()).isEqualTo(95);
        assertThat(defaultAdvanced.strength()).isLessThan(champion.strength());
        assertThat(explicitAdvanced.strength()).isEqualTo(100);
    }
}
