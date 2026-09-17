package com.huawei.game.demo.official.allpurpose.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class AllPurposeStrategyTablesTest {
    private static final String PROFILE_IDLE = "idle-connection";
    private static final String PROFILE_BASELINE = "baseline-delivery";
    private static final String PROFILE_RESOURCE = "resource-runner";
    private static final String PROFILE_TASK = "task-racer";
    private static final String PROFILE_CONTEST = "contest-controller";
    private static final String PROFILE_FULL_RULES = "full-rules-runner";
    private static final String PROFILE_ADVANCED = "advanced-full-rules";

    @Test
    void loadsWinrateProfileAndStrengthFromDefaultTable() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.loadDefault();

        assertThat(tables.version()).isEqualTo("all-purpose-winrate-v4-water-tempo-counter");
        assertThat(tables.profile()).isEqualTo("winrate");
        assertThat(tables.strength()).isEqualTo(100);
        assertThat(tables.moduleEnabled("guard")).isTrue();
        assertThat(tables.objectiveWeight("winRate", 0)).isEqualTo(100);
        assertThat(tables.routeBias("WATER", "HEAVY_RAIN")).isZero();
        assertThat(tables.routeBias("ROAD", "HEAVY_RAIN")).isZero();
        assertThat(tables.contestCard("GATE", 1)).isEqualTo("BING_ZHENG");
        assertThat(tables.shouldBindBreakOrderForContest("GATE")).isTrue();
        assertThat(tables.resourceValue("FAST_HORSE")).isEqualTo(100);
        assertThat(tables.resourceValue("BOAT_RIGHT")).isEqualTo(10);
        assertThat(tables.threshold("squadClearMinAvailable", 0)).isEqualTo(2);
        assertThat(tables.threshold("obstacleForcedPassMinRound", 0)).isEqualTo(999);
        assertThat(tables.threshold("obstacleForcedPassMinFreshness", 0)).isEqualTo(101);
        assertThat(tables.threshold("intelUseMinRound", 0)).isEqualTo(999);
        assertThat(tables.threshold("intelScoutMaxDistance", 0)).isEqualTo(15);
        assertThat(tables.threshold("taskScoreDeliveryDiscountThreshold", 0)).isEqualTo(999);
        assertThat(tables.threshold("opponentPassiveNameTaskRacerTaskScore", 0)).isEqualTo(35);
    }

    @Test
    void externalJsonCanDisableModulesWithoutLosingFallbackTables() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.fromJson(JSON.parseObject("""
                {
                  "version": "safe-test",
                  "profile": "safe",
                  "strength": 35,
                  "modules": {
                    "guard": false,
                    "window": true
                  }
                }
                """));

        assertThat(tables.version()).isEqualTo("safe-test");
        assertThat(tables.profile()).isEqualTo("safe");
        assertThat(tables.strength()).isEqualTo(35);
        assertThat(tables.moduleEnabled("guard")).isFalse();
        assertThat(tables.moduleEnabled("window")).isTrue();
        assertThat(tables.routeBias("ROAD", "CLEAR")).isZero();
    }

    @Test
    void defaultTableProvidesSemanticCapabilityProfiles() {
        AllPurposeStrategyTables baseline = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_BASELINE);
        AllPurposeStrategyTables task = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_TASK);
        AllPurposeStrategyTables advanced = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_ADVANCED);

        assertThat(baseline.profile()).isEqualTo(PROFILE_BASELINE);
        assertThat(baseline.strength()).isLessThanOrEqualTo(20);
        assertThat(baseline.moduleEnabled("resource")).isFalse();
        assertThat(baseline.moduleEnabled("task")).isFalse();
        assertThat(baseline.moduleEnabled("guard")).isFalse();
        assertThat(baseline.moduleEnabled("window")).isFalse();

        assertThat(task.profile()).isEqualTo(PROFILE_TASK);
        assertThat(task.moduleEnabled("resource")).isTrue();
        assertThat(task.moduleEnabled("task")).isTrue();
        assertThat(task.moduleEnabled("guard")).isFalse();

        assertThat(advanced.profile()).isEqualTo(PROFILE_ADVANCED);
        assertThat(advanced.strength()).isGreaterThan(task.strength());
        assertThat(advanced.strength()).isLessThan(100);
        assertThat(advanced.moduleEnabled("resource")).isTrue();
        assertThat(advanced.moduleEnabled("task")).isTrue();
        assertThat(advanced.moduleEnabled("guard")).isTrue();
        assertThat(advanced.moduleEnabled("rush")).isTrue();
    }

    @Test
    void l0AliasLoadsIdleConnectionProfile() {
        AllPurposeStrategyTables l0 = AllPurposeStrategyTables.loadProfilePreset("", "l0");

        assertThat(l0.profile()).isEqualTo("l0");
        assertThat(l0.strength()).isZero();
        assertThat(l0.moduleEnabled("resource")).isFalse();
        assertThat(l0.moduleEnabled("task")).isFalse();
        assertThat(l0.moduleEnabled("guard")).isFalse();
        assertThat(l0.moduleEnabled("window")).isFalse();
        assertThat(l0.moduleEnabled("squad")).isFalse();
        assertThat(l0.moduleEnabled("rush")).isFalse();
    }

    @Test
    void packagedSemanticProfilesAreSelfContainedCapabilityDefinitions() throws Exception {
        try (InputStream input = AllPurposeStrategyTables.class
                .getResourceAsStream("/strategy/all-purpose-winrate.json")) {
            assertThat(input).isNotNull();
            JSONObject profiles = JSON.parseObject(new String(input.readAllBytes(), StandardCharsets.UTF_8))
                    .getJSONObject("profiles");

            for (String profile : List.of(PROFILE_IDLE, PROFILE_BASELINE, PROFILE_RESOURCE, PROFILE_TASK,
                    PROFILE_CONTEST, PROFILE_FULL_RULES, PROFILE_ADVANCED)) {
                JSONObject definition = profiles.getJSONObject(profile);
                assertThat(definition).as(profile).isNotNull();
                assertThat(definition.containsKey("extends")).as(profile).isFalse();
                assertThat(definition).as(profile).containsKeys("strength", "modules", "intentBiases");
            }
        }
    }

    @Test
    void explicitStrengthOverrideCanRaiseCapabilityProfileWithoutChangingDefaultPresetStrength() {
        AllPurposeStrategyTables defaultContest = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_CONTEST);
        AllPurposeStrategyTables tunedContest = AllPurposeStrategyTables.load("", PROFILE_CONTEST, 100, true);

        assertThat(defaultContest.profile()).isEqualTo(PROFILE_CONTEST);
        assertThat(defaultContest.strength()).isEqualTo(75);
        assertThat(tunedContest.profile()).isEqualTo(PROFILE_CONTEST);
        assertThat(tunedContest.strength()).isEqualTo(100);
        assertThat(tunedContest.moduleEnabled("rush")).isFalse();
    }

    @Test
    void advancedProfileDefaultsBelowChampionStrengthUnlessStrengthOverrideIsExplicit() {
        AllPurposeStrategyTables champion = AllPurposeStrategyTables.loadProfilePreset("", "winrate");
        AllPurposeStrategyTables defaultAdvanced = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_ADVANCED);
        AllPurposeStrategyTables advancedWithStrengthOverride = AllPurposeStrategyTables.load("", PROFILE_ADVANCED, 100, true);

        assertThat(champion.profile()).isEqualTo("winrate");
        assertThat(champion.strength()).isEqualTo(100);
        assertThat(defaultAdvanced.profile()).isEqualTo(PROFILE_ADVANCED);
        assertThat(defaultAdvanced.strength()).isEqualTo(95);
        assertThat(defaultAdvanced.strength()).isLessThan(champion.strength());
        assertThat(advancedWithStrengthOverride.profile()).isEqualTo(PROFILE_ADVANCED);
        assertThat(advancedWithStrengthOverride.strength()).isEqualTo(100);
    }

    @Test
    void profilePresetLoaderMakesAdvancedDefaultStrengthExplicit() {
        AllPurposeStrategyTables champion = AllPurposeStrategyTables.loadProfilePreset("", "winrate");
        AllPurposeStrategyTables defaultAdvanced = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_ADVANCED);

        assertThat(champion.strength()).isEqualTo(100);
        assertThat(defaultAdvanced.strength()).isEqualTo(95);
        assertThat(defaultAdvanced.strength()).isLessThan(champion.strength());
    }

    @Test
    void fullRulesProfileKeepsFullRulesButUsesLowerChampionAggressionThanWinrate() {
        AllPurposeStrategyTables winrate = AllPurposeStrategyTables.loadProfilePreset("", "winrate");
        AllPurposeStrategyTables fullRules = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_FULL_RULES);
        AllPurposeStrategyTables advanced = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_ADVANCED);

        assertThat(fullRules.profile()).isEqualTo(PROFILE_FULL_RULES);
        assertThat(fullRules.moduleEnabled("resource")).isTrue();
        assertThat(fullRules.moduleEnabled("task")).isTrue();
        assertThat(fullRules.moduleEnabled("guard")).isTrue();
        assertThat(fullRules.moduleEnabled("window")).isTrue();
        assertThat(fullRules.moduleEnabled("squad")).isTrue();
        assertThat(fullRules.moduleEnabled("rush")).isTrue();
        assertThat(fullRules.strength()).isLessThan(advanced.strength());
        assertThat(fullRules.strength()).isLessThan(winrate.strength());

        assertThat(fullRules.threshold("championWaterTaskChainDetourBudget", 0))
                .isGreaterThan(winrate.threshold("championWaterTaskChainDetourBudget", 0));
        assertThat(fullRules.threshold("championWaterTempoLockRounds", 0))
                .isGreaterThan(winrate.threshold("championWaterTempoLockRounds", 0));
        assertThat(fullRules.threshold("rushDeliveryClockRound", 0))
                .isGreaterThan(winrate.threshold("rushDeliveryClockRound", 0));
        assertThat(fullRules.threshold("rushDeliveryDistanceCost", 0))
                .isGreaterThan(winrate.threshold("rushDeliveryDistanceCost", 0));
        assertThat(fullRules.threshold("rushProtectFreshness", 0))
                .isLessThan(winrate.threshold("rushProtectFreshness", 0));
    }

    @Test
    void capabilityProfilesUseFineGrainedIntentAndThresholdMatrix() {
        AllPurposeStrategyTables winrate = AllPurposeStrategyTables.loadProfilePreset("", "winrate");
        AllPurposeStrategyTables baseline = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_BASELINE);
        AllPurposeStrategyTables resource = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_RESOURCE);
        AllPurposeStrategyTables task = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_TASK);
        AllPurposeStrategyTables contest = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_CONTEST);
        AllPurposeStrategyTables fullRules = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_FULL_RULES);
        AllPurposeStrategyTables advanced = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_ADVANCED);

        assertThat(baseline.intentBias(StrategyIntent.FAST_DELIVERY))
                .isGreaterThan(resource.intentBias(StrategyIntent.FAST_DELIVERY));
        assertThat(baseline.intentBias(StrategyIntent.RESOURCE_CONTROL))
                .isLessThan(resource.intentBias(StrategyIntent.RESOURCE_CONTROL));
        assertThat(resource.intentBias(StrategyIntent.RESOURCE_CONTROL))
                .isGreaterThan(task.intentBias(StrategyIntent.RESOURCE_CONTROL));
        assertThat(task.intentBias(StrategyIntent.TASK_CAP_PUSH))
                .isGreaterThan(resource.intentBias(StrategyIntent.TASK_CAP_PUSH));
        assertThat(contest.intentBias(StrategyIntent.GUARD_PRESSURE))
                .isGreaterThan(task.intentBias(StrategyIntent.GUARD_PRESSURE));
        assertThat(contest.intentBias(StrategyIntent.BOUNTY_CHASE))
                .isGreaterThan(task.intentBias(StrategyIntent.BOUNTY_CHASE));
        assertThat(fullRules.intentBias(StrategyIntent.RUSH_COMEBACK))
                .isGreaterThan(contest.intentBias(StrategyIntent.RUSH_COMEBACK));
        assertThat(advanced.intentBias(StrategyIntent.CONTEST_DOMINANCE))
                .isGreaterThan(fullRules.intentBias(StrategyIntent.CONTEST_DOMINANCE));
        assertThat(advanced.intentBias(StrategyIntent.CONTEST_DOMINANCE))
                .isLessThan(winrate.intentBias(StrategyIntent.CONTEST_DOMINANCE));

        assertThat(fullRules.threshold("championWaterTaskChainDetourBudget", 0))
                .isLessThan(advanced.threshold("championWaterTaskChainDetourBudget", 0));
        assertThat(advanced.threshold("championWaterTaskChainDetourBudget", 0))
                .isGreaterThan(winrate.threshold("championWaterTaskChainDetourBudget", 0));
        assertThat(fullRules.threshold("rushDeliveryClockRound", 0))
                .isGreaterThan(advanced.threshold("rushDeliveryClockRound", 0));
        assertThat(advanced.threshold("rushDeliveryClockRound", 0))
                .isGreaterThan(winrate.threshold("rushDeliveryClockRound", 0));
        assertThat(contest.threshold("squadWeakenMinAvailable", 0))
                .isGreaterThan(fullRules.threshold("squadWeakenMinAvailable", 0));
        assertThat(advanced.threshold("squadWeakenMinAvailable", 0))
                .isEqualTo(winrate.threshold("squadWeakenMinAvailable", 0));
        assertThat(contest.threshold("squadReinforceMaxDefense", 0))
                .isGreaterThan(fullRules.threshold("squadReinforceMaxDefense", 0));
        assertThat(task.threshold("xianGongFreshness", 0))
                .isGreaterThan(contest.threshold("xianGongFreshness", 0));
        assertThat(contest.threshold("xianGongFreshness", 0))
                .isGreaterThan(fullRules.threshold("xianGongFreshness", 0));
        assertThat(fullRules.threshold("xianGongFreshness", 0))
                .isGreaterThan(advanced.threshold("xianGongFreshness", 0));
        assertThat(advanced.threshold("xianGongFreshness", 0))
                .isEqualTo(winrate.threshold("xianGongFreshness", 0));
    }

    @Test
    void externalJsonCanDefineFineGrainedCapabilityProfileOverrides() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profiles", ".json");
        Files.writeString(tuningFile, """
                {
                  "version": "profile-test",
                  "profile": "winrate",
                  "strength": 100,
                  "profiles": {
                    "resource-runner": {
                      "strength": 35,
                      "modules": {
                        "resource": true,
                        "task": false,
                        "guard": false,
                        "window": false,
                        "rush": false
                      },
                      "thresholds": {
                        "minResourceValue": 75
                      }
                    }
                  }
                }
                """);

        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), PROFILE_RESOURCE, 100);

        assertThat(tables.profile()).isEqualTo(PROFILE_RESOURCE);
        assertThat(tables.strength()).isEqualTo(35);
        assertThat(tables.moduleEnabled("resource")).isTrue();
        assertThat(tables.moduleEnabled("task")).isFalse();
        assertThat(tables.moduleEnabled("window")).isFalse();
        assertThat(tables.threshold("minResourceValue", 0)).isEqualTo(75);
        assertThat(tables.routeBias("ROAD", "CLEAR")).isZero();
    }

    @Test
    void externalJsonCanDefineProfileExtendingCapabilityPreset() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-extends", ".json");
        Files.writeString(tuningFile, """
                {
                  "version": "profile-extends-test",
                  "profiles": {
                    "custom-task-racer": {
                      "extends": "task-racer",
                      "strength": 58,
                      "thresholds": {
                        "xianGongFreshness": 88
                      }
                    }
                  }
                }
                """);

        AllPurposeStrategyTables task = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_TASK);
        AllPurposeStrategyTables custom = AllPurposeStrategyTables.loadProfilePreset(tuningFile.toString(),
                "custom-task-racer");

        assertThat(custom.profile()).isEqualTo("custom-task-racer");
        assertThat(custom.strength()).isEqualTo(58);
        assertThat(custom.moduleEnabled("resource")).isEqualTo(task.moduleEnabled("resource"));
        assertThat(custom.moduleEnabled("task")).isEqualTo(task.moduleEnabled("task"));
        assertThat(custom.moduleEnabled("guard")).isEqualTo(task.moduleEnabled("guard"));
        assertThat(custom.moduleEnabled("rush")).isEqualTo(task.moduleEnabled("rush"));
        assertThat(custom.intentBias(StrategyIntent.TASK_CAP_PUSH))
                .isEqualTo(task.intentBias(StrategyIntent.TASK_CAP_PUSH));
        assertThat(custom.threshold("xianGongFreshness", 0)).isEqualTo(88);
    }

    @Test
    void externalJsonCanTuneOpponentProfileBehaviorThresholds() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-opponent-profile", ".json");
        Files.writeString(tuningFile, """
                {
                  "version": "profile-threshold-test",
                  "thresholds": {
                    "opponentTaskRacerTaskScore": 50,
                    "opponentResourceInventoryCount": 3
                  }
                }
                """);

        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);

        assertThat(tables.classifyOpponent(opponentWithTaskScore(35))).isEqualTo(OpponentProfile.UNKNOWN);
        assertThat(tables.classifyOpponent(opponentWithTaskScore(50))).isEqualTo(OpponentProfile.TASK_RACER);
        assertThat(tables.classifyOpponent(opponentWithResourceCount(2))).isEqualTo(OpponentProfile.UNKNOWN);
        assertThat(tables.classifyOpponent(opponentWithResourceCount(3))).isEqualTo(OpponentProfile.RESOURCE_ROUTE);
    }

    @Test
    void externalJsonCanTunePassiveFinisherBehaviorThresholds() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-passive-profile", ".json");
        Files.writeString(tuningFile, """
                {
                  "version": "passive-profile-threshold-test",
                  "thresholds": {
                    "opponentPassiveTaskScoreMax": -1
                  }
                }
                """);

        AllPurposeStrategyTables defaults = AllPurposeStrategyTables.loadProfilePreset("", "winrate");
        AllPurposeStrategyTables tuned = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);

        assertThat(defaults.classifyOpponent(opponentVerifiedWithLowSideActivity()))
                .isEqualTo(OpponentProfile.PASSIVE_FINISHER);
        assertThat(tuned.classifyOpponent(opponentVerifiedWithLowSideActivity()))
                .isEqualTo(OpponentProfile.UNKNOWN);
    }

    @Test
    void externalJsonCanTunePassiveNameTaskRacePromotionThreshold() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-passive-name-threshold", ".json");
        Files.writeString(tuningFile, """
                {
                  "version": "passive-name-threshold-test",
                  "thresholds": {
                    "opponentPassiveNameTaskRacerTaskScore": 31
                  }
                }
                """);

        AllPurposeStrategyTables defaults = AllPurposeStrategyTables.loadProfilePreset("", "winrate");
        AllPurposeStrategyTables tuned = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);

        assertThat(defaults.classifyOpponent(opponentNamedWithTaskScore("baseline-finisher-9101", 30)))
                .isEqualTo(OpponentProfile.PASSIVE_FINISHER);
        assertThat(tuned.classifyOpponent(opponentNamedWithTaskScore("baseline-finisher-9101", 31)))
                .isEqualTo(OpponentProfile.TASK_RACER);
    }

    @Test
    void externalJsonCanTuneOpponentProfileNameHintsWithoutCodeChanges() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-opponent-hints", ".json");
        Files.writeString(tuningFile, """
                {
                  "version": "profile-hint-test",
                  "opponentProfileHints": {
                    "TASK_RACER": ["tempo-drone"],
                    "COMBAT_CONTROLLER": ["fortress"]
                  }
                }
                """);

        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);

        assertThat(tables.classifyOpponent(opponentNamed("tempo-drone-v2"))).isEqualTo(OpponentProfile.TASK_RACER);
        assertThat(tables.classifyOpponent(opponentNamed("fortress-beta"))).isEqualTo(OpponentProfile.COMBAT_CONTROLLER);
    }

    @Test
    void defaultDockWindowConservatismIsProfileConfigurable() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.loadProfilePreset("", "winrate");

        assertThat(tables.profileBehaviorEnabled("conserveDockWindowSpend", OpponentProfile.PASSIVE_FINISHER))
                .isTrue();
        assertThat(tables.profileBehaviorEnabled("conserveDockWindowSpend", OpponentProfile.RESOURCE_ROUTE))
                .isTrue();
        assertThat(tables.profileBehaviorEnabled("conserveDockWindowSpend", OpponentProfile.ADVANCED_FULL_RULES))
                .isFalse();
        assertThat(tables.profileBehaviorEnabled("conserveDockWindowSpend", OpponentProfile.CHAMPION))
                .isFalse();
    }

    @Test
    void defaultTaskRacePressureIsProfileConfigurable() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.loadProfilePreset("", "winrate");

        assertThat(tables.profileBehaviorEnabled("taskRacePressure", OpponentProfile.TASK_RACER)).isTrue();
        assertThat(tables.profileBehaviorEnabled("taskRacePressure", OpponentProfile.ADVANCED_FULL_RULES)).isTrue();
        assertThat(tables.profileBehaviorEnabled("taskRacePressure", OpponentProfile.CHAMPION)).isTrue();
        assertThat(tables.profileBehaviorEnabled("taskRacePressure", OpponentProfile.WATER_TASK_RACER)).isTrue();
        assertThat(tables.profileBehaviorEnabled("taskRacePressure", OpponentProfile.COMBAT_CONTROLLER)).isFalse();
        assertThat(tables.profileBehaviorEnabled("taskRacePressure", OpponentProfile.RESOURCE_ROUTE)).isFalse();
    }

    @Test
    void defaultWaterTempoProtectionIsProfileConfigurable() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.loadProfilePreset("", "winrate");

        assertThat(tables.profileBehaviorEnabled("waterTempoProtection", OpponentProfile.CHAMPION)).isTrue();
        assertThat(tables.profileBehaviorEnabled("waterTempoProtection", OpponentProfile.ADVANCED_FULL_RULES)).isTrue();
        assertThat(tables.profileBehaviorEnabled("waterTempoProtection", OpponentProfile.WATER_TASK_RACER)).isTrue();
        assertThat(tables.profileBehaviorEnabled("waterTempoProtection", OpponentProfile.TASK_RACER)).isFalse();
        assertThat(tables.profileBehaviorEnabled("waterTempoProtection", OpponentProfile.COMBAT_CONTROLLER)).isFalse();
    }

    @Test
    void waterTaskRacerProfileKeepsWaterContestBiasesByDefault() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.loadProfilePreset("", "winrate");

        assertThat(tables.profileBehaviorEnabled("avoidRemoteWaterTaskChain",
                OpponentProfile.WATER_TASK_RACER)).isFalse();
        assertThat(tables.profileBehaviorEnabled("penalizeWaterRoute",
                OpponentProfile.WATER_TASK_RACER)).isFalse();
        assertThat(tables.thresholdFor(OpponentProfile.WATER_TASK_RACER,
                "waterTaskRouteBonus", 0)).isGreaterThanOrEqualTo(10);
        assertThat(tables.thresholdFor(OpponentProfile.WATER_TASK_RACER,
                "championWaterTaskChainDetourBudget", 0)).isGreaterThanOrEqualTo(45);
    }

    @Test
    void defaultMirrorWindowCounterIsProfileConfigurable() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.loadProfilePreset("", "winrate");

        assertThat(tables.profileBehaviorEnabled("counterMirroredWindow", OpponentProfile.COMBAT_CONTROLLER)).isTrue();
        assertThat(tables.profileBehaviorEnabled("counterMirroredWindow", OpponentProfile.WATER_TASK_RACER)).isTrue();
        assertThat(tables.profileBehaviorEnabled("counterMirroredWindow", OpponentProfile.ADVANCED_FULL_RULES)).isTrue();
        assertThat(tables.profileBehaviorEnabled("counterMirroredWindow", OpponentProfile.CHAMPION)).isTrue();
        assertThat(tables.profileBehaviorEnabled("counterMirroredWindow", OpponentProfile.PASSIVE_FINISHER)).isFalse();
    }

    @Test
    void capabilityProfilesCanNarrowHighCapabilityProfileBehaviors() {
        AllPurposeStrategyTables winrate = AllPurposeStrategyTables.loadProfilePreset("", "winrate");
        AllPurposeStrategyTables task = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_TASK);
        AllPurposeStrategyTables contest = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_CONTEST);
        AllPurposeStrategyTables advanced = AllPurposeStrategyTables.loadProfilePreset("", PROFILE_ADVANCED);

        assertThat(winrate.profileBehaviorEnabled("counterMirroredWindow", OpponentProfile.COMBAT_CONTROLLER))
                .isTrue();
        assertThat(task.moduleEnabled("window")).isTrue();
        assertThat(task.profileBehaviorEnabled("counterMirroredWindow", OpponentProfile.COMBAT_CONTROLLER))
                .isFalse();
        assertThat(contest.profileBehaviorEnabled("counterMirroredWindow", OpponentProfile.COMBAT_CONTROLLER))
                .isTrue();
        assertThat(advanced.profileBehaviorEnabled("counterMirroredWindow", OpponentProfile.ADVANCED_FULL_RULES))
                .isTrue();
    }

    @Test
    void externalJsonCanTuneThresholdsForSpecificOpponentProfiles() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-opponent-thresholds", ".json");
        Files.writeString(tuningFile, """
                {
                  "opponentProfileThresholds": {
                    "CHAMPION": {
                      "championWaterTaskChainDetourBudget": 0
                    }
                  }
                }
                """);

        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);

        assertThat(tables.threshold("championWaterTaskChainDetourBudget", 0)).isEqualTo(45);
        assertThat(tables.thresholdFor(OpponentProfile.CHAMPION,
                "championWaterTaskChainDetourBudget", 120)).isZero();
        assertThat(tables.thresholdFor(OpponentProfile.TASK_RACER,
                "championWaterTaskChainDetourBudget", 45)).isEqualTo(45);
    }

    @Test
    void externalJsonCanTuneRouteBiasesForSpecificOpponentProfiles() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-opponent-route-biases", ".json");
        Files.writeString(tuningFile, """
                {
                  "routeBiases": {
                    "WATER#CLEAR": 0
                  },
                  "opponentProfileRouteBiases": {
                    "TASK_RACER": {
                      "WATER#CLEAR": 80,
                      "ROAD#CLEAR": -10
                    }
                  }
                }
                """);

        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);

        assertThat(tables.routeBias("WATER", "CLEAR")).isZero();
        assertThat(tables.routeBiasFor(OpponentProfile.TASK_RACER, "WATER", "CLEAR")).isEqualTo(80);
        assertThat(tables.routeBiasFor(OpponentProfile.TASK_RACER, "ROAD", "CLEAR")).isEqualTo(-10);
        assertThat(tables.routeBiasFor(OpponentProfile.RESOURCE_ROUTE, "WATER", "CLEAR")).isZero();
    }

    @Test
    void externalJsonCanTuneContestCardsForSpecificOpponentProfiles() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-opponent-contest-cards", ".json");
        Files.writeString(tuningFile, """
                {
                  "contestCards": {
                    "GATE": ["BING_ZHENG"]
                  },
                  "opponentProfileContestCards": {
                    "COMBAT_CONTROLLER": {
                      "GATE": ["YAN_DIE"],
                      "RESOURCE": ["QIANG_XING"]
                    }
                  }
                }
                """);

        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);

        assertThat(tables.contestCard("GATE", 1)).isEqualTo("BING_ZHENG");
        assertThat(tables.contestCardFor(OpponentProfile.COMBAT_CONTROLLER, "GATE", 1)).isEqualTo("YAN_DIE");
        assertThat(tables.contestCardFor(OpponentProfile.COMBAT_CONTROLLER, "RESOURCE", 1)).isEqualTo("QIANG_XING");
        assertThat(tables.contestCardFor(OpponentProfile.TASK_RACER, "GATE", 1)).isEqualTo("BING_ZHENG");
    }

    @Test
    void externalJsonCanTuneResourceValuesForSpecificOpponentProfiles() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-opponent-resource-values", ".json");
        Files.writeString(tuningFile, """
                {
                  "resourceValues": {
                    "ICE_BOX": 10,
                    "FAST_HORSE": 100
                  },
                  "opponentProfileResourceValues": {
                    "RESOURCE_ROUTE": {
                      "ICE_BOX": 90
                    }
                  }
                }
                """);

        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);

        assertThat(tables.resourceValue("ICE_BOX")).isEqualTo(10);
        assertThat(tables.resourceValueFor(OpponentProfile.RESOURCE_ROUTE, "ICE_BOX")).isEqualTo(90);
        assertThat(tables.resourceValueFor(OpponentProfile.TASK_RACER, "ICE_BOX")).isEqualTo(10);
        assertThat(tables.resourceValueFor(OpponentProfile.RESOURCE_ROUTE, "FAST_HORSE")).isEqualTo(100);
    }

    @Test
    void externalJsonCanTuneTaskBonusesForSpecificOpponentProfiles() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-opponent-task-bonuses", ".json");
        Files.writeString(tuningFile, """
                {
                  "taskBonuses": {
                    "CLAIM_TASK": -40,
                    "STATION_PROCESS": 10
                  },
                  "opponentProfileTaskBonuses": {
                    "TASK_RACER": {
                      "CLAIM_TASK": 80
                    }
                  }
                }
                """);

        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);

        assertThat(tables.taskProcessTypeBonus("CLAIM_TASK")).isEqualTo(-40);
        assertThat(tables.taskProcessTypeBonusFor(OpponentProfile.TASK_RACER, "CLAIM_TASK")).isEqualTo(80);
        assertThat(tables.taskProcessTypeBonusFor(OpponentProfile.RESOURCE_ROUTE, "CLAIM_TASK")).isEqualTo(-40);
        assertThat(tables.taskProcessTypeBonusFor(OpponentProfile.TASK_RACER, "STATION_PROCESS")).isEqualTo(32);
        assertThat(tables.taskProcessTypeBonusFor(OpponentProfile.RESOURCE_ROUTE, "STATION_PROCESS")).isEqualTo(10);
    }

    @Test
    void externalJsonCanTuneSingleStrategyEntriesWithoutDroppingDefaultTables() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-partial-strategy", ".json");
        Files.writeString(tuningFile, """
                {
                  "version": "partial-strategy-test",
                  "thresholds": {
                    "opponentTaskRacerTaskScore": 50
                  },
                  "resourceValues": {
                    "ICE_BOX": 10
                  },
                  "taskBonuses": {
                    "CLAIM_TASK": 99
                  },
                  "contestCards": {
                    "GATE": ["XIAN_GONG"]
                  }
                }
                """);

        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);

        assertThat(tables.threshold("opponentTaskRacerTaskScore", 0)).isEqualTo(50);
        assertThat(tables.threshold("championWaterTaskChainDetourBudget", 0)).isEqualTo(45);
        assertThat(tables.resourceValue("ICE_BOX")).isEqualTo(10);
        assertThat(tables.resourceValue("FAST_HORSE")).isEqualTo(100);
        assertThat(tables.taskProcessTypeBonus("CLAIM_TASK")).isEqualTo(99);
        assertThat(tables.taskProcessTypeBonus("STATION_PROCESS")).isEqualTo(10);
        assertThat(tables.contestCard("GATE", 1)).isEqualTo("XIAN_GONG");
        assertThat(tables.contestCard("RESOURCE", 1)).isEqualTo("YAN_DIE");
        assertThat(tables.routeBias("WATER", "CLEAR"))
                .isEqualTo(AllPurposeStrategyTables.loadDefault().routeBias("WATER", "CLEAR"));
    }

    private static com.alibaba.fastjson.JSONObject opponentWithTaskScore(int taskScore) {
        com.alibaba.fastjson.JSONObject player = baseUnknownOpponent();
        player.put("taskScore", taskScore);
        return player;
    }

    private static com.alibaba.fastjson.JSONObject opponentWithResourceCount(int count) {
        com.alibaba.fastjson.JSONObject player = baseUnknownOpponent();
        player.put("resources", JSON.parseObject("""
                {
                  "ICE_BOX": %d
                }
                """.formatted(count)));
        return player;
    }

    private static com.alibaba.fastjson.JSONObject opponentVerifiedWithLowSideActivity() {
        com.alibaba.fastjson.JSONObject player = baseUnknownOpponent();
        player.put("verified", true);
        return player;
    }

    private static com.alibaba.fastjson.JSONObject baseUnknownOpponent() {
        return JSON.parseObject("""
                {
                  "playerName": "unknown-runner",
                  "taskScore": 0,
                  "guardActionPoint": 0,
                  "squadAvailable": 8,
                  "squadInFlight": 0,
                  "rushTacticUsedCount": 0,
                  "resources": {}
                }
                """);
    }

    private static com.alibaba.fastjson.JSONObject opponentNamed(String name) {
        com.alibaba.fastjson.JSONObject player = baseUnknownOpponent();
        player.put("playerName", name);
        return player;
    }

    private static com.alibaba.fastjson.JSONObject opponentNamedWithTaskScore(String name, int taskScore) {
        com.alibaba.fastjson.JSONObject player = opponentNamed(name);
        player.put("taskScore", taskScore);
        return player;
    }
}
