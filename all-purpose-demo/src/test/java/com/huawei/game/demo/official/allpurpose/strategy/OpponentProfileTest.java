package com.huawei.game.demo.official.allpurpose.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class OpponentProfileTest {
    @Test
    void classifiesOpponentNamesIntoStrategyProfiles() {
        assertThat(classify("finish-runner", 0, 0)).isEqualTo(OpponentProfile.PASSIVE_FINISHER);
        assertThat(classify("resource-route", 0, 0)).isEqualTo(OpponentProfile.RESOURCE_ROUTE);
        assertThat(classify("score-raider", 20, 0)).isEqualTo(OpponentProfile.TASK_RACER);
        assertThat(classify("contest-controller", 0, 2)).isEqualTo(OpponentProfile.COMBAT_CONTROLLER);
        assertThat(classify("advanced-full-rules", 30, 1)).isEqualTo(OpponentProfile.ADVANCED_FULL_RULES);
        assertThat(classify("champion-planner", 50, 3)).isEqualTo(OpponentProfile.CHAMPION);
    }

    @Test
    void classifiesOfficialAdvancedTierNamesBelowChampionStrength() {
        assertThat(classify("grandmaster-planner", 20, 1)).isEqualTo(OpponentProfile.ADVANCED_FULL_RULES);
        assertThat(classify("leaderboard-champion", 20, 1)).isEqualTo(OpponentProfile.ADVANCED_FULL_RULES);
        assertThat(classify("full-rules-champion-planner", 20, 1)).isEqualTo(OpponentProfile.ADVANCED_FULL_RULES);
    }

    @Test
    void taskRacerBehaviorSurvivesDefaultGuardPointsAndHighTaskScore() {
        assertThat(classify("score-raider-9103", 120, 4)).isEqualTo(OpponentProfile.TASK_RACER);
    }

    @Test
    void weakTaskScoreDoesNotPromotePassiveTierNameToTaskRacer() {
        assertThat(classify("baseline-finisher-9101", 30, 0)).isEqualTo(OpponentProfile.PASSIVE_FINISHER);
        assertThat(classify("baseline-passive", 30, 0)).isEqualTo(OpponentProfile.PASSIVE_FINISHER);
    }

    @Test
    void zeroSquadAvailabilityDoesNotPromotePassiveTierNameToCombatController() {
        JSONObject player = genericPlayer();
        player.put("name", "baseline-finisher-9101");
        player.put("squadAvailable", 0);

        assertThat(OpponentProfile.classify(player)).isEqualTo(OpponentProfile.PASSIVE_FINISHER);
    }

    @Test
    void infersProfileFromObservedBehaviorWhenNameIsGeneric() {
        assertThat(classify("unknown-runner", 35, 0)).isEqualTo(OpponentProfile.TASK_RACER);
        assertThat(classify("unknown-runner", 0, 3)).isEqualTo(OpponentProfile.COMBAT_CONTROLLER);
        assertThat(classify("unknown-runner", 0, 0)).isEqualTo(OpponentProfile.UNKNOWN);
    }

    @Test
    void infersResourceRouteFromVisibleInventoryWhenNameIsGeneric() {
        JSONObject player = genericPlayer();
        player.put("resources", JSON.parseObject("""
                {
                  "ICE_BOX": 1,
                  "SHORT_HORSE": 1
                }
                """));

        assertThat(OpponentProfile.classify(player)).isEqualTo(OpponentProfile.RESOURCE_ROUTE);
    }

    @Test
    void infersCombatControllerFromSquadUsageWhenNameIsGeneric() {
        JSONObject player = genericPlayer();
        player.put("squadAvailable", 6);
        player.put("squadInFlight", 1);

        assertThat(OpponentProfile.classify(player)).isEqualTo(OpponentProfile.COMBAT_CONTROLLER);
    }

    @Test
    void infersAdvancedFullRulesFromMixedTaskGuardResourceAndSquadSignalsWhenNameIsGeneric() {
        JSONObject player = genericPlayer();
        player.put("taskScore", 90);
        player.put("guardActionPoint", 3);
        player.put("squadAvailable", 6);
        player.put("resources", JSON.parseObject("""
                {
                  "ICE_BOX": 1,
                  "PASS_TOKEN": 1
                }
                """));

        assertThat(OpponentProfile.classify(player)).isEqualTo(OpponentProfile.ADVANCED_FULL_RULES);
    }

    @Test
    void infersChampionFromMixedHighPressureSignalsWhenNameIsGeneric() {
        JSONObject player = genericPlayer();
        player.put("taskScore", 60);
        player.put("guardActionPoint", 2);
        player.put("rushTacticUsedCount", 1);

        assertThat(OpponentProfile.classify(player)).isEqualTo(OpponentProfile.CHAMPION);
    }

    @Test
    void infersPassiveFinisherFromLowSideActivityAfterVerificationWhenNameIsGeneric() {
        JSONObject player = genericPlayer();
        player.put("verified", true);

        assertThat(OpponentProfile.classify(player)).isEqualTo(OpponentProfile.PASSIVE_FINISHER);
    }

    @Test
    void taskRaceSignalsStillOverridePassiveFinisherBehavior() {
        JSONObject player = genericPlayer();
        player.put("verified", true);
        player.put("taskScore", 35);

        assertThat(OpponentProfile.classify(player)).isEqualTo(OpponentProfile.TASK_RACER);
    }

    @Test
    void waterRouteTaskSignalsOverrideGenericTaskRacerBehavior() {
        JSONObject player = genericPlayer();
        player.put("taskScore", 60);
        player.put("waterRounds", 67);
        player.put("roadRounds", 70);
        player.put("mainRoute", "WATER");
        player.put("routeTaskScore", "WATER:60");
        player.put("routeResourceCount", "WATER:1");

        assertThat(OpponentProfile.classify(player)).isEqualTo(OpponentProfile.WATER_TASK_RACER);
    }

    @Test
    void behaviorSignalsOverrideMisleadingLowTierNameHints() {
        JSONObject player = genericPlayer();
        player.put("name", "starter-finish");
        player.put("taskScore", 60);
        player.put("guardActionPoint", 2);
        player.put("rushTacticUsedCount", 1);

        assertThat(OpponentProfile.classify(player)).isEqualTo(OpponentProfile.CHAMPION);
    }

    @Test
    void strongBehaviorSignalsCanPromoteAdvancedTierToChampionPressure() {
        JSONObject player = genericPlayer();
        player.put("name", "advanced-full-rules");
        player.put("taskScore", 60);
        player.put("guardActionPoint", 2);
        player.put("rushTacticUsedCount", 1);

        assertThat(OpponentProfile.classify(player)).isEqualTo(OpponentProfile.CHAMPION);
    }

    @Test
    void taskRaceSignalsOverridePassiveNameHints() {
        JSONObject player = genericPlayer();
        player.put("name", "baseline-passive");
        player.put("taskScore", 35);

        assertThat(OpponentProfile.classify(player)).isEqualTo(OpponentProfile.TASK_RACER);
    }

    private static OpponentProfile classify(String name, int taskScore, int guardActionPoint) {
        JSONObject player = JSON.parseObject("""
                {
                  "name": "%s",
                  "taskScore": %d,
                  "guardActionPoint": %d,
                  "squadAvailable": 8,
                  "squadInFlight": 0,
                  "rushTacticUsedCount": 0,
                  "resources": {}
                }
                """.formatted(name, taskScore, guardActionPoint));
        return OpponentProfile.classify(player);
    }

    private static JSONObject genericPlayer() {
        return JSON.parseObject("""
                {
                  "name": "unknown-runner",
                  "taskScore": 0,
                  "guardActionPoint": 0,
                  "squadAvailable": 8,
                  "squadInFlight": 0,
                  "rushTacticUsedCount": 0,
                  "resources": {}
                }
                """);
    }
}
