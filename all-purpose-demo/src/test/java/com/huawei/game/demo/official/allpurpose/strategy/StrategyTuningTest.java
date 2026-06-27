package com.huawei.game.demo.official.allpurpose.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class StrategyTuningTest {
    @Test
    void defaultWinrateProfileKeepsExistingChampionIntentAdjustments() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.loadDefault();
        StrategyTuning tuning = new StrategyTuning(tables);

        assertThat(tuning.fastDeliveryIntentAdjustment()).isEqualTo(10);
        assertThat(tuning.resourceControlIntentAdjustment()).isEqualTo(-4);
        assertThat(tuning.resourceControlAdjustedValue("ICE_BOX")).isEqualTo(tables.resourceValue("ICE_BOX") - 4);
    }

    @Test
    void usesOpponentSpecificIntentBiasesAndResourceValues() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-strategy-tuning", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "RUSH_COMEBACK": 28,
                    "RESOURCE_CONTROL": 16
                  },
                  "opponentProfileIntentBiases": {
                    "TASK_RACER": {
                      "RUSH_COMEBACK": 40,
                      "RESOURCE_CONTROL": 30
                    }
                  },
                  "opponentProfileResourceValues": {
                    "TASK_RACER": {
                      "ICE_BOX": 90
                    }
                  }
                }
                """);

        StrategyTuning tuning = new StrategyTuning(
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        assertThat(tuning.rushComebackIntentAdjustment(OpponentProfile.TASK_RACER)).isEqualTo(12);
        assertThat(tuning.rushComebackAdjustedClockRound(true, OpponentProfile.TASK_RACER)).isEqualTo(148);
        assertThat(tuning.resourceControlAdjustedValue("ICE_BOX", OpponentProfile.TASK_RACER)).isEqualTo(104);
    }
}
