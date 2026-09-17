package com.huawei.game.demo.official.allpurpose;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.allpurpose.strategy.AllPurposeStrategyTables;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class AllPurposeDemoAgentTest {
    @Test
    void disabledWindowModuleDoesNotEmitWindowCard() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-window-disabled", ".json");
        Files.writeString(tuningFile, """
                {
                  "profile": "safe",
                  "strength": 35,
                  "modules": {
                    "window": false
                  }
                }
                """);

        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "safe", 35);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithGateContest()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .doesNotContain("WINDOW_CARD");
    }

    @Test
    void l0ProfileOnlyKeepsConnectionBySubmittingWait() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.loadProfilePreset("", "l0"));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithGateContest()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions).hasSize(1);
        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("WAIT");
    }

    @Test
    void movingConvoyReroutesWhenNextNodeBecomesEnemyGuarded() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireMovingTowardGuardedNodeWithDetour()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("MOVE");
        assertThat(actions.getJSONObject(0).getString("targetNodeId")).isEqualTo("S08");
    }

    @Test
    void movingConvoyKeepsGuardedRouteWhenDetourCostsMoreThanGuardTax() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireMovingTowardGuardedNodeWithExpensiveDetour()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("MOVE");
        assertThat(actions.getJSONObject(0).getString("targetNodeId")).isEqualTo("S09");
    }

    @Test
    void movingConvoyReroutesAfterMoveBlockedByGuardEvenWhenGuardViewIsMissing() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireMovingAfterMoveBlockedByGuardWithoutNodeGuard()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("MOVE");
        assertThat(actions.getJSONObject(0).getString("targetNodeId")).isEqualTo("S08");
    }

    @Test
    void processDrawRetryLimitBacksOffBeforeRetryingStation() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAfterProcessDrawRetryLimit()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("WAIT");
    }

    @Test
    void processDrawRetryLimitOnlyUsesShortStaggerBeforeRetryingStation() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(2);

        agent.onInquire(inquireAfterProcessDrawRetryLimit(2, 397));
        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtProcessStation(2, 399)));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("PROCESS");
        assertThat(actions.getJSONObject(0).getString("targetNodeId")).isEqualTo("S04");
    }

    @Test
    void sharedProcessStationYieldsBeforeOpeningWindowForLowerPriorityPlayer() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(2);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtSharedProcessStation(2, 1, "IDLE")));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("WAIT");
    }

    @Test
    void sharedProcessStationPriorityPlayerProcessesBeforeOpeningWindow() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtSharedProcessStation(1, 2, "IDLE")));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("PROCESS");
        assertThat(actions.getJSONObject(0).getString("targetNodeId")).isEqualTo("S02");
    }

    @Test
    void sharedProcessStationWaitsWhileOpponentStationProcessIsRunning() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(2);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtSharedProcessStation(2, 1, "PROCESSING")));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("WAIT");
    }

    @Test
    void moveProcessRequiredClearsCompletedStationAndRetriesCurrentProcessNode() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        agent.onInquire(inquireWithProcessCompleteAtS02(1, 66));
        JSONObject response = JSON.parseObject(agent.onInquire(inquireMoveRejectedByProcessRequiredAtS02(1, 67)));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("PROCESS");
        assertThat(actions.getJSONObject(0).getString("targetNodeId")).isEqualTo("S02");
    }

    @Test
    void suppressedContestDoesNotEmitWindowCard() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithSuppressedContest()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .doesNotContain("WINDOW_CARD");
    }

    @Test
    void repeatedMirroredGiftDockWindowKeepsContestingByDefault() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAfterRepeatedMirroredDockWindowReveal()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .contains("WINDOW_CARD");
    }

    @Test
    void configuredConservativeDockWindowStopsPayingCards() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-mirror-window-off", ".json");
        Files.writeString(tuningFile, """
                {
                  "profileBehaviors": {
                    "conserveDockWindowSpend": ["UNKNOWN", "COMBAT_CONTROLLER"],
                    "counterMirroredWindow": []
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAfterRepeatedMirroredDockWindowReveal()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .doesNotContain("WINDOW_CARD");
    }

    @Test
    void configuredXianGongFreshnessCanEnableGiftWindowCardAtLowerFreshness() throws Exception {
        JSONObject defaultInquire = inquireWithGateContest();
        defaultInquire.getJSONArray("contests").getJSONObject(0).put("roundIndex", 2);
        defaultInquire.getJSONArray("players").getJSONObject(0).put("freshness", 75.0D);
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1).onInquire(defaultInquire));
        JSONObject defaultWindowCard = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").stream()
                .map(JSONObject.class::cast)
                .filter(action -> "WINDOW_CARD".equals(action.getString("action")))
                .findFirst()
                .orElseThrow();
        assertThat(defaultWindowCard.getString("card")).isEqualTo("BING_ZHENG");

        Path tuningFile = Files.createTempFile("all-purpose-xian-gong-freshness", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "xianGongFreshness": 70
                  }
                }
                """);
        JSONObject tunedInquire = inquireWithGateContest();
        tunedInquire.getJSONArray("contests").getJSONObject(0).put("roundIndex", 2);
        tunedInquire.getJSONArray("players").getJSONObject(0).put("freshness", 75.0D);

        JSONObject tunedResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100)).onInquire(tunedInquire));
        JSONObject tunedWindowCard = tunedResponse.getJSONObject("msg_data").getJSONArray("actions").stream()
                .map(JSONObject.class::cast)
                .filter(action -> "WINDOW_CARD".equals(action.getString("action")))
                .findFirst()
                .orElseThrow();

        assertThat(tunedWindowCard.getString("card")).isEqualTo("XIAN_GONG");
    }

    @Test
    void opponentProfileContestCardsCanChangeGateCardAgainstCombatController() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-contest-cards", ".json");
        Files.writeString(tuningFile, """
                {
                  "opponentProfileContestCards": {
                    "COMBAT_CONTROLLER": {
                      "GATE": ["YAN_DIE"]
                    }
                  }
                }
                """);

        JSONObject inquire = inquireWithGateContest();
        inquire.getJSONArray("players").getJSONObject(0).put("resources", JSON.parseObject("""
                {
                  "PASS_TOKEN": 1
                }
                """));
        inquire.getJSONArray("players").add(JSON.parseObject("""
                {
                  "playerId": 2,
                  "teamId": "BLUE",
                  "name": "contest-controller",
                  "state": "IDLE",
                  "currentNodeId": "S13",
                  "verified": false,
                  "delivered": false,
                  "freshness": 88.0,
                  "goodFruit": 88,
                  "badFruit": 0,
                  "guardActionPoint": 4,
                  "taskScore": 0,
                  "resources": {},
                  "buffs": []
                }
                """));
        JSONObject response = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100)).onInquire(inquire));

        JSONObject windowCard = response.getJSONObject("msg_data").getJSONArray("actions").stream()
                .map(JSONObject.class::cast)
                .filter(action -> "WINDOW_CARD".equals(action.getString("action")))
                .findFirst()
                .orElseThrow();
        assertThat(windowCard.getString("card")).isEqualTo("YAN_DIE");
    }

    @Test
    void remembersMirroredDockWindowRevealAcrossInquiresWithoutDefaultStopLoss() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        agent.onInquire(inquireAfterSingleMirroredDockWindowReveal(45, 1, 2));
        JSONObject response = JSON.parseObject(agent.onInquire(inquireAfterSingleMirroredDockWindowReveal(46, 2, 3)));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .contains("WINDOW_CARD");
    }

    @Test
    void opponentAbstainDrawStopsPayingWindowCards() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAfterOpponentAbstainDockWindowDraw()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .doesNotContain("WINDOW_CARD");
    }

    @Test
    void opponentAbstainDrawSuppressesNextDockWindowContest() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        agent.onInquire(inquireAfterOpponentAbstainDockWindowDraw());
        JSONObject response = JSON.parseObject(agent.onInquire(inquireNextDockWindowAfterOpponentAbstainDraw()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .doesNotContain("WINDOW_CARD");
    }

    @Test
    void passiveNoScoutOpponentSkipsInitialDockWindowCard() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireInitialDockWindowAgainst(
                "baseline-passive-2", 8)));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .doesNotContain("WINDOW_CARD");
    }

    @Test
    void contestDominanceIntentBiasCanForceInitialDockWindowSpend() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireInitialDockWindowAgainst("baseline-passive-2", 8)));
        JSONArray defaultActions = defaultResponse.getJSONObject("msg_data").getJSONArray("actions");
        assertThat(defaultActions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .doesNotContain("WINDOW_CARD");

        Path tuningFile = Files.createTempFile("all-purpose-contest-dominance", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "CONTEST_DOMINANCE": 100
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireInitialDockWindowAgainst(
                "baseline-passive-2", 8)));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .contains("WINDOW_CARD");
    }

    @Test
    void opponentProfileContestDominanceIntentCanForceInitialDockWindowSpendAgainstChampion() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-contest-dominance", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "CONTEST_DOMINANCE": 0
                  },
                  "opponentProfileIntentBiases": {
                    "CHAMPION": {
                      "CONTEST_DOMINANCE": 100
                    }
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);

        JSONObject unknownResponse = JSON.parseObject(new AllPurposeDemoAgent(1, tables)
                .onInquire(inquireInitialDockWindowAgainst("active-window-2", 7)));
        JSONArray unknownActions = unknownResponse.getJSONObject("msg_data").getJSONArray("actions");
        JSONObject championResponse = JSON.parseObject(new AllPurposeDemoAgent(1, tables)
                .onInquire(inquireInitialDockWindowAgainst("champion-planner-2", 7)));
        JSONArray championActions = championResponse.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(unknownActions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .doesNotContain("WINDOW_CARD");
        assertThat(championActions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .contains("WINDOW_CARD");
    }

    @Test
    void configuredDockWindowConservatismCanBeDisabledForPassiveOpponent() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-dock-window-aggressive", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "opponentCombatGuardPoint": 99,
                    "opponentSquadAvailableBaseline": 7
                  },
                  "profileBehaviors": {
                    "conserveDockWindowSpend": []
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireInitialDockWindowAgainst(
                "baseline-passive-2", 7)));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .contains("WINDOW_CARD");
    }

    @Test
    void activeScoutOpponentStillPlaysInitialDockWindowCard() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireInitialDockWindowAgainst(
                "active-window-2", 7)));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .contains("WINDOW_CARD");
    }

    @Test
    void lowContestDominanceIntentBiasCanConserveInitialDockWindowSpend() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireInitialDockWindowAgainst("active-window-2", 7)));
        JSONArray defaultActions = defaultResponse.getJSONObject("msg_data").getJSONArray("actions");
        assertThat(defaultActions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .contains("WINDOW_CARD");

        Path tuningFile = Files.createTempFile("all-purpose-low-contest-dominance", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "CONTEST_DOMINANCE": 0
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireInitialDockWindowAgainst(
                "active-window-2", 7)));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .doesNotContain("WINDOW_CARD");
    }

    @Test
    void dockWindowDrawStillProcessesRequiredStation() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAfterDockWindowDraw()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.getJSONObject(0).getString("action")).isEqualTo("PROCESS");
        assertThat(actions.getJSONObject(0).getString("targetNodeId")).isEqualTo("S04");
    }

    @Test
    void claimsCurrentResourceGatedTaskBeforeUsingHorseFuel() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtS09WithHorseTaskAndFuel()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("CLAIM_TASK");
        assertThat(action.getString("taskId")).isEqualTo("T_005");
    }

    @Test
    void keepsStationTaskPriorityWhenOpponentIsAtSameNode() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtS04WithSlackTaskAndFuel()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isNotEqualTo("PROCESS");
    }

    @Test
    void advancedWaterTempoClaimsDockFuelBeforeLowValueCurrentTask() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireAtS04WithSlackTaskAndFuel();
        inquire.put("round", 81);
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "advanced-full-rules-2");
        opponent.put("state", "MOVING");
        opponent.put("currentNodeId", "S02");
        opponent.put("nextNodeId", "S04");
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getString("resourceType")).isEqualTo("SHORT_HORSE");
    }

    @Test
    void behaviorInferredAdvancedOpponentUsesWaterTempoProtectionWithoutNameHint() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireAtS04WithSlackTaskAndFuel();
        inquire.put("round", 81);
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "unknown-runner");
        opponent.put("state", "MOVING");
        opponent.put("currentNodeId", "S02");
        opponent.put("nextNodeId", "S04");
        opponent.put("taskScore", 90);
        opponent.put("guardActionPoint", 3);
        opponent.put("squadAvailable", 6);
        opponent.put("resources", JSON.parseObject("""
                {
                  "ICE_BOX": 1,
                  "PASS_TOKEN": 1
                }
                """));
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("PROCESS");
        assertThat(action.getString("targetNodeId")).isEqualTo("S04");
    }

    @Test
    void configuredWaterTempoProtectionCanDisableDockProcessPriority() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-water-tempo-off", ".json");
        Files.writeString(tuningFile, """
                {
                  "profileBehaviors": {
                    "waterTempoProtection": []
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject inquire = inquireAtS04WithSlackTaskAndFuel();
        inquire.put("round", 81);
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "advanced-full-rules-2");
        opponent.put("state", "MOVING");
        opponent.put("currentNodeId", "S02");
        opponent.put("nextNodeId", "S04");
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isNotEqualTo("PROCESS");
    }

    @Test
    void advancedWaterTempoLockCanStillPreferRoadTaskAfterProcessedDock() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject trigger = inquireAtS04WithSlackTaskAndFuel();
        trigger.put("round", 81);
        JSONObject triggerOpponent = trigger.getJSONArray("players").getJSONObject(1);
        triggerOpponent.put("name", "advanced-full-rules-2");
        triggerOpponent.put("state", "MOVING");
        triggerOpponent.put("currentNodeId", "S02");
        triggerOpponent.put("nextNodeId", "S04");
        agent.onInquire(trigger);

        JSONObject followUp = inquireProcessedS04WithReachableS07Task();
        followUp.put("round", 90);
        JSONObject opponent = followUp.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "advanced-full-rules-2");
        opponent.put("state", "PROCESSING");
        opponent.put("currentNodeId", "S04");
        opponent.put("nextNodeId", "");
        JSONObject response = JSON.parseObject(agent.onInquire(followUp));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S07");
    }

    @Test
    void claimsTaskFuelBeforeSlackStationTaskWhenUncontested() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireAtS04WithSlackTaskAndFuel();
        inquire.getJSONArray("players").remove(1);
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S04");
        assertThat(action.getString("resourceType")).isEqualTo("SHORT_HORSE");
    }

    @Test
    void baselineProfileProcessesStationInsteadOfClaimingTasksOrResources() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.loadProfilePreset("", "baseline-delivery");
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject inquire = inquireAtS04WithSlackTaskAndFuel();
        inquire.getJSONArray("players").remove(1);
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("PROCESS");
        assertThat(action.getString("targetNodeId")).isEqualTo("S04");
    }

    @Test
    void l1ProfileTrustsDynamicProcessConfigInsteadOfFallbackStationList() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.loadProfilePreset("", "l1");
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtS04WithoutProcessConfig()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void resourceProfileClaimsCurrentResourceButDoesNotClaimTask() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.loadProfilePreset("", "resource-runner");
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtS07WithResourceAndTask()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S07");
        assertThat(action.getString("resourceType")).isEqualTo("ICE_BOX");
    }

    @Test
    void l2ProfileClaimsCurrentLowRiskTaskWithoutOpeningWindowCards() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.loadProfilePreset("", "l2");
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);
        JSONObject inquire = inquireAtS04WithSlackTaskAndFuel();
        inquire.getJSONArray("players").remove(1);
        inquire.getJSONArray("nodes").getJSONObject(0).put("resourceStock", new JSONObject());

        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");
        JSONObject action = actions.getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("CLAIM_TASK");
        assertThat(action.getString("taskId")).isEqualTo("T_002");
        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(candidate -> candidate.getString("action")))
                .doesNotContain("WINDOW_CARD");
    }

    @Test
    void resourceProfileRespectsConfiguredResourceValues() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-resource-value", ".json");
        Files.writeString(tuningFile, """
                {
                  "resourceValues": {
                    "ICE_BOX": 10
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "resource-runner", 100);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtS07WithResourceAndTask()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isNotEqualTo("CLAIM_RESOURCE");
    }

    @Test
    void remoteResourceDetourBudgetIsConfigurable() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireWithRemoteIceBoxDetour()));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        assertThat(defaultAction.getString("action")).isEqualTo("MOVE");
        assertThat(defaultAction.getString("targetNodeId")).isEqualTo("S14");

        Path tuningFile = Files.createTempFile("all-purpose-resource-detour", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "resourceDetourHighBudget": 0
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithRemoteIceBoxDetour()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void remoteResourceMinimumValueIsConfigurable() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-resource-min-value", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "remoteResourceMinValue": 95
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithRemoteIceBoxDetour()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void opponentProfileThresholdCanReEnableRemoteResourceRouteAgainstResourceOpponent() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-resource-profile-threshold", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "remoteResourceMinValue": 95
                  },
                  "opponentProfileThresholds": {
                    "RESOURCE_ROUTE": {
                      "remoteResourceMinValue": 70
                    }
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);
        JSONObject inquire = inquireWithRemoteIceBoxDetour();
        inquire.getJSONArray("players").add(JSON.parseObject("""
                {
                  "playerId": 2,
                  "teamId": "RED",
                  "name": "unknown-runner",
                  "state": "IDLE",
                  "currentNodeId": "S03",
                  "nextNodeId": "",
                  "verified": false,
                  "delivered": false,
                  "taskScore": 0,
                  "guardActionPoint": 0,
                  "squadAvailable": 8,
                  "squadInFlight": 0,
                  "rushTacticUsedCount": 0,
                  "resources": {
                    "ICE_BOX": 1
                  }
                }
                """));

        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void opponentProfileResourceValuesCanRestoreRemoteResourceDetourAgainstResourceOpponent() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-resource-profile-values", ".json");
        Files.writeString(tuningFile, """
                {
                  "resourceValues": {
                    "ICE_BOX": 10
                  },
                  "opponentProfileResourceValues": {
                    "RESOURCE_ROUTE": {
                      "ICE_BOX": 90
                    }
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);

        JSONObject conservativeResponse = JSON.parseObject(new AllPurposeDemoAgent(1, tables)
                .onInquire(inquireWithRemoteIceBoxDetour()));
        JSONObject conservativeAction = conservativeResponse.getJSONObject("msg_data").getJSONArray("actions")
                .getJSONObject(0);
        JSONObject adaptiveResponse = JSON.parseObject(new AllPurposeDemoAgent(1, tables)
                .onInquire(inquireWithRemoteIceBoxDetourAgainstResourceRouteOpponent()));
        JSONObject adaptiveAction = adaptiveResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(conservativeAction.getString("action")).isEqualTo("MOVE");
        assertThat(conservativeAction.getString("targetNodeId")).isEqualTo("S14");
        assertThat(adaptiveAction.getString("action")).isEqualTo("MOVE");
        assertThat(adaptiveAction.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void resourceControlIntentBiasCanSuppressBorderlineRemoteResourceDetour() throws Exception {
        JSONObject defaultInquire = inquireWithRemoteIceBoxDetour();
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1).onInquire(defaultInquire));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        assertThat(defaultAction.getString("action")).isEqualTo("MOVE");
        assertThat(defaultAction.getString("targetNodeId")).isEqualTo("S14");

        Path tuningFile = Files.createTempFile("all-purpose-resource-intent-bias", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "RESOURCE_CONTROL": 0
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject tunedInquire = inquireWithRemoteIceBoxDetour();
        JSONObject response = JSON.parseObject(agent.onInquire(tunedInquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void opponentProfileIntentBiasCanRestoreResourceDetourAgainstResourceRouteOpponent() throws Exception {
        Path conservativeFile = Files.createTempFile("all-purpose-resource-intent-conservative", ".json");
        Files.writeString(conservativeFile, """
                {
                  "intentBiases": {
                    "RESOURCE_CONTROL": 0
                  }
                }
                """);
        Path adaptiveFile = Files.createTempFile("all-purpose-resource-profile-intent", ".json");
        Files.writeString(adaptiveFile, """
                {
                  "intentBiases": {
                    "RESOURCE_CONTROL": 0
                  },
                  "opponentProfileIntentBiases": {
                    "RESOURCE_ROUTE": {
                      "RESOURCE_CONTROL": 40
                    }
                  }
                }
                """);

        JSONObject conservativeResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(conservativeFile.toString(), "winrate", 100))
                .onInquire(inquireWithRemoteIceBoxDetourAgainstResourceRouteOpponent()));
        JSONObject adaptiveResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(adaptiveFile.toString(), "winrate", 100))
                .onInquire(inquireWithRemoteIceBoxDetourAgainstResourceRouteOpponent()));

        JSONObject conservativeAction = conservativeResponse.getJSONObject("msg_data")
                .getJSONArray("actions").getJSONObject(0);
        JSONObject adaptiveAction = adaptiveResponse.getJSONObject("msg_data")
                .getJSONArray("actions").getJSONObject(0);
        assertThat(conservativeAction.getString("action")).isEqualTo("MOVE");
        assertThat(conservativeAction.getString("targetNodeId")).isEqualTo("S14");
        assertThat(adaptiveAction.getString("action")).isEqualTo("MOVE");
        assertThat(adaptiveAction.getString("targetNodeId")).isEqualTo("S07");
    }

    @Test
    void fastDeliveryIntentBiasCanSuppressBorderlineResourceDetour() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireWithRemoteIceBoxDetour()));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        assertThat(defaultAction.getString("action")).isEqualTo("MOVE");
        assertThat(defaultAction.getString("targetNodeId")).isEqualTo("S14");

        Path tuningFile = Files.createTempFile("all-purpose-fast-delivery-resource", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "FAST_DELIVERY": 42
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithRemoteIceBoxDetour()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void leadProtectIntentBiasCanEnterFinishOnlyEarlierWhenAhead() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-lead-protect", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "LEAD_PROTECT": 100
                  }
                }
                """);
        JSONObject defaultInquire = inquireWithRemoteIceBoxDetour();
        defaultInquire.put("round", 380);
        addScoreLeadSelf(defaultInquire);
        JSONObject tunedInquire = JSON.parseObject(defaultInquire.toJSONString());

        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1).onInquire(defaultInquire));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        JSONObject tunedResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100)).onInquire(tunedInquire));
        JSONObject tunedAction = tunedResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(defaultAction.getString("action")).isEqualTo("MOVE");
        assertThat(defaultAction.getString("targetNodeId")).isEqualTo("S14");
        assertThat(tunedAction.getString("action")).isEqualTo("MOVE");
        assertThat(tunedAction.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void opponentProfileLeadProtectIntentCanEnterFinishOnlyEarlierAgainstChampion() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-lead-protect", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "LEAD_PROTECT": 0
                  },
                  "opponentProfileIntentBiases": {
                    "CHAMPION": {
                      "LEAD_PROTECT": 100
                    }
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);
        JSONObject unknownInquire = inquireWithRemoteIceBoxDetour();
        unknownInquire.put("round", 380);
        addScoreLeadSelf(unknownInquire);
        unknownInquire.getJSONArray("players").getJSONObject(1).put("teamId", "RED");
        markOpponentAsUnknownProfile(unknownInquire);
        JSONObject championInquire = JSON.parseObject(unknownInquire.toJSONString());
        JSONObject championOpponent = championInquire.getJSONArray("players").getJSONObject(1);
        championOpponent.put("name", "champion-planner-2");
        championOpponent.put("rushTacticUsedCount", 1);

        JSONObject unknownResponse = JSON.parseObject(new AllPurposeDemoAgent(1, tables).onInquire(unknownInquire));
        JSONObject unknownAction = unknownResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        JSONObject championResponse = JSON.parseObject(new AllPurposeDemoAgent(1, tables).onInquire(championInquire));
        JSONObject championAction = championResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(unknownAction.getString("action")).isEqualTo("MOVE");
        assertThat(unknownAction.getString("targetNodeId")).isEqualTo("S14");
        assertThat(championAction.getString("action")).isEqualTo("MOVE");
        assertThat(championAction.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void leadProtectScoreMarginCanTreatSmallerLeadAsFinishOnly() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-lead-margin", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "LEAD_PROTECT": 100
                  },
                  "thresholds": {
                    "leadProtectScoreMargin": 10
                  }
                }
                """);
        Path defaultMarginFile = Files.createTempFile("all-purpose-default-lead-margin", ".json");
        Files.writeString(defaultMarginFile, """
                {
                  "intentBiases": {
                    "LEAD_PROTECT": 100
                  }
                }
                """);
        JSONObject defaultInquire = inquireWithRemoteIceBoxDetour();
        defaultInquire.put("round", 405);
        addScoreLeadSelf(defaultInquire);
        defaultInquire.getJSONArray("players").getJSONObject(1).put("score", 200);
        defaultInquire.getJSONArray("players").getJSONObject(1).put("totalScore", 200);
        JSONObject tunedInquire = JSON.parseObject(defaultInquire.toJSONString());

        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(defaultMarginFile.toString(), "winrate", 100)).onInquire(defaultInquire));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        JSONObject tunedResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100)).onInquire(tunedInquire));
        JSONObject tunedAction = tunedResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(defaultAction.getString("action")).isEqualTo("MOVE");
        assertThat(defaultAction.getString("targetNodeId")).isEqualTo("S14");
        assertThat(tunedAction.getString("action")).isEqualTo("MOVE");
        assertThat(tunedAction.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void bountyChaseIntentBiasCanRouteTowardActiveBounty() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-bounty-chase", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "BOUNTY_CHASE": 100
                  }
                }
                """);

        JSONObject defaultInquire = inquireWithReachableActiveBounty();
        makeBountyOwnerUnknownProfile(defaultInquire);
        JSONObject tunedInquire = inquireWithReachableActiveBounty();
        makeBountyOwnerUnknownProfile(tunedInquire);

        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(defaultInquire));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        JSONObject tunedResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100))
                .onInquire(tunedInquire));
        JSONObject tunedAction = tunedResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(defaultAction.getString("action")).isEqualTo("MOVE");
        assertThat(defaultAction.getString("targetNodeId")).isEqualTo("S14");
        assertThat(tunedAction.getString("action")).isEqualTo("MOVE");
        assertThat(tunedAction.getString("targetNodeId")).isEqualTo("S09");
    }

    private static void makeBountyOwnerUnknownProfile(JSONObject inquire) {
        JSONArray players = inquire.getJSONArray("players");
        JSONObject self = players.getJSONObject(0);
        JSONObject opponent = players.getJSONObject(1);
        self.put("taskScore", 0);
        opponent.put("taskScore", 20);
        opponent.put("guardActionPoint", 2);
        opponent.put("name", "guard-owner");
        opponent.put("resources", JSON.parseObject("{}"));
    }

    private static void markOpponentAsCombatController(JSONObject inquire) {
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "contest-controller-2");
        opponent.put("guardActionPoint", 4);
    }

    private static void markOpponentAsUnknownProfile(JSONObject inquire) {
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "unknown-runner");
        opponent.put("guardActionPoint", 0);
        opponent.put("taskScore", 0);
        opponent.put("resources", JSON.parseObject("{}"));
        opponent.put("squadAvailable", 8);
        opponent.put("squadInFlight", 0);
        opponent.put("rushTacticUsedCount", 0);
    }

    @Test
    void opponentProfileThresholdCanRouteTowardBountyAgainstChampion() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-bounty-chase", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "bountyDetourBudget": 0,
                    "bountyDetourMinRewardScore": 40
                  },
                  "opponentProfileThresholds": {
                    "CHAMPION": {
                      "bountyDetourBudget": 40,
                      "bountyDetourMinRewardScore": 18
                    }
                  }
                }
                """);

        JSONObject inquire = inquireWithReachableActiveBounty();
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "champion-planner-2");
        opponent.put("rushTacticUsedCount", 1);
        JSONObject response = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100))
                .onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S09");
    }

    @Test
    void opponentProfileIntentBiasCanRouteTowardBountyAgainstChampion() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-bounty-intent", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "BOUNTY_CHASE": 12
                  },
                  "opponentProfileIntentBiases": {
                    "CHAMPION": {
                      "BOUNTY_CHASE": 68
                    }
                  }
                }
                """);

        JSONObject inquire = inquireWithReachableActiveBounty();
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "champion-planner-2");
        opponent.put("rushTacticUsedCount", 1);
        JSONObject response = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100))
                .onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void freshDeliveryIntentBiasCanUseIceBoxEarlier() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireWithInventoryIceBoxAtFreshness(90.0D)));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        assertThat(defaultAction.getString("action")).isEqualTo("MOVE");

        Path tuningFile = Files.createTempFile("all-purpose-fresh-delivery-icebox", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "FRESH_DELIVERY": 30
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithInventoryIceBoxAtFreshness(90.0D)));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("USE_RESOURCE");
        assertThat(action.getString("resourceType")).isEqualTo("ICE_BOX");
    }

    @Test
    void taskCapPushIntentBiasCanPromoteBorderlineRemoteTask() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireWithBorderlineRemoteTaskDetour()));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        assertThat(defaultAction.getString("action")).isEqualTo("MOVE");
        assertThat(defaultAction.getString("targetNodeId")).isEqualTo("S14");

        Path tuningFile = Files.createTempFile("all-purpose-task-intent-bias", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "TASK_CAP_PUSH": 51
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithBorderlineRemoteTaskDetour()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void opponentProfileTaskTuningCanRestoreTaskDetourAgainstTaskRacerOpponent() throws Exception {
        Path conservativeFile = Files.createTempFile("all-purpose-task-intent-conservative", ".json");
        Files.writeString(conservativeFile, """
                {
                  "intentBiases": {
                    "TASK_CAP_PUSH": 0
                  },
                  "thresholds": {
                    "taskInterceptionLeadTolerance": 0
                  },
                  "profileBehaviors": {
                    "taskRacePressure": []
                  },
                  "opponentProfileIntentBiases": {
                    "TASK_RACER": {
                      "TASK_CAP_PUSH": 0
                    }
                  }
                }
                """);
        Path adaptiveFile = Files.createTempFile("all-purpose-task-profile-intent", ".json");
        Files.writeString(adaptiveFile, """
                {
                  "intentBiases": {
                    "TASK_CAP_PUSH": 0
                  },
                  "thresholds": {
                    "taskInterceptionLeadTolerance": 0
                  },
                  "profileBehaviors": {
                    "taskRacePressure": []
                  },
                  "opponentProfileTaskBonuses": {
                    "TASK_RACER": {
                      "CLAIM_TASK": 18
                    }
                  },
                  "opponentProfileIntentBiases": {
                    "TASK_RACER": {
                      "TASK_CAP_PUSH": 80
                    }
                  }
                }
                """);

        JSONObject conservativeResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(conservativeFile.toString(), "winrate", 100))
                .onInquire(inquireWithBorderlineRemoteTaskAgainstTaskRacerOpponent()));
        JSONObject adaptiveResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(adaptiveFile.toString(), "winrate", 100))
                .onInquire(inquireWithBorderlineRemoteTaskAgainstTaskRacerOpponent()));

        JSONObject conservativeAction = conservativeResponse.getJSONObject("msg_data")
                .getJSONArray("actions").getJSONObject(0);
        JSONObject adaptiveAction = adaptiveResponse.getJSONObject("msg_data")
                .getJSONArray("actions").getJSONObject(0);
        assertThat(conservativeAction.getString("action")).isEqualTo("MOVE");
        assertThat(conservativeAction.getString("targetNodeId")).isEqualTo("S14");
        assertThat(adaptiveAction.getString("action")).isEqualTo("MOVE");
        assertThat(adaptiveAction.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void opponentProfileTaskBonusesCanRestoreTaskDetourAgainstTaskRacerOpponent() throws Exception {
        Path conservativeFile = Files.createTempFile("all-purpose-task-bonus-conservative", ".json");
        Files.writeString(conservativeFile, """
                {
                  "taskBonuses": {
                    "CLAIM_TASK": -40
                  },
                  "intentBiases": {
                    "TASK_CAP_PUSH": 0
                  },
                  "thresholds": {
                    "taskInterceptionLeadTolerance": 0
                  },
                  "profileBehaviors": {
                    "taskRacePressure": []
                  }
                }
                """);
        Path adaptiveFile = Files.createTempFile("all-purpose-task-profile-bonus", ".json");
        Files.writeString(adaptiveFile, """
                {
                  "taskBonuses": {
                    "CLAIM_TASK": -40
                  },
                  "intentBiases": {
                    "TASK_CAP_PUSH": 0
                  },
                  "thresholds": {
                    "taskInterceptionLeadTolerance": 0
                  },
                  "profileBehaviors": {
                    "taskRacePressure": []
                  },
                  "opponentProfileTaskBonuses": {
                    "TASK_RACER": {
                      "CLAIM_TASK": 80
                    }
                  }
                }
                """);

        JSONObject conservativeResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(conservativeFile.toString(), "winrate", 100))
                .onInquire(inquireWithBorderlineRemoteTaskAgainstTaskRacerOpponent()));
        JSONObject adaptiveResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(adaptiveFile.toString(), "winrate", 100))
                .onInquire(inquireWithBorderlineRemoteTaskAgainstTaskRacerOpponent()));

        JSONObject conservativeAction = conservativeResponse.getJSONObject("msg_data")
                .getJSONArray("actions").getJSONObject(0);
        JSONObject adaptiveAction = adaptiveResponse.getJSONObject("msg_data")
                .getJSONArray("actions").getJSONObject(0);
        assertThat(conservativeAction.getString("action")).isEqualTo("MOVE");
        assertThat(conservativeAction.getString("targetNodeId")).isEqualTo("S14");
        assertThat(adaptiveAction.getString("action")).isEqualTo("MOVE");
        assertThat(adaptiveAction.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void taskScoreDeliveryDiscountThresholdCanStopBorderlineRemoteTask() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-task-score-delivery-discount", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "TASK_CAP_PUSH": 51
                  },
                  "thresholds": {
                    "taskScoreDeliveryDiscountThreshold": 100
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithBorderlineRemoteTaskDetour()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void configuredRouteBiasCanPreferWaterDeliveryPath() throws Exception {
        Path baselineFile = Files.createTempFile("all-purpose-route-baseline", ".json");
        Files.writeString(baselineFile, deliveryOnlyConfig("""
                {}
                """));
        Path waterFile = Files.createTempFile("all-purpose-route-water", ".json");
        Files.writeString(waterFile, deliveryOnlyConfig("""
                {
                  "WATER#CLEAR": 80,
                  "ROAD#CLEAR": 0
                }
                """));

        JSONObject baselineResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(baselineFile.toString(), "winrate", 100))
                .onInquire(inquireWithRoadAndWaterDeliveryPaths()));
        JSONObject baselineAction = baselineResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        JSONObject waterResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(waterFile.toString(), "winrate", 100))
                .onInquire(inquireWithRoadAndWaterDeliveryPaths()));
        JSONObject waterAction = waterResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(baselineAction.getString("action")).isEqualTo("MOVE");
        assertThat(baselineAction.getString("targetNodeId")).isEqualTo("R1");
        assertThat(waterAction.getString("action")).isEqualTo("MOVE");
        assertThat(waterAction.getString("targetNodeId")).isEqualTo("W1");
    }

    @Test
    void opponentProfileRouteBiasCanPreferWaterOnlyAgainstTaskRacer() throws Exception {
        Path baselineFile = Files.createTempFile("all-purpose-profile-route-baseline", ".json");
        Files.writeString(baselineFile, deliveryOnlyConfig("""
                {}
                """));
        Path tunedFile = Files.createTempFile("all-purpose-profile-route-water", ".json");
        Files.writeString(tunedFile, """
                {
                  "modules": {
                    "resource": false,
                    "task": false,
                    "guard": false,
                    "window": false,
                    "squad": false,
                    "rush": false
                  },
                  "routeBiases": {},
                  "opponentProfileRouteBiases": {
                    "TASK_RACER": {
                      "WATER#CLEAR": 80
                    }
                  }
                }
                """);

        JSONObject baselineResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(baselineFile.toString(), "winrate", 100))
                .onInquire(inquireWithRoadAndWaterDeliveryPathsAgainstTaskRacer()));
        JSONObject baselineAction = baselineResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        JSONObject tunedResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tunedFile.toString(), "winrate", 100))
                .onInquire(inquireWithRoadAndWaterDeliveryPathsAgainstTaskRacer()));
        JSONObject tunedAction = tunedResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(baselineAction.getString("action")).isEqualTo("MOVE");
        assertThat(baselineAction.getString("targetNodeId")).isEqualTo("R1");
        assertThat(tunedAction.getString("action")).isEqualTo("MOVE");
        assertThat(tunedAction.getString("targetNodeId")).isEqualTo("W1");
    }

    @Test
    void taskPressureBudgetCanSuppressLowScoreRemoteTaskDetour() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-task-pressure-budget", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "taskDetourPressureHighBudget": 0,
                    "taskDetourPressureLowBudget": 0
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject inquire = inquireWithBorderlineRemoteTaskDetour();
        inquire.getJSONArray("players").getJSONObject(0).put("taskScore", 0);
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void taskOpportunityMinValueCanLetResourceRouteWinWhenTaskSignalIsTooWeak() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-task-opportunity-min", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "taskOpportunityMinValue": 999
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithSplitTaskAndResourceOpportunity()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S14");
    }

    @Test
    void taskProfileCanPlayWindowButDoesNotSetGuard() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.loadProfilePreset("", "task-racer");
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject windowResponse = JSON.parseObject(agent.onInquire(inquireWithGateContest()));
        JSONArray windowActions = windowResponse.getJSONObject("msg_data").getJSONArray("actions");
        assertThat(windowActions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action")))
                .contains("WINDOW_CARD");

        JSONObject guardResponse = JSON.parseObject(agent.onInquire(inquireAtS09TaskNodeWithoutRequiredFuel()));
        JSONObject guardCandidate = guardResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        assertThat(guardCandidate.getString("action")).isNotEqualTo("SET_GUARD");
    }

    @Test
    void contestProfileCanSetTaskInterceptionGuard() {
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.loadProfilePreset("", "contest-controller");
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtS09TaskNodeWithoutRequiredFuel()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("SET_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S09");
    }

    @Test
    void advancedProfileCanUseRushTacticWhileContestProfileCannot() {
        JSONObject contestResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.loadProfilePreset("", "contest-controller")).onInquire(inquireBeforeRushGate()));
        JSONObject contestAction = contestResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        assertThat(contestAction.getString("action")).isEqualTo("MOVE");
        assertThat(contestAction.getString("rushTactic")).isNull();

        JSONObject advancedResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.loadProfilePreset("", "advanced-full-rules")).onInquire(inquireBeforeRushGate()));
        JSONObject advancedAction = advancedResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        assertThat(advancedAction.getString("action")).isEqualTo("RUSH_SPEED");
    }

    @Test
    void configuredSquadWeakenMinAvailableCanReduceGuardRoutePressure() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireWithEnemyGuardAheadForSquadWeaken()));
        JSONArray defaultActions = defaultResponse.getJSONObject("msg_data").getJSONArray("actions");
        assertThat(defaultActions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action") + "#" + action.getString("targetNodeId")))
                .contains("SQUAD_WEAKEN#S10");

        Path tuningFile = Files.createTempFile("all-purpose-squad-weaken", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "squadWeakenMinAvailable": 3
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithEnemyGuardAheadForSquadWeaken()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action") + "#" + action.getString("targetNodeId")))
                .doesNotContain("SQUAD_WEAKEN#S10");
    }

    @Test
    void configuredSquadReinforceCanProtectLowDefenseFriendlyGuard() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireWithFriendlyGuardThreatenedForSquadReinforce()));
        JSONArray defaultActions = defaultResponse.getJSONObject("msg_data").getJSONArray("actions");
        assertThat(defaultActions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action") + "#" + action.getString("targetNodeId")))
                .contains("SQUAD_REINFORCE#S10");

        Path tuningFile = Files.createTempFile("all-purpose-squad-reinforce", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "squadReinforceMinAvailable": 3
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithFriendlyGuardThreatenedForSquadReinforce()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action") + "#" + action.getString("targetNodeId")))
                .doesNotContain("SQUAD_REINFORCE#S10");
    }

    @Test
    void opponentProfileThresholdCanTriggerSquadReinforceAgainstCombatController() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-squad-reinforce", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "squadReinforceMinAvailable": 3
                  },
                  "opponentProfileThresholds": {
                    "COMBAT_CONTROLLER": {
                      "squadReinforceMinAvailable": 2
                    }
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithFriendlyGuardThreatenedForSquadReinforce()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action") + "#" + action.getString("targetNodeId")))
                .contains("SQUAD_REINFORCE#S10");
    }

    @Test
    void squadClearRequiresTwoAvailableSquadMembers() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithObstacleAheadAndSquadAvailable(1)));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action") + "#" + action.getString("targetNodeId")))
                .doesNotContain("SQUAD_CLEAR#S10");
    }

    @Test
    void configuredSquadClearMinAvailableCanReserveSquadMembers() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireWithObstacleAheadAndSquadAvailable(2)));
        JSONArray defaultActions = defaultResponse.getJSONObject("msg_data").getJSONArray("actions");
        assertThat(defaultActions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action") + "#" + action.getString("targetNodeId")))
                .contains("SQUAD_CLEAR#S10");

        Path tuningFile = Files.createTempFile("all-purpose-squad-clear", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "squadClearMinAvailable": 3
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithObstacleAheadAndSquadAvailable(2)));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");

        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action") + "#" + action.getString("targetNodeId")))
                .doesNotContain("SQUAD_CLEAR#S10");
    }

    @Test
    void configuredObstacleForcedPassCanBypassAdjacentObstacle() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireAtAdjacentObstacle()));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions")
                .getJSONObject(0);
        assertThat(defaultAction.getString("action")).isEqualTo("CLEAR");
        assertThat(defaultAction.getString("targetNodeId")).isEqualTo("S10");

        Path tuningFile = Files.createTempFile("all-purpose-obstacle-forced-pass", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "obstacleForcedPassMinRound": 0
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtAdjacentObstacle()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");
        JSONObject action = actions.getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("FORCED_PASS");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(item -> item.getString("action") + "#" + item.getString("targetNodeId")))
                .doesNotContain("SQUAD_CLEAR#S10");
    }

    @Test
    void configuredIntelUseCanScoutNearbyProcessTarget() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireWithIntelForNearbyScoutTarget()));
        JSONArray defaultActions = defaultResponse.getJSONObject("msg_data").getJSONArray("actions");
        assertThat(defaultActions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action") + "#" + action.getString("resourceType")))
                .doesNotContain("USE_RESOURCE#INTEL");

        Path tuningFile = Files.createTempFile("all-purpose-intel-scout", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "intelUseMinRound": 0
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithIntelForNearbyScoutTarget()));
        JSONArray actions = response.getJSONObject("msg_data").getJSONArray("actions");
        JSONObject mainAction = actions.getJSONObject(0);

        assertThat(mainAction.getString("action")).isEqualTo("USE_RESOURCE");
        assertThat(mainAction.getString("resourceType")).isEqualTo("INTEL");
        assertThat(mainAction.getString("targetNodeId")).isEqualTo("S10");
        assertThat(actions.stream()
                .map(JSONObject.class::cast)
                .map(action -> action.getString("action") + "#" + action.getString("targetNodeId")))
                .doesNotContain("SQUAD_SCOUT#S10");
    }

    @Test
    void configuredRushDeliveryClockRoundCanDelayPostGateSpeedRush() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-rush-clock", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "rushDeliveryClockRound": 300
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAfterGateBeforeDeliveryRush()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
    }

    @Test
    void configuredRushDeliveryDistanceCanTriggerPostGateSpeedRush() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-rush-distance", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "rushDeliveryDistanceCost": 10
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAfterGateBeforeDeliveryRush(120, 10, 90.0)));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("RUSH_SPEED");
    }

    @Test
    void movingConvoyCanUseSpeedRushBeforeGateWhenRushPhaseStarts() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireMovingBeforeGateDuringRushPhase()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("RUSH_SPEED");
    }

    @Test
    void rushComebackIntentBiasCanTriggerEarlierPostGateSpeedRushWhenBehind() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-rush-comeback", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "RUSH_COMEBACK": 100
                  }
                }
                """);
        JSONObject defaultInquire = inquireAfterGateBeforeDeliveryRush(120, 10, 90.0);
        addScoreLeadOpponent(defaultInquire);
        markOpponentAsUnknownProfile(defaultInquire);
        JSONObject tunedInquire = JSON.parseObject(defaultInquire.toJSONString());

        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1).onInquire(defaultInquire));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        JSONObject tunedResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100)).onInquire(tunedInquire));
        JSONObject tunedAction = tunedResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(defaultAction.getString("action")).isEqualTo("MOVE");
        assertThat(tunedAction.getString("action")).isEqualTo("RUSH_SPEED");
    }

    @Test
    void opponentProfileRushComebackIntentCanTriggerEarlierSpeedRushAgainstChampion() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-rush-comeback", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "RUSH_COMEBACK": 0
                  },
                  "opponentProfileIntentBiases": {
                    "CHAMPION": {
                      "RUSH_COMEBACK": 100
                    }
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);
        JSONObject unknownInquire = inquireAfterGateBeforeDeliveryRush(120, 10, 90.0);
        addScoreLeadOpponent(unknownInquire);
        markOpponentAsUnknownProfile(unknownInquire);
        JSONObject championInquire = JSON.parseObject(unknownInquire.toJSONString());
        JSONObject championOpponent = championInquire.getJSONArray("players").getJSONObject(1);
        championOpponent.put("name", "champion-planner-2");
        championOpponent.put("rushTacticUsedCount", 1);

        JSONObject unknownResponse = JSON.parseObject(new AllPurposeDemoAgent(1, tables).onInquire(unknownInquire));
        JSONObject unknownAction = unknownResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        JSONObject championResponse = JSON.parseObject(new AllPurposeDemoAgent(1, tables).onInquire(championInquire));
        JSONObject championAction = championResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(unknownAction.getString("action")).isEqualTo("MOVE");
        assertThat(championAction.getString("action")).isEqualTo("RUSH_SPEED");
    }

    @Test
    void configuredRushProtectFreshnessCanDelayProtectRush() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-rush-protect", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "rushProtectFreshness": 60
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAfterGateBeforeDeliveryRush(120, 10, 65.0)));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
    }

    @Test
    void detoursFromProcessedS04ToS07TaskWhenTaskScoreIsLow() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireProcessedS04WithReachableS07Task()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S07");
    }

    @Test
    void earlyWaterEntryContestLockPrefersWaterCorridorAfterProcessedDock() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        agent.onInquire(inquireWithEqualFinishWaterTaskCorridorAndRoadTaskBait());
        JSONObject followUp = inquireProcessedS04WithReachableS07Task();
        JSONObject opponent = followUp.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "competitor-2");
        opponent.put("playerName", "competitor-2");
        opponent.put("guardActionPoint", 3);
        opponent.put("taskScore", 30);
        followUp.getJSONArray("tasks").add(JSON.parseObject("""
                {
                  "taskId": "T_008",
                  "nodeId": "S05",
                  "active": true,
                  "completed": false,
                  "failed": false,
                  "processType": "CLAIM_TASK",
                  "processRound": 4,
                  "score": 30,
                  "routeBucket": "WATER",
                  "expireRound": 320
                }
                """));
        JSONObject response = JSON.parseObject(agent.onInquire(followUp));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S05");
    }

    @Test
    void fastDeliveryIntentBiasCanSuppressProcessedTaskDetour() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireProcessedS04WithReachableS07Task()));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        assertThat(defaultAction.getString("action")).isEqualTo("MOVE");
        assertThat(defaultAction.getString("targetNodeId")).isEqualTo("S07");

        Path tuningFile = Files.createTempFile("all-purpose-fast-delivery-task", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "FAST_DELIVERY": 100
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireProcessedS04WithReachableS07Task()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S05");
    }

    @Test
    void opponentProfileThresholdCanRestoreTaskDetourAgainstAdvancedFullRules() throws Exception {
        Path conservativeFile = Files.createTempFile("all-purpose-task-detour-conservative", ".json");
        Files.writeString(conservativeFile, """
                {
                  "thresholds": {
                    "taskDetourContestedAdjustment": 0
                  }
                }
                """);
        Path adaptiveFile = Files.createTempFile("all-purpose-profile-task-detour", ".json");
        Files.writeString(adaptiveFile, """
                {
                  "thresholds": {
                    "taskDetourContestedAdjustment": 0
                  },
                  "opponentProfileThresholds": {
                    "ADVANCED_FULL_RULES": {
                      "taskDetourContestedAdjustment": 30
                    }
                  }
                }
                """);

        JSONObject conservativeResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(conservativeFile.toString(), "winrate", 100))
                .onInquire(processedS04WithHighTaskScore()));
        JSONObject conservativeAction = conservativeResponse.getJSONObject("msg_data")
                .getJSONArray("actions").getJSONObject(0);
        JSONObject adaptiveResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(adaptiveFile.toString(), "winrate", 100))
                .onInquire(processedS04WithHighTaskScore()));
        JSONObject adaptiveAction = adaptiveResponse.getJSONObject("msg_data")
                .getJSONArray("actions").getJSONObject(0);

        assertThat(conservativeAction.getString("action")).isEqualTo("MOVE");
        assertThat(conservativeAction.getString("targetNodeId")).isNotEqualTo("S07");
        assertThat(adaptiveAction.getString("action")).isEqualTo("MOVE");
        assertThat(adaptiveAction.getString("targetNodeId")).isEqualTo("S07");
    }

    @Test
    void taskDetourLowBudgetCanTuneGenericRemoteTaskRoute() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-task-detour-low-budget", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "TASK_CAP_PUSH": 23
                  },
                  "thresholds": {
                    "taskDetourHighBudget": 60,
                    "taskDetourMediumBudget": 60,
                    "taskDetourLowBudget": 60
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject inquire = processedS04WithHighTaskScoreNoOpponentPressure();
        inquire.getJSONArray("tasks").getJSONObject(0).put("score", 50);
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S07");
    }

    @Test
    void taskDetourNormalMinValueCanSuppressGenericRemoteTaskRoute() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-task-detour-min-value", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "TASK_CAP_PUSH": 23
                  },
                  "thresholds": {
                    "taskDetourHighBudget": 60,
                    "taskDetourMediumBudget": 60,
                    "taskDetourLowBudget": 60,
                    "taskDetourNormalMinValue": 999
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject inquire = processedS04WithHighTaskScoreNoOpponentPressure();
        inquire.getJSONArray("tasks").getJSONObject(0).put("score", 50);
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isNotEqualTo("S07");
    }

    @Test
    void mediumTaskOpponentStopLossSuppressesRemoteTaskDetourAfterSafetyScore() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-medium-stop-loss", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "mediumOpponentTaskStopScore": 90,
                    "mediumOpponentTaskStopRound": 200,
                    "mediumOpponentTaskStopFreshness": 90,
                    "mediumOpponentPenalizeWaterRoute": 0,
                    "taskDetourHighBudget": 60,
                    "taskDetourMediumBudget": 60,
                    "taskDetourLowBudget": 60,
                    "postProcessTaskDetourBudget": 80
                  },
                  "profileBehaviors": {
                    "protectTempoInsteadOfCurrentTask": ["TASK_RACER", "WATER_TASK_RACER"],
                    "avoidRemoteWaterTaskChain": []
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(
                inquireProcessedS04WithMediumTaskOpponentAndSafetyScore()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isNotEqualTo("S06");
    }

    @Test
    void stopLossContinuesCurrentMoveInsteadOfRetreatingFromPredictedGuard() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-medium-moving-stop-loss", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "mediumOpponentTaskStopScore": 90,
                    "mediumOpponentTaskStopRound": 200,
                    "mediumOpponentTaskStopFreshness": 90,
                    "predictedGuardHoldMinRound": 180
                  },
                  "profileBehaviors": {
                    "protectTempoInsteadOfCurrentTask": ["TASK_RACER", "WATER_TASK_RACER"],
                    "avoidRemoteWaterTaskChain": []
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject inquire = inquireMovingS07ToGuardedS09InStopLoss();
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S09");
    }

    @Test
    void blockedDeliveryRouteStillCountsAsTempoPressureForMovingStopLoss() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-blocked-tempo-stop-loss", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "mediumOpponentTaskStopScore": 90,
                    "mediumOpponentTaskStopRound": 260,
                    "mediumOpponentTaskStopFreshness": 90
                  },
                  "profileBehaviors": {
                    "protectTempoInsteadOfCurrentTask": ["TASK_RACER", "WATER_TASK_RACER"],
                    "avoidRemoteWaterTaskChain": []
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(
                inquireMovingS07ToGuardedS09WithBlockedDeliveryPressure()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S09");
    }

    @Test
    void advancedOpponentStillAllowsRemoteTaskPressureAtSameTaskScore() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-medium-stop-loss-advanced", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "mediumOpponentTaskStopScore": 90,
                    "mediumOpponentTaskStopRound": 200,
                    "mediumOpponentTaskStopFreshness": 90,
                    "mediumOpponentPenalizeWaterRoute": 0,
                    "taskDetourHighBudget": 60,
                    "taskDetourMediumBudget": 60,
                    "taskDetourLowBudget": 60,
                    "postProcessTaskDetourBudget": 80
                  },
                  "profileBehaviors": {
                    "protectTempoInsteadOfCurrentTask": ["TASK_RACER", "WATER_TASK_RACER"],
                    "avoidRemoteWaterTaskChain": []
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject inquire = inquireProcessedS04WithChampionDeepWaterTaskChain();
        inquire.put("round", 180);
        JSONObject self = inquire.getJSONArray("players").getJSONObject(0);
        self.put("taskScore", 90);
        self.put("freshness", 82.0D);
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S07");
    }

    @Test
    void prefersS04WaterChainWhenS09WaterTaskIsAvailable() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireProcessedS04WithReachableS09WaterTask()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S05");
    }

    @Test
    void contestsWaterTaskChainAgainstTaskPressureInsteadOfTakingBranchTask() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(
                inquireProcessedS04WithTaskPressureOnWaterChain()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S07");
    }

    @Test
    void configuredTaskRacePressureCanDisableWaterChainContestAgainstChampionProfile() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-task-pressure-off", ".json");
        Files.writeString(tuningFile, """
                {
                  "profileBehaviors": {
                    "taskRacePressure": [],
                    "championWaterTaskChain": []
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(
                inquireProcessedS04WithTaskPressureOnWaterChain()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isNotEqualTo("S05");
    }

    @Test
    void opponentProfileThresholdCanKeepTaskChainContestAgainstChampion() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-task-chain-tolerance", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "taskChainContestLeadTolerance": 0
                  },
                  "profileBehaviors": {
                    "championWaterTaskChain": []
                  },
                  "opponentProfileThresholds": {
                    "CHAMPION": {
                      "taskChainContestLeadTolerance": 56
                    }
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(
                inquireProcessedS04WithTaskPressureOnWaterChain()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S07");
    }

    @Test
    void advancedFullRulesOpponentKeepsWaterCorridorForDeepTaskChain() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(
                inquireProcessedS04WithChampionDeepWaterTaskChain()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S07");
    }

    @Test
    void configuredProfileBehaviorCanMakeAdvancedFullRulesAvoidRemoteWaterTaskChain() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-behavior", ".json");
        Files.writeString(tuningFile, """
                {
                  "profileBehaviors": {
                    "avoidRemoteWaterTaskChain": ["TASK_RACER", "COMBAT_CONTROLLER", "ADVANCED_FULL_RULES"]
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(
                inquireProcessedS04WithChampionDeepWaterTaskChain()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isNotEqualTo("S05");
    }

    @Test
    void opponentProfileThresholdCanReduceAdvancedFullRulesWaterTaskChainBudget() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-opponent-thresholds", ".json");
        Files.writeString(tuningFile, """
                {
                  "opponentProfileThresholds": {
                    "ADVANCED_FULL_RULES": {
                      "championWaterTaskChainDetourBudget": 0
                    }
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(
                inquireProcessedS04WithChampionDeepWaterTaskChain()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isNotEqualTo("S05");
    }

    @Test
    void followsProcessedWaterTaskChainWithoutFixedNodeIds() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireProcessedDynamicDockWithWaterTaskChain()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("MID_WATER");
    }

    @Test
    void keepsS04ProcessBeforeS07Detour() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireProcessedS04WithReachableS07Task();
        inquire.remove("messages");
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("PROCESS");
        assertThat(action.getString("targetNodeId")).isEqualTo("S04");
    }

    @Test
    void contestsThreatenedTaskWhenTaskRacerCanStillBeBlocked() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithTaskRacerLeadingNearestTask()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S04");
    }

    @Test
    void contestsNearbyTaskWhenTaskRacerLeadIsSmall() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithTaskRacerSmallLeadOnWaterTask()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S04");
    }

    @Test
    void skipsClaimTaskWhenTaskRacerCanFinishBeforeArrival() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithTaskRacerFinishingClaimTaskBeforeArrival()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S03");
    }

    @Test
    void waterTaskRacerOpponentKeepsRoadTempoWhenNameIsGeneric() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireWithTaskRacerFinishingClaimTaskBeforeArrival();
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "competitor-2");
        opponent.put("playerName", "competitor-2");
        opponent.put("guardActionPoint", 1);
        opponent.put("squadAvailable", 7);
        opponent.put("squadInFlight", 0);
        opponent.put("taskScore", 0);
        inquire.getJSONArray("nodes").getJSONObject(2).put("nodeType", "DOCK");
        inquire.getJSONArray("tasks").getJSONObject(0).put("routeBucket", "WATER");

        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S03");
    }

    @Test
    void genericOpponentJustEnteringWaterCorridorCanBeContestedWithoutNameHint() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireWithGenericOpponentJustEnteringWaterTaskCorridor();
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S04");
    }

    @Test
    void equalFinishClaimTaskCanStillBeContestedAtWaterEntry() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireWithEqualFinishWaterTaskCorridor();
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S04");
    }

    @Test
    void earlyWaterEntryContestOutranksRoadTaskBaitAgainstCombatProfile() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireWithEqualFinishWaterTaskCorridorAndRoadTaskBait();
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S04");
    }

    @Test
    void prefersWaterTaskChainOverCloserRoadTask() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtS02WithCloserRoadAndWaterTask()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S04");
    }

    @Test
    void taskRacerOpponentUsesRoadTempoInsteadOfEarlyWaterTaskChain() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithTaskRacerAndRoadWaterChoice()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S03");
    }

    @Test
    void opponentProfileTaskRouteBonusCanSwitchCombatPressureFromDockTaskToRoadTask() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-task-route-bonus", ".json");
        Files.writeString(tuningFile, """
                {
                  "profileBehaviors": {
                    "avoidRemoteWaterTaskChain": []
                  },
                  "opponentProfileThresholds": {
                    "COMBAT_CONTROLLER": {
                      "roadTaskRouteBonus": 80,
                      "waterTaskRouteBonus": -20,
                      "waterTaskNodeBonus": 0
                    }
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject inquire = inquireWithCombatControllerAndRoadWaterChoice();
        inquire.getJSONArray("tasks").getJSONObject(1).put("score", 90);

        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S03");
    }

    @Test
    void keepsRoadTempoAgainstGenericOpponentHeadingToWaterTask() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireWithGenericOpponentThreateningWaterTask()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S03");
    }

    @Test
    void guardsCurrentTaskNodeWhenOpponentCanArriveAndWeCannotClaim() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtS09TaskNodeWithoutRequiredFuel()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("SET_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S09");
    }

    @Test
    void guardPressureIntentBiasCanExpandTaskInterceptionDistance() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireAtS09TaskNodeWithDistantOpponent()));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        assertThat(defaultAction.getString("action")).isNotEqualTo("SET_GUARD");

        Path tuningFile = Files.createTempFile("all-purpose-guard-pressure", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "GUARD_PRESSURE": 104
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtS09TaskNodeWithDistantOpponent()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("SET_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S09");
    }

    @Test
    void opponentProfileGuardPressureCanExpandTaskInterceptionDistanceAgainstController() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-guard-pressure", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "GUARD_PRESSURE": 14
                  },
                  "opponentProfileIntentBiases": {
                    "COMBAT_CONTROLLER": {
                      "GUARD_PRESSURE": 104
                    }
                  }
                }
                """);
        JSONObject defaultInquire = inquireAtS09TaskNodeWithDistantOpponent();
        JSONObject controllerInquire = inquireAtS09TaskNodeWithDistantOpponent();
        markOpponentAsUnknownProfile(defaultInquire);
        markOpponentAsCombatController(controllerInquire);

        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100)).onInquire(defaultInquire));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        JSONObject controllerResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100)).onInquire(controllerInquire));
        JSONObject controllerAction = controllerResponse.getJSONObject("msg_data").getJSONArray("actions")
                .getJSONObject(0);

        assertThat(defaultAction.getString("action")).isNotEqualTo("SET_GUARD");
        assertThat(controllerAction.getString("action")).isEqualTo("SET_GUARD");
        assertThat(controllerAction.getString("targetNodeId")).isEqualTo("S09");
    }

    @Test
    void guardPressureIntentBiasCanDelayTempoSkipForProactiveGuard() throws Exception {
        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1)
                .onInquire(inquireAtKeyPassWithMediumLead()));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        assertThat(defaultAction.getString("action")).isEqualTo("MOVE");

        Path tuningFile = Files.createTempFile("all-purpose-guard-pressure-tempo", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "GUARD_PRESSURE": 104
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtKeyPassWithMediumLead()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("SET_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
    }

    @Test
    void opponentProfileGuardPressureCanDelayTempoSkipForProactiveGuardAgainstController() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-guard-tempo", ".json");
        Files.writeString(tuningFile, """
                {
                  "intentBiases": {
                    "GUARD_PRESSURE": 14
                  },
                  "opponentProfileIntentBiases": {
                    "COMBAT_CONTROLLER": {
                      "GUARD_PRESSURE": 104
                    }
                  }
                }
                """);
        JSONObject defaultInquire = inquireAtKeyPassWithMediumLead();
        JSONObject controllerInquire = inquireAtKeyPassWithMediumLead();
        markOpponentAsCombatController(controllerInquire);

        JSONObject defaultResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100)).onInquire(defaultInquire));
        JSONObject defaultAction = defaultResponse.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);
        JSONObject controllerResponse = JSON.parseObject(new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100)).onInquire(controllerInquire));
        JSONObject controllerAction = controllerResponse.getJSONObject("msg_data").getJSONArray("actions")
                .getJSONObject(0);

        assertThat(defaultAction.getString("action")).isEqualTo("MOVE");
        assertThat(controllerAction.getString("action")).isEqualTo("SET_GUARD");
        assertThat(controllerAction.getString("targetNodeId")).isEqualTo("S10");
    }

    @Test
    void protectsFreshnessInsteadOfClaimingLateCurrentTaskAgainstTaskRacer() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(
                inquireAtS11WithLateCurrentTaskAgainst("score-raider-2")));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("PROCESS");
        assertThat(action.getString("targetNodeId")).isEqualTo("S11");
    }

    @Test
    void championOpponentStillKeepsLateCurrentTaskPressure() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(
                inquireAtS11WithLateCurrentTaskAgainst("champion-planner-2")));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("CLAIM_TASK");
        assertThat(action.getString("taskId")).isEqualTo("T_015");
    }

    @Test
    void latePalaceStationStillProcessesBecauseServerRequiresIt() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireLateAtPalaceStation()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("PROCESS");
        assertThat(action.getString("targetNodeId")).isEqualTo("S13");
    }

    @Test
    void claimsLateLowValuePalaceTaskWhenItCanImproveDeliveryTier() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireLateAtPalaceStationWithLowValueTask()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("PROCESS");
        assertThat(action.getString("targetNodeId")).isEqualTo("S13");
    }

    @Test
    void skipsLateLowValuePalaceTaskAfterTaskScoreCap() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireLateAtPalaceStationWithLowValueTask();
        inquire.getJSONArray("players").getJSONObject(0).put("taskScore", 150);
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("PROCESS");
        assertThat(action.getString("targetNodeId")).isEqualTo("S13");
    }

    @Test
    void claimsLateLowValuePalaceTaskBelowAggressiveTaskCap() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireLateAtPalaceStationWithLowValueTask();
        inquire.getJSONArray("players").getJSONObject(0).put("taskScore", 120);
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("PROCESS");
        assertThat(action.getString("targetNodeId")).isEqualTo("S13");
    }

    @Test
    void processesDynamicStationAdvertisedByCurrentMap() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtDynamicProcessStation()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("PROCESS");
        assertThat(action.getString("targetNodeId")).isEqualTo("X02");
    }

    @Test
    void usesDynamicGateAdvertisedByCurrentMapRolesWithFixedTerminal() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);
        agent.onStart(startWithDynamicGateAndTerminal());

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtDynamicGate()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("VERIFY_GATE");
        assertThat(action.getString("targetNodeId")).isEqualTo("XG");
    }

    @Test
    void dynamicPalaceStationSkipsLateWindowFuelLikeDefaultPalaceStation() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireProcessedDynamicPalaceStationWithWindowFuel()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("X14");
    }

    @Test
    void dynamicKeyPassSkipsProactiveGuardWhenOpponentIsAlreadyBeyondIt() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtDynamicKeyPassWithOpponentBeyond()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("X14");
    }

    @Test
    void usesHorseInsteadOfReservingFuelForTaskOpponentWillCompleteFirst() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtS07WithSnipedFuelTask()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("USE_RESOURCE");
        assertThat(action.getString("resourceType")).isEqualTo("SHORT_HORSE");
    }

    @Test
    void reservesLastHorseForMidgameClaimTaskClusterEvenWhenOpponentWinsCurrentTask() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireAtS07WithSnipedFuelTask();
        inquire.put("round", 178);
        JSONObject player = inquire.getJSONArray("players").getJSONObject(0);
        player.put("taskScore", 90);
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "unknown-runner-2");
        opponent.put("playerName", "unknown-runner-2");
        opponent.put("taskScore", 120);
        opponent.put("mainRoute", "WATER");
        opponent.put("waterRounds", 80);
        opponent.put("currentEdgeCost", 44);
        opponent.put("moveProgressRound", 30);
        opponent.put("routeTaskScore", "WATER:60|ROAD:60");
        inquire.getJSONArray("tasks").getJSONObject(0).remove("requiredResourceTypes");
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isNotEqualTo("USE_RESOURCE");
    }

    @Test
    void chipsHighDefenseKeyGuardInsteadOfPayingHugeForcedPassTax() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireBeforeHighDefenseKeyGuard()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("BREAK_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
        assertThat(action.getIntValue("goodFruit")).isEqualTo(2);
    }

    @Test
    void waitsBeforeEnteringEdgeWhenOpponentLikelySetsGuardOnNextHop() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireBeforePredictedGuardOnNextHop()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("WAIT");
    }

    @Test
    void waitsBeforeChasingOpponentOnSameEdgeToLikelyGuardNode() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireBeforeSameEdgePredictedGuardOnNextHop()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("WAIT");
    }

    @Test
    void taskPressureDetourWaitsBeforeLikelyGuardedSameEdgeTaskNode() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireBeforeTaskPressureSameEdgePredictedGuard()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("WAIT");
    }

    @Test
    void activeEnemyGuardBeforeDeliveryOutranksCurrentResourceClaim() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireBeforeHighDefenseKeyGuardWithCurrentResource()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("BREAK_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
    }

    @Test
    void configuredBreakGuardGoodFruitCapIsHonored() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-break-guard-good-cap", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "breakGuardMaxGoodFruit": 1
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject inquire = inquireBeforeHighDefenseKeyGuard();
        inquire.getJSONArray("nodes").getJSONObject(1).getJSONObject("guard").put("defense", 4);
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("BREAK_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
        assertThat(action.getIntValue("goodFruit")).isEqualTo(1);
    }

    @Test
    void opponentProfileThresholdCanIncreaseBreakGuardGoodFruitAgainstCombatController() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-break-guard-cap", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "breakGuardMaxGoodFruit": 1
                  },
                  "opponentProfileThresholds": {
                    "COMBAT_CONTROLLER": {
                      "breakGuardMaxGoodFruit": 2
                    }
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject inquire = inquireBeforeHighDefenseKeyGuard();
        inquire.getJSONArray("nodes").getJSONObject(1).getJSONObject("guard").put("defense", 4);
        inquire.getJSONArray("players").getJSONObject(1).put("guardActionPoint", 4);
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("BREAK_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
        assertThat(action.getIntValue("goodFruit")).isEqualTo(2);
    }

    @Test
    void waterTaskRacerProfileBreaksGuardWithServerLegalFruitLimitWhenBehaviorIsObserved() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireBeforeHighDefenseKeyGuard();
        inquire.getJSONArray("players").getJSONObject(0).put("badFruit", 1);
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "competitor-2");
        opponent.put("playerName", "competitor-2");
        opponent.put("taskScore", 90);
        opponent.put("waterRounds", 80);
        opponent.put("rushTacticUsedCount", 1);
        opponent.put("mainRoute", "WATER");
        opponent.put("routeTaskScore", "WATER:90");
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("BREAK_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
        assertThat(action.getIntValue("goodFruit")).isEqualTo(2);
        assertThat(action.getIntValue("badFruit")).isEqualTo(1);
    }

    @Test
    void taskRacerProfileBreaksHighDefenseKeyGuardWithServerLegalFruitLimitWhenConfigured() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireBeforeHighDefenseKeyGuard();
        inquire.getJSONArray("players").getJSONObject(0).put("badFruit", 1);
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "competitor-2");
        opponent.put("playerName", "competitor-2");
        opponent.put("taskScore", 150);
        opponent.put("mainRoute", "ROAD");
        opponent.put("routeTaskScore", "ROAD:150");
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("BREAK_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
        assertThat(action.getIntValue("goodFruit")).isEqualTo(2);
        assertThat(action.getIntValue("badFruit")).isEqualTo(1);
    }

    @Test
    void taskRacerProfileCapsConfiguredBreakGuardGoodFruitAtServerLimitWhenBadFruitIsEmpty() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireBeforeHighDefenseKeyGuard();
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "competitor-2");
        opponent.put("playerName", "competitor-2");
        opponent.put("taskScore", 150);
        opponent.put("mainRoute", "ROAD");
        opponent.put("routeTaskScore", "ROAD:150");
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("BREAK_GUARD");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
        assertThat(action.getIntValue("goodFruit")).isEqualTo(2);
        assertThat(action.getIntValue("badFruit")).isZero();
    }

    @Test
    void movingIntoFreshEnemyGuardKeepsMovingUntilServerAllowsGuardAction() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject inquire = inquireBeforeHighDefenseKeyGuard();
        JSONObject self = inquire.getJSONArray("players").getJSONObject(0);
        self.put("state", "MOVING");
        self.put("nextNodeId", "S10");
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
    }

    @Test
    void configuredForcedPassGateCanDisableEarlyForcedPass() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-forced-pass-gate", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "breakGuardMaxGoodFruit": 1,
                    "forcedPassMinRound": 999,
                    "forcedPassMinFreshness": 100
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireBeforeHighDefenseKeyGuard()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
    }

    @Test
    void opponentProfileThresholdCanDisableForcedPassAgainstCombatController() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-profile-forced-pass-gate", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "breakGuardMaxGoodFruit": 1
                  },
                  "opponentProfileThresholds": {
                    "COMBAT_CONTROLLER": {
                      "forcedPassMinRound": 999,
                      "forcedPassMinFreshness": 100
                    }
                  }
                }
                """);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100));

        JSONObject inquire = inquireBeforeHighDefenseKeyGuard();
        inquire.getJSONArray("players").getJSONObject(1).put("guardActionPoint", 4);
        JSONObject response = JSON.parseObject(agent.onInquire(inquire));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
    }

    @Test
    void defaultForcedPassGateStillAllowsLateForcedPass() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-default-forced-pass-gate", ".json");
        Files.writeString(tuningFile, """
                {
                  "thresholds": {
                    "breakGuardMaxGoodFruit": 1
                  }
                }
                """);
        AllPurposeStrategyTables tables = AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100);
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1, tables);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireBeforeHighDefenseKeyGuard()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("FORCED_PASS");
        assertThat(action.getString("targetNodeId")).isEqualTo("S10");
    }

    @Test
    void skipsProactiveGuardWhenOpponentAlreadyAtGuardNode() {
        AllPurposeDemoAgent agent = new AllPurposeDemoAgent(1);

        JSONObject response = JSON.parseObject(agent.onInquire(inquireAtGuardNodeWithOpponentAlreadyThere()));
        JSONObject action = response.getJSONObject("msg_data").getJSONArray("actions").getJSONObject(0);

        assertThat(action.getString("action")).isEqualTo("MOVE");
        assertThat(action.getString("targetNodeId")).isEqualTo("S11");
    }

    private static JSONObject inquireAtS07WithResourceAndTask() {
        return JSON.parseObject("""
                {
                  "matchId": "M-RESOURCE-PROFILE",
                  "round": 120,
                  "phase": "NORMAL",
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S07",
                      "nodeType": "STATION",
                      "hasObstacle": false,
                      "resourceStock": {
                        "ICE_BOX": 1
                      }
                    },
                    {
                      "nodeId": "S09",
                      "nodeType": "STATION",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "processType": "VERIFY",
                      "hasObstacle": false,
                      "terminal": false
                    },
                    {
                      "nodeId": "S15",
                      "nodeType": "FINISH",
                      "hasObstacle": false,
                      "terminal": true
                    }
                  ],
                  "edges": [
                    {
                      "fromNodeId": "S07",
                      "toNodeId": "S09",
                      "distance": 4,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "fromNodeId": "S09",
                      "toNodeId": "S14",
                      "distance": 8,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "fromNodeId": "S14",
                      "toNodeId": "S15",
                      "distance": 2,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_RESOURCE_SKIP_TASK",
                      "nodeId": "S07",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "CLAIM_TASK",
                      "score": 30,
                      "processRound": 4,
                      "expireRound": 220
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S07",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 90,
                      "badFruit": 0,
                      "taskScore": 0,
                      "guardActionPoint": 4,
                      "squadAvailable": 8,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireAtS04WithoutProcessConfig() {
        return JSON.parseObject("""
                {
                  "matchId": "M-L1-NO-FALLBACK-PROCESS",
                  "round": 48,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S04",
                      "nodeType": "STATION",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "processType": "VERIFY",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S15",
                      "nodeType": "FINISH",
                      "hasObstacle": false,
                      "terminal": true
                    }
                  ],
                  "edges": [
                    {
                      "fromNodeId": "S04",
                      "toNodeId": "S14",
                      "distance": 6,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "fromNodeId": "S14",
                      "toNodeId": "S15",
                      "distance": 2,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S04",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 92.0,
                      "goodFruit": 92,
                      "badFruit": 0,
                      "taskScore": 0,
                      "guardActionPoint": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireBeforeRushGate() {
        return JSON.parseObject("""
                {
                  "matchId": "M-RUSH-PROFILE",
                  "round": 250,
                  "phase": "RUSH",
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S03",
                      "nodeType": "PASS",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "processType": "VERIFY",
                      "hasObstacle": false,
                      "terminal": false
                    },
                    {
                      "nodeId": "S15",
                      "nodeType": "FINISH",
                      "hasObstacle": false,
                      "terminal": true
                    }
                  ],
                  "edges": [
                    {
                      "fromNodeId": "S03",
                      "toNodeId": "S14",
                      "distance": 20,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "fromNodeId": "S14",
                      "toNodeId": "S15",
                      "distance": 2,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "tasks": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S03",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 90,
                      "badFruit": 0,
                      "taskScore": 0,
                      "guardActionPoint": 4,
                      "squadAvailable": 8,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireWithEnemyGuardAheadForSquadWeaken() {
        return JSON.parseObject("""
                {
                  "matchId": "M-SQUAD-WEAKEN",
                  "round": 160,
                  "phase": "NORMAL",
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S07",
                      "nodeType": "PASS",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S08",
                      "nodeType": "PASS",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S10",
                      "nodeType": "KEY_PASS",
                      "processType": "PASS_TRANSFER",
                      "hasObstacle": false,
                      "guard": {
                        "active": true,
                        "ownerTeamId": "BLUE",
                        "defense": 6
                      }
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "processType": "VERIFY",
                      "hasObstacle": false,
                      "terminal": false
                    },
                    {
                      "nodeId": "S15",
                      "nodeType": "FINISH",
                      "hasObstacle": false,
                      "terminal": true
                    }
                  ],
                  "edges": [
                    {
                      "fromNodeId": "S07",
                      "toNodeId": "S08",
                      "distance": 3,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "fromNodeId": "S08",
                      "toNodeId": "S10",
                      "distance": 3,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "fromNodeId": "S10",
                      "toNodeId": "S14",
                      "distance": 6,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "fromNodeId": "S14",
                      "toNodeId": "S15",
                      "distance": 2,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "tasks": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S07",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 80,
                      "badFruit": 0,
                      "taskScore": 0,
                      "guardActionPoint": 4,
                      "squadAvailable": 2,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": [],
                      "scoutedNodeIds": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S03",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 80,
                      "badFruit": 0,
                      "taskScore": 0,
                      "guardActionPoint": 4,
                      "squadAvailable": 8,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireWithFriendlyGuardThreatenedForSquadReinforce() {
        JSONObject inquire = inquireWithEnemyGuardAheadForSquadWeaken();
        inquire.put("matchId", "M-SQUAD-REINFORCE");
        JSONObject guardNode = inquire.getJSONArray("nodes").getJSONObject(2);
        JSONObject guard = guardNode.getJSONObject("guard");
        guard.put("ownerTeamId", "RED");
        guard.put("defense", 2);
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("state", "MOVING");
        opponent.put("currentNodeId", "S08");
        opponent.put("nextNodeId", "S10");
        opponent.put("currentEdgeCost", 3);
        opponent.put("moveProgressRound", 1);
        return inquire;
    }

    private static JSONObject inquireWithObstacleAheadAndSquadAvailable(int squadAvailable) {
        JSONObject inquire = inquireWithEnemyGuardAheadForSquadWeaken();
        inquire.put("matchId", "M-SQUAD-CLEAR-OBSTACLE");
        JSONObject obstacleNode = inquire.getJSONArray("nodes").getJSONObject(2);
        obstacleNode.remove("guard");
        obstacleNode.put("hasObstacle", true);
        JSONObject player = inquire.getJSONArray("players").getJSONObject(0);
        player.put("squadAvailable", squadAvailable);
        return inquire;
    }

    private static JSONObject inquireAtAdjacentObstacle() {
        JSONObject inquire = inquireWithObstacleAheadAndSquadAvailable(8);
        inquire.put("matchId", "M-OBSTACLE-FORCED-PASS");
        JSONObject player = inquire.getJSONArray("players").getJSONObject(0);
        player.put("currentNodeId", "S08");
        return inquire;
    }

    private static JSONObject inquireWithIntelForNearbyScoutTarget() {
        JSONObject inquire = inquireWithEnemyGuardAheadForSquadWeaken();
        inquire.put("matchId", "M-INTEL-SCOUT");
        JSONObject player = inquire.getJSONArray("players").getJSONObject(0);
        player.put("resources", JSON.parseObject("""
                {
                  "INTEL": 1
                }
                """));
        player.put("squadAvailable", 0);
        return inquire;
    }

    private static JSONObject startWithDynamicGateAndTerminal() {
        return JSON.parseObject("""
                {
                  "map": {
                    "gameplay": {
                      "roles": {
                        "gateNodeId": "XG",
                        "terminalNodeIds": ["S15"]
                      }
                    },
                    "nodes": [
                      {
                        "nodeId": "XA",
                        "nodeType": "START",
                        "start": true,
                        "terminal": false
                      },
                      {
                        "nodeId": "XG",
                        "nodeType": "GATE",
                        "terminal": false
                      },
                      {
                        "nodeId": "S15",
                        "nodeType": "FINISH",
                        "terminal": true
                      }
                    ],
                    "edges": [
                      {
                        "edgeId": "E-XA-XG",
                        "fromNodeId": "XA",
                        "toNodeId": "XG",
                        "distance": 2,
                        "routeType": "ROAD",
                        "bidirectional": true
                      },
                      {
                        "edgeId": "E-XG-XF",
                        "fromNodeId": "XG",
                        "toNodeId": "S15",
                        "distance": 2,
                        "routeType": "ROAD",
                        "bidirectional": true
                      }
                    ]
                  }
                }
                """);
    }

    private static JSONObject inquireAfterGateBeforeDeliveryRush() {
        return inquireAfterGateBeforeDeliveryRush(250, 10, 90.0D);
    }

    private static JSONObject inquireAfterGateBeforeDeliveryRush(int round, int terminalDistance, double freshness) {
        JSONObject inquire = JSON.parseObject("""
                {
                  "matchId": "M-RUSH-DELIVERY-CLOCK",
                  "round": 250,
                  "phase": "RUSH",
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "processType": "VERIFY",
                      "hasObstacle": false,
                      "terminal": false
                    },
                    {
                      "nodeId": "S15",
                      "nodeType": "FINISH",
                      "hasObstacle": false,
                      "terminal": true
                    }
                  ],
                  "edges": [
                    {
                      "fromNodeId": "S14",
                      "toNodeId": "S15",
                      "distance": 10,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "tasks": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S14",
                      "nextNodeId": "",
                      "verified": true,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 90,
                      "badFruit": 0,
                      "taskScore": 0,
                      "guardActionPoint": 4,
                      "squadAvailable": 8,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "contests": []
                }
                """);
        inquire.put("round", round);
        inquire.getJSONArray("edges").getJSONObject(0).put("distance", terminalDistance);
        inquire.getJSONArray("players").getJSONObject(0).put("freshness", freshness);
        return inquire;
    }

    private static JSONObject inquireMovingBeforeGateDuringRushPhase() {
        return JSON.parseObject("""
                {
                  "matchId": "M-MOVING-RUSH-BEFORE-GATE",
                  "round": 450,
                  "phase": "RUSH",
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S13",
                      "nodeType": "PALACE_STATION",
                      "hasObstacle": false,
                      "terminal": false
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "processType": "VERIFY",
                      "hasObstacle": false,
                      "terminal": false
                    },
                    {
                      "nodeId": "S15",
                      "nodeType": "FINISH",
                      "hasObstacle": false,
                      "terminal": true
                    }
                  ],
                  "edges": [
                    {
                      "fromNodeId": "S13",
                      "toNodeId": "S14",
                      "distance": 80,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "fromNodeId": "S14",
                      "toNodeId": "S15",
                      "distance": 10,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "tasks": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "MOVING",
                      "currentNodeId": "S13",
                      "nextNodeId": "S14",
                      "verified": false,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 90,
                      "badFruit": 0,
                      "taskScore": 90,
                      "guardActionPoint": 4,
                      "squadAvailable": 8,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static void addScoreLeadOpponent(JSONObject inquire) {
        JSONObject self = inquire.getJSONArray("players").getJSONObject(0);
        self.put("score", 100);
        self.put("totalScore", 100);

        JSONObject opponent = JSON.parseObject(self.toJSONString());
        opponent.put("playerId", 2);
        opponent.put("teamId", "BLUE");
        opponent.put("score", 140);
        opponent.put("totalScore", 140);
        opponent.put("taskScore", 120);
        opponent.put("currentNodeId", "S15");
        opponent.put("verified", true);
        inquire.getJSONArray("players").add(opponent);
    }

    private static void addScoreLeadSelf(JSONObject inquire) {
        JSONObject self = inquire.getJSONArray("players").getJSONObject(0);
        self.put("score", 220);
        self.put("totalScore", 220);

        JSONObject opponent = JSON.parseObject(self.toJSONString());
        opponent.put("playerId", 2);
        opponent.put("teamId", "RED");
        opponent.put("score", 150);
        opponent.put("totalScore", 150);
        opponent.put("taskScore", 70);
        opponent.put("currentNodeId", "S03");
        opponent.put("verified", false);
        inquire.getJSONArray("players").add(opponent);
    }

    private static JSONObject inquireAtDynamicGate() {
        return JSON.parseObject("""
                {
                  "matchId": "M-DYNAMIC-GATE",
                  "round": 510,
                  "phase": "RUSH",
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "XG",
                      "nodeType": "GATE",
                      "processType": "VERIFY",
                      "hasObstacle": false,
                      "terminal": false
                    },
                    {
                      "nodeId": "S15",
                      "nodeType": "FINISH",
                      "hasObstacle": false,
                      "terminal": true
                    }
                  ],
                  "edges": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "XG",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 80,
                      "badFruit": 1,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireAtS07WithSnipedFuelTask() {
        return JSON.parseObject("""
                {
                  "matchId": "M-SNIPED-FUEL-TASK",
                  "round": 190,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S07",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S05",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S09",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S07-S09",
                      "fromNodeId": "S07",
                      "toNodeId": "S09",
                      "distance": 46,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S05-S09",
                      "fromNodeId": "S05",
                      "toNodeId": "S09",
                      "distance": 44,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S09-S14",
                      "fromNodeId": "S09",
                      "toNodeId": "S14",
                      "distance": 40,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "S07",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 88.2,
                      "goodFruit": 95,
                      "badFruit": 1,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "taskScore": 60,
                      "resources": {
                        "SHORT_HORSE": 1
                      },
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "name": "champion-planner-2",
                      "state": "MOVING",
                      "currentNodeId": "S05",
                      "nextNodeId": "S09",
                      "verified": false,
                      "delivered": false,
                      "freshness": 89.1,
                      "goodFruit": 95,
                      "badFruit": 1,
                      "guardActionPoint": 1,
                      "taskScore": 30,
                      "resources": {
                        "SHORT_HORSE": 1
                      },
                      "buffs": []
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_005",
                      "nodeId": "S09",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "CLAIM_TASK",
                      "processRound": 3,
                      "requiredResourceTypes": ["FAST_HORSE", "SHORT_HORSE"],
                      "score": 30,
                      "expireRound": 320
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireWithRemoteIceBoxDetour() {
        return JSON.parseObject("""
                {
                  "matchId": "M-REMOTE-ICE-BOX-DETOUR",
                  "round": 120,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S03",
                      "nodeType": "STATION",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S07",
                      "nodeType": "STATION",
                      "hasObstacle": false,
                      "resourceStock": {
                        "ICE_BOX": 1
                      }
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false,
                      "resourceStock": {}
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S03-S14",
                      "fromNodeId": "S03",
                      "toNodeId": "S14",
                      "distance": 20,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S03-S07",
                      "fromNodeId": "S03",
                      "toNodeId": "S07",
                      "distance": 10,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S07-S14",
                      "fromNodeId": "S07",
                      "toNodeId": "S14",
                      "distance": 14,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "BLUE",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "S03",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 90,
                      "badFruit": 0,
                      "guardActionPoint": 2,
                      "taskScore": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [],
                  "contests": [],
                  "events": [],
                  "scorePreview": {}
                }
                """);
    }

    private static JSONObject inquireWithRemoteIceBoxDetourAgainstResourceRouteOpponent() {
        JSONObject inquire = inquireWithRemoteIceBoxDetour();
        inquire.put("matchId", "M-REMOTE-ICE-BOX-DETOUR-RESOURCE-OPPONENT");
        inquire.getJSONArray("players").add(JSON.parseObject("""
                {
                  "playerId": 2,
                  "teamId": "RED",
                  "name": "unknown-resource-runner",
                  "state": "IDLE",
                  "currentNodeId": "S03",
                  "nextNodeId": "",
                  "verified": false,
                  "delivered": false,
                  "freshness": 92.0,
                  "goodFruit": 90,
                  "badFruit": 0,
                  "guardActionPoint": 0,
                  "taskScore": 0,
                  "resources": {
                    "FAST_HORSE": 1,
                    "ICE_BOX": 1
                  },
                  "buffs": []
                }
                """));
        return inquire;
    }

    private static JSONObject inquireWithReachableActiveBounty() {
        return JSON.parseObject("""
                {
                  "matchId": "M-BOUNTY-CHASE",
                  "round": 180,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S03",
                      "nodeType": "STATION",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S09",
                      "nodeType": "STATION",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S10",
                      "nodeType": "KEY_PASS",
                      "hasObstacle": false,
                      "resourceStock": {},
                      "guard": {
                        "ownerTeamId": "RED",
                        "defense": 2,
                        "active": true
                      }
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false,
                      "resourceStock": {}
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S03-S14",
                      "fromNodeId": "S03",
                      "toNodeId": "S14",
                      "distance": 10,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S03-S09",
                      "fromNodeId": "S03",
                      "toNodeId": "S09",
                      "distance": 8,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S09-S10",
                      "fromNodeId": "S09",
                      "toNodeId": "S10",
                      "distance": 6,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S10-S14",
                      "fromNodeId": "S10",
                      "toNodeId": "S14",
                      "distance": 8,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "BLUE",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "S03",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 92.0,
                      "goodFruit": 90,
                      "badFruit": 0,
                      "guardActionPoint": 2,
                      "taskScore": 20,
                      "bountyScore": 0,
                      "penaltyScore": 0,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "RED",
                      "name": "guard-owner",
                      "state": "IDLE",
                      "currentNodeId": "S14",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 92.0,
                      "goodFruit": 90,
                      "badFruit": 0,
                      "guardActionPoint": 2,
                      "taskScore": 80,
                      "bountyScore": 0,
                      "penaltyScore": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "bounties": [
                    {
                      "bountyId": "B_S10_001",
                      "bountyType": "KEY_BOUNTY",
                      "nodeId": "S10",
                      "ownerTeamId": "RED",
                      "triggerReason": "KEY_PASS_COMBAT",
                      "triggerRound": 170,
                      "cooldownUntilRound": 0,
                      "rewardScore": 18,
                      "rewardResourceType": null,
                      "active": true,
                      "completed": false,
                      "winnerPlayerId": 0
                    }
                  ],
                  "tasks": [],
                  "contests": [],
                  "events": [],
                  "scorePreview": {}
                }
                """);
    }

    private static JSONObject inquireWithInventoryIceBoxAtFreshness(double freshness) {
        JSONObject inquire = inquireWithRemoteIceBoxDetour();
        inquire.put("matchId", "M-INVENTORY-ICE-BOX");
        JSONObject player = inquire.getJSONArray("players").getJSONObject(0);
        player.put("freshness", freshness);
        player.put("resources", JSON.parseObject("""
                {
                  "ICE_BOX": 1
                }
                """));
        return inquire;
    }

    private static String deliveryOnlyConfig(String routeBiasesJson) {
        return """
                {
                  "modules": {
                    "resource": false,
                    "task": false,
                    "guard": false,
                    "window": false,
                    "squad": false,
                    "rush": false
                  },
                  "routeBiases": %s
                }
                """.formatted(routeBiasesJson);
    }

    private static JSONObject inquireWithRoadAndWaterDeliveryPaths() {
        return JSON.parseObject("""
                {
                  "matchId": "M-ROUTE-BIAS",
                  "round": 20,
                  "phase": "NORMAL",
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "A",
                      "nodeType": "START",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "R1",
                      "nodeType": "STATION",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "W1",
                      "nodeType": "WATER_STATION",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "G",
                      "nodeType": "GATE",
                      "processType": "VERIFY",
                      "hasObstacle": false,
                      "resourceStock": {}
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-A-R1",
                      "fromNodeId": "A",
                      "toNodeId": "R1",
                      "distance": 10,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-R1-G",
                      "fromNodeId": "R1",
                      "toNodeId": "G",
                      "distance": 10,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-A-W1",
                      "fromNodeId": "A",
                      "toNodeId": "W1",
                      "distance": 14,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-W1-G",
                      "fromNodeId": "W1",
                      "toNodeId": "G",
                      "distance": 14,
                      "routeType": "WATER",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "BLUE",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "A",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.0,
                      "goodFruit": 96,
                      "badFruit": 0,
                      "guardActionPoint": 0,
                      "taskScore": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [],
                  "contests": [],
                  "events": [],
                  "scorePreview": {}
                }
                """);
    }

    private static JSONObject inquireWithRoadAndWaterDeliveryPathsAgainstTaskRacer() {
        JSONObject inquire = inquireWithRoadAndWaterDeliveryPaths();
        inquire.put("matchId", "M-OPPONENT-PROFILE-ROUTE-BIAS");
        JSONObject opponent = new JSONObject();
        opponent.put("playerId", 2);
        opponent.put("teamId", "RED");
        opponent.put("name", "score-raider");
        opponent.put("state", "IDLE");
        opponent.put("currentNodeId", "R1");
        opponent.put("nextNodeId", "");
        opponent.put("verified", false);
        opponent.put("delivered", false);
        opponent.put("freshness", 92.0D);
        opponent.put("goodFruit", 92);
        opponent.put("badFruit", 0);
        opponent.put("guardActionPoint", 0);
        opponent.put("taskScore", 60);
        opponent.put("resources", new JSONObject());
        opponent.put("buffs", new JSONArray());
        inquire.getJSONArray("players").add(opponent);
        return inquire;
    }

    private static JSONObject inquireWithBorderlineRemoteTaskDetour() {
        return JSON.parseObject("""
                {
                  "matchId": "M-TASK-INTENT-BIAS",
                  "round": 120,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S03",
                      "nodeType": "PASS",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S07",
                      "nodeType": "STATION",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false,
                      "resourceStock": {}
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S03-S14",
                      "fromNodeId": "S03",
                      "toNodeId": "S14",
                      "distance": 20,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S03-S07",
                      "fromNodeId": "S03",
                      "toNodeId": "S07",
                      "distance": 10,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S07-S14",
                      "fromNodeId": "S07",
                      "toNodeId": "S14",
                      "distance": 14,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "BLUE",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "S03",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 90,
                      "badFruit": 0,
                      "guardActionPoint": 2,
                      "taskScore": 180,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_BORDERLINE",
                      "nodeId": "S07",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "CLAIM_TASK",
                      "score": 15,
                      "processRound": 4,
                      "expireRound": 260
                    }
                  ],
                  "contests": [],
                  "events": [],
                  "scorePreview": {}
                }
                """);
    }

    private static JSONObject inquireWithBorderlineRemoteTaskAgainstTaskRacerOpponent() {
        JSONObject inquire = inquireWithBorderlineRemoteTaskDetour();
        inquire.put("matchId", "M-TASK-INTENT-BIAS-TASK-RACER");
        inquire.getJSONArray("players").add(JSON.parseObject("""
                {
                  "playerId": 2,
                  "teamId": "RED",
                  "name": "unknown-task-runner",
                  "state": "IDLE",
                  "currentNodeId": "S14",
                  "nextNodeId": "",
                  "verified": false,
                  "delivered": false,
                  "freshness": 92.0,
                  "goodFruit": 90,
                  "badFruit": 0,
                  "guardActionPoint": 0,
                  "taskScore": 90,
                  "resources": {},
                  "buffs": []
                }
                """));
        return inquire;
    }

    private static JSONObject inquireWithSplitTaskAndResourceOpportunity() {
        JSONObject inquire = inquireWithBorderlineRemoteTaskDetour();
        inquire.put("matchId", "M-TASK-OPPORTUNITY-VS-RESOURCE");
        JSONArray nodes = inquire.getJSONArray("nodes");
        nodes.add(JSON.parseObject("""
                {
                  "nodeId": "S08",
                  "nodeType": "STATION",
                  "hasObstacle": false,
                  "resourceStock": {
                    "ICE_BOX": 1
                  }
                }
                """));
        JSONArray edges = inquire.getJSONArray("edges");
        edges.add(JSON.parseObject("""
                {
                  "edgeId": "E-S03-S08",
                  "fromNodeId": "S03",
                  "toNodeId": "S08",
                  "distance": 10,
                  "routeType": "ROAD",
                  "bidirectional": true
                }
                """));
        edges.add(JSON.parseObject("""
                {
                  "edgeId": "E-S08-S14",
                  "fromNodeId": "S08",
                  "toNodeId": "S14",
                  "distance": 14,
                  "routeType": "ROAD",
                  "bidirectional": true
                }
                """));
        inquire.getJSONArray("players").getJSONObject(0).put("taskScore", 0);
        return inquire;
    }

    private static JSONObject inquireAtS04WithSlackTaskAndFuel() {
        return JSON.parseObject("""
                {
                  "matchId": "M-S04-FUEL-FIRST",
                  "round": 95,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S04",
                      "nodeType": "DOCK",
                      "processType": "BOARD",
                      "processRound": 7,
                      "hasObstacle": false,
                      "resourceStock": {
                        "SHORT_HORSE": 1,
                        "BOAT_RIGHT": 1
                      }
                    },
                    {
                      "nodeId": "S05",
                      "nodeType": "WATER_STATION",
                      "processType": "WATER_TRANSFER",
                      "processRound": 6,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S09",
                      "nodeType": "STATION",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S04-S05",
                      "fromNodeId": "S04",
                      "toNodeId": "S05",
                      "distance": 44,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S05-S09",
                      "fromNodeId": "S05",
                      "toNodeId": "S09",
                      "distance": 48,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S09-S14",
                      "fromNodeId": "S09",
                      "toNodeId": "S14",
                      "distance": 40,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "BLUE",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "S04",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 94.9,
                      "goodFruit": 100,
                      "badFruit": 0,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "taskScore": 0,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "RED",
                      "name": "full-rules-runner-2",
                      "state": "PROCESSING",
                      "currentNodeId": "S04",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 95.0,
                      "goodFruit": 100,
                      "badFruit": 0,
                      "guardActionPoint": 1,
                      "taskScore": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_002",
                      "nodeId": "S04",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "CLAIM_TASK",
                      "processRound": 4,
                      "score": 30,
                      "expireRound": 221
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireProcessedS04WithReachableS07Task() {
        return JSON.parseObject("""
                {
                  "matchId": "M-S04-S07-DETOUR",
                  "round": 106,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S04",
                      "nodeType": "DOCK",
                      "processType": "BOARD",
                      "processRound": 7,
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S05",
                      "nodeType": "WATER_STATION",
                      "processType": "WATER_TRANSFER",
                      "processRound": 6,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S07",
                      "nodeType": "STATION",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S09",
                      "nodeType": "STATION",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S04-S05",
                      "fromNodeId": "S04",
                      "toNodeId": "S05",
                      "distance": 44,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S05-S09",
                      "fromNodeId": "S05",
                      "toNodeId": "S09",
                      "distance": 48,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S04-S07",
                      "fromNodeId": "S04",
                      "toNodeId": "S07",
                      "distance": 54,
                      "routeType": "BRANCH",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S07-S09",
                      "fromNodeId": "S07",
                      "toNodeId": "S09",
                      "distance": 46,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S09-S14",
                      "fromNodeId": "S09",
                      "toNodeId": "S14",
                      "distance": 80,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "BLUE",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "S04",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 92.0,
                      "goodFruit": 99,
                      "badFruit": 0,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "taskScore": 30,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "RED",
                      "name": "full-rules-runner-2",
                      "state": "MOVING",
                      "currentNodeId": "S04",
                      "nextNodeId": "S05",
                      "verified": false,
                      "delivered": false,
                      "freshness": 92.0,
                      "goodFruit": 97,
                      "badFruit": 2,
                      "guardActionPoint": 1,
                      "taskScore": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_004",
                      "nodeId": "S07",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "STATION_PROCESS",
                      "processRound": 4,
                      "score": 30,
                      "expireRound": 320
                    }
                  ],
                  "messages": [
                    {
                      "type": "PROCESS_COMPLETE",
                      "payload": {
                        "playerId": 1,
                        "processType": "BOARD",
                        "targetNodeId": "S04"
                      }
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject processedS04WithHighTaskScore() {
        JSONObject inquire = inquireProcessedS04WithReachableS07Task();
        inquire.getJSONArray("players").getJSONObject(0).put("taskScore", 160);
        return inquire;
    }

    private static JSONObject processedS04WithHighTaskScoreNoOpponentPressure() {
        JSONObject inquire = processedS04WithHighTaskScore();
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "unknown-runner");
        opponent.put("state", "IDLE");
        opponent.put("currentNodeId", "S14");
        opponent.put("nextNodeId", "");
        opponent.put("delivered", true);
        opponent.put("taskScore", 0);
        opponent.put("guardActionPoint", 0);
        return inquire;
    }

    private static JSONObject inquireProcessedS04WithMediumTaskOpponentAndSafetyScore() {
        JSONObject inquire = inquireProcessedS04WithReachableS07Task();
        inquire.put("round", 320);
        inquire.getJSONArray("nodes").add(JSON.parseObject("""
                {
                  "nodeId": "S06",
                  "nodeType": "STATION",
                  "hasObstacle": false,
                  "resourceStock": {}
                }
                """));
        inquire.getJSONArray("edges").add(JSON.parseObject("""
                {
                  "edgeId": "E-S04-S06",
                  "fromNodeId": "S04",
                  "toNodeId": "S06",
                  "distance": 10,
                  "routeType": "BRANCH",
                  "bidirectional": true
                }
                """));
        JSONObject task = inquire.getJSONArray("tasks").getJSONObject(0);
        task.put("nodeId", "S06");
        task.put("score", 50);
        JSONObject self = inquire.getJSONArray("players").getJSONObject(0);
        self.put("taskScore", 90);
        self.put("freshness", 82.0D);
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "unknown-runner");
        opponent.put("playerName", "unknown-runner");
        opponent.put("state", "MOVING");
        opponent.put("currentNodeId", "S04");
        opponent.put("nextNodeId", "S05");
        opponent.put("taskScore", 90);
        opponent.put("guardActionPoint", 1);
        opponent.put("resources", new JSONObject());
        opponent.put("squadAvailable", 8);
        opponent.put("squadInFlight", 0);
        return inquire;
    }

    private static JSONObject inquireMovingS07ToGuardedS09InStopLoss() {
        JSONObject inquire = inquireProcessedS04WithReachableS07Task();
        inquire.put("round", 260);
        JSONObject s09 = inquire.getJSONArray("nodes").stream()
                .map(JSONObject.class::cast)
                .filter(node -> "S09".equals(node.getString("nodeId")))
                .findFirst()
                .orElseThrow();
        s09.put("guard", JSON.parseObject("""
                {
                  "active": true,
                  "ownerTeamId": "RED",
                  "defense": 2
                }
                """));
        inquire.getJSONArray("edges").add(JSON.parseObject("""
                {
                  "edgeId": "E-S07-S05",
                  "fromNodeId": "S07",
                  "toNodeId": "S05",
                  "distance": 64,
                  "routeType": "BRANCH",
                  "bidirectional": true
                }
                """));
        JSONObject self = inquire.getJSONArray("players").getJSONObject(0);
        self.put("state", "MOVING");
        self.put("currentNodeId", "S07");
        self.put("nextNodeId", "S09");
        self.put("taskScore", 90);
        self.put("freshness", 94.4D);
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "unknown-runner");
        opponent.put("playerName", "unknown-runner");
        opponent.put("state", "MOVING");
        opponent.put("currentNodeId", "S09");
        opponent.put("nextNodeId", "S10");
        opponent.put("taskScore", 90);
        opponent.put("guardActionPoint", 1);
        return inquire;
    }

    private static JSONObject inquireMovingS07ToGuardedS09WithBlockedDeliveryPressure() {
        JSONObject inquire = inquireMovingS07ToGuardedS09InStopLoss();
        inquire.put("round", 232);
        JSONObject self = inquire.getJSONArray("players").getJSONObject(0);
        self.put("taskScore", 120);
        self.put("freshness", 96.0D);
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("state", "PROCESSING");
        opponent.put("currentNodeId", "S09");
        opponent.put("nextNodeId", "");
        opponent.put("taskScore", 60);
        inquire.getJSONArray("edges").removeIf(edge ->
                "E-S09-S14".equals(((JSONObject) edge).getString("edgeId")));
        JSONObject s10 = JSON.parseObject("""
                {
                  "nodeId": "S10",
                  "nodeType": "KEY_PASS",
                  "hasObstacle": true
                }
                """);
        inquire.getJSONArray("nodes").add(s10);
        inquire.getJSONArray("edges").add(JSON.parseObject("""
                {
                  "edgeId": "E-S09-S10",
                  "fromNodeId": "S09",
                  "toNodeId": "S10",
                  "distance": 36,
                  "routeType": "ROAD",
                  "bidirectional": true
                }
                """));
        inquire.getJSONArray("edges").add(JSON.parseObject("""
                {
                  "edgeId": "E-S10-S14",
                  "fromNodeId": "S10",
                  "toNodeId": "S14",
                  "distance": 40,
                  "routeType": "ROAD",
                  "bidirectional": true
                }
                """));
        return inquire;
    }

    private static JSONObject inquireProcessedS04WithReachableS09WaterTask() {
        JSONObject inquire = inquireProcessedS04WithReachableS07Task();
        inquire.put("matchId", "M-S04-WATER-CHAIN");
        inquire.getJSONArray("tasks").add(JSON.parseObject("""
                {
                  "taskId": "T_005",
                  "nodeId": "S09",
                  "active": true,
                  "completed": false,
                  "failed": false,
                  "processType": "CLAIM_TASK",
                  "processRound": 3,
                  "score": 30,
                  "routeBucket": "WATER",
                  "expireRound": 320
                }
                """));
        return inquire;
    }

    private static JSONObject inquireProcessedS04WithTaskPressureOnWaterChain() {
        JSONObject inquire = inquireProcessedS04WithReachableS09WaterTask();
        inquire.put("matchId", "M-S04-WATER-CHAIN-PRESSURE");
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "champion-planner");
        opponent.put("state", "MOVING");
        opponent.put("currentNodeId", "S05");
        opponent.put("nextNodeId", "S09");
        opponent.put("taskScore", 60);
        opponent.put("guardActionPoint", 4);
        return inquire;
    }

    private static JSONObject inquireProcessedS04WithChampionDeepWaterTaskChain() {
        JSONObject inquire = inquireProcessedS04WithReachableS07Task();
        inquire.put("matchId", "M-S04-DEEP-WATER-CHAIN-PRESSURE");
        inquire.getJSONArray("nodes").add(JSON.parseObject("""
                {
                  "nodeId": "S10",
                  "nodeType": "KEY_PASS",
                  "hasObstacle": false
                }
                """));
        inquire.getJSONArray("edges").add(JSON.parseObject("""
                {
                  "edgeId": "E-S09-S10",
                  "fromNodeId": "S09",
                  "toNodeId": "S10",
                  "distance": 40,
                  "routeType": "ROAD",
                  "bidirectional": true
                }
                """));
        inquire.getJSONArray("edges").add(JSON.parseObject("""
                {
                  "edgeId": "E-S10-S14",
                  "fromNodeId": "S10",
                  "toNodeId": "S14",
                  "distance": 80,
                  "routeType": "ROAD",
                  "bidirectional": true
                }
                """));
        inquire.getJSONArray("tasks").add(JSON.parseObject("""
                {
                  "taskId": "T_006",
                  "nodeId": "S10",
                  "active": true,
                  "completed": false,
                  "failed": false,
                  "processType": "PASS_NODE",
                  "processRound": 4,
                  "score": 30,
                  "routeBucket": "WATER",
                  "expireRound": 270
                }
                """));
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "advanced-full-rules-2");
        opponent.put("state", "MOVING");
        opponent.put("currentNodeId", "S04");
        opponent.put("nextNodeId", "S05");
        opponent.put("taskScore", 0);
        opponent.put("guardActionPoint", 4);
        return inquire;
    }

    private static JSONObject inquireProcessedDynamicDockWithWaterTaskChain() {
        return JSON.parseObject("""
                {
                  "matchId": "M-DYNAMIC-WATER-CHAIN",
                  "round": 106,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "DCK_A",
                      "nodeType": "DOCK",
                      "processType": "BOARD",
                      "processRound": 7,
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "MID_WATER",
                      "nodeType": "WATER_STATION",
                      "processType": "WATER_TRANSFER",
                      "processRound": 6,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "TASK_HUB",
                      "nodeType": "STATION",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "GATE_Z",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-DCK-GATE",
                      "fromNodeId": "DCK_A",
                      "toNodeId": "GATE_Z",
                      "distance": 20,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-DCK-MID",
                      "fromNodeId": "DCK_A",
                      "toNodeId": "MID_WATER",
                      "distance": 12,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-MID-TASK",
                      "fromNodeId": "MID_WATER",
                      "toNodeId": "TASK_HUB",
                      "distance": 12,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-TASK-GATE",
                      "fromNodeId": "TASK_HUB",
                      "toNodeId": "GATE_Z",
                      "distance": 20,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "BLUE",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "DCK_A",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 92.0,
                      "goodFruit": 99,
                      "badFruit": 0,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "taskScore": 30,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_DYNAMIC_WATER",
                      "nodeId": "TASK_HUB",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "CLAIM_TASK",
                      "processRound": 3,
                      "score": 30,
                      "routeBucket": "WATER",
                      "expireRound": 320
                    }
                  ],
                  "messages": [
                    {
                      "type": "PROCESS_COMPLETE",
                      "payload": {
                        "playerId": 1,
                        "processType": "BOARD",
                        "targetNodeId": "DCK_A"
                      }
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireWithGateContest() {
        return JSON.parseObject("""
                {
                  "matchId": "M-TEST",
                  "round": 410,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [],
                  "edges": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S14",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 3,
                      "badFruit": 3,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "contests": [
                    {
                      "contestId": "C-GATE",
                      "contestType": "GATE",
                      "roundIndex": 1,
                      "redPlayerId": 1,
                      "bluePlayerId": 2,
                      "deadlineRound": 411,
                      "resolved": false
                    }
                  ]
                }
                """);
    }

    private static JSONObject inquireAtDynamicProcessStation() {
        return JSON.parseObject("""
                {
                  "matchId": "M-DYNAMIC-PROCESS",
                  "round": 31,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "X02",
                      "processType": "TRANSFER",
                      "processRound": 4,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S14",
                      "type": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "X02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.0,
                      "goodFruit": 96,
                      "badFruit": 2,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireProcessedDynamicPalaceStationWithWindowFuel() {
        return JSON.parseObject("""
                {
                  "matchId": "M-DYNAMIC-PALACE-FUEL",
                  "round": 400,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "X13",
                      "nodeType": "PALACE_STATION",
                      "processType": "PALACE_TRANSFER",
                      "processRound": 5,
                      "hasObstacle": false,
                      "resourceStock": {
                        "PASS_TOKEN": 1
                      }
                    },
                    {
                      "nodeId": "X10",
                      "nodeType": "KEY_PASS",
                      "processType": "PASS_TRANSFER",
                      "hasObstacle": false,
                      "guard": {
                        "active": true,
                        "ownerTeamId": "BLUE",
                        "defense": 4
                      }
                    },
                    {
                      "nodeId": "X14",
                      "nodeType": "GATE",
                      "processType": "VERIFY",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S15",
                      "nodeType": "FINISH",
                      "terminal": true,
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "fromNodeId": "X13",
                      "toNodeId": "X14",
                      "distance": 5,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "fromNodeId": "X14",
                      "toNodeId": "S15",
                      "distance": 2,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "X13",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 64.0,
                      "goodFruit": 72,
                      "badFruit": 3,
                      "guardActionPoint": 0,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [],
                  "contests": [],
                  "events": [
                    {
                      "type": "PROCESS_COMPLETE",
                      "payload": {
                        "playerId": 1,
                        "targetNodeId": "X13"
                      }
                    }
                  ]
                }
                """);
    }

    private static JSONObject inquireAtDynamicKeyPassWithOpponentBeyond() {
        return JSON.parseObject("""
                {
                  "matchId": "M-DYNAMIC-KEY-PASS-BEYOND",
                  "round": 160,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "X10",
                      "nodeType": "KEY_PASS",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "X14",
                      "nodeType": "GATE",
                      "processType": "VERIFY",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S15",
                      "nodeType": "FINISH",
                      "terminal": true,
                      "hasObstacle": false,
                      "resourceStock": {}
                    }
                  ],
                  "edges": [
                    {
                      "fromNodeId": "X10",
                      "toNodeId": "X14",
                      "distance": 5,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "fromNodeId": "X14",
                      "toNodeId": "S15",
                      "distance": 2,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "X10",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 92.0,
                      "goodFruit": 82,
                      "badFruit": 0,
                      "taskScore": 0,
                      "guardActionPoint": 4,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "X14",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 80,
                      "badFruit": 0,
                      "taskScore": 0,
                      "guardActionPoint": 4,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireAfterProcessDrawRetryLimit() {
        return inquireAfterProcessDrawRetryLimit(1, 397);
    }

    private static JSONObject inquireAfterProcessDrawRetryLimit(int playerId, int round) {
        return JSON.parseObject("""
                {
                  "matchId": "M-PROCESS-DRAW",
                  "round": %d,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S04",
                      "processType": "BOARD",
                      "processRound": 7,
                      "hasObstacle": false
                    }
                  ],
                  "edges": [],
                  "players": [
                    {
                      "playerId": %d,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S04",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 77.0,
                      "goodFruit": 42,
                      "badFruit": 2,
                      "guardActionPoint": 0,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "actionResults": [
                    {
                      "playerId": %d,
                      "action": "PROCESS",
                      "targetNodeId": "S04",
                      "errorCode": "WINDOW_DRAW_RETRY_LIMIT",
                      "accepted": false
                    }
                  ],
                  "contests": []
                }
                """.formatted(round, playerId, playerId));
    }

    private static JSONObject inquireAtProcessStation(int playerId, int round) {
        return JSON.parseObject("""
                {
                  "matchId": "M-PROCESS-DRAW",
                  "round": %d,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S04",
                      "processType": "BOARD",
                      "processRound": 7,
                      "hasObstacle": false
                    }
                  ],
                  "edges": [],
                  "players": [
                    {
                      "playerId": %d,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S04",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 77.0,
                      "goodFruit": 42,
                      "badFruit": 2,
                      "guardActionPoint": 0,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "contests": []
                }
                """.formatted(round, playerId));
    }

    private static JSONObject inquireAtSharedProcessStation(int selfPlayerId, int opponentPlayerId,
                                                            String opponentState) {
        boolean opponentProcessing = "PROCESSING".equals(opponentState);
        return JSON.parseObject("""
                {
                  "matchId": "M-SHARED-PROCESS",
                  "round": 42,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S02",
                      "processType": "TRANSFER",
                      "processRound": 4,
                      "hasObstacle": false
                    }
                  ],
                  "edges": [],
                  "players": [
                    {
                      "playerId": %d,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 97.68,
                      "goodFruit": 100,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": %d,
                      "teamId": "BLUE",
                      "state": "%s",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 97.68,
                      "goodFruit": 100,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "messages": %s,
                  "tasks": [],
                  "contests": []
                }
                """.formatted(selfPlayerId, opponentPlayerId, opponentState,
                opponentProcessing ? """
                        [
                          {
                            "type": "PROCESS_PROGRESS",
                            "round": 42,
                            "payload": {
                              "playerId": %d,
                              "processType": "TRANSFER",
                              "targetNodeId": "S02",
                              "remainingRound": 3
                            }
                          }
                        ]
                        """.formatted(opponentPlayerId) : "[]"));
    }

    private static JSONObject inquireWithProcessCompleteAtS02(int playerId, int round) {
        return JSON.parseObject("""
                {
                  "matchId": "M-PROCESS-REQUIRED-RECOVERY",
                  "round": %d,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S02",
                      "processType": "TRANSFER",
                      "processRound": 4,
                      "hasObstacle": false
                    }
                  ],
                  "edges": [],
                  "players": [
                    {
                      "playerId": %d,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.5,
                      "goodFruit": 100,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "events": [
                    {
                      "type": "PROCESS_COMPLETE",
                      "round": %d,
                      "payload": {
                        "playerId": %d,
                        "targetNodeId": "S02"
                      }
                    }
                  ],
                  "contests": []
                }
                """.formatted(round, playerId, round - 1, playerId));
    }

    private static JSONObject inquireMoveRejectedByProcessRequiredAtS02(int playerId, int round) {
        return JSON.parseObject("""
                {
                  "matchId": "M-PROCESS-REQUIRED-RECOVERY",
                  "round": %d,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S02",
                      "processType": "TRANSFER",
                      "processRound": 4,
                      "hasObstacle": false
                    }
                  ],
                  "edges": [],
                  "players": [
                    {
                      "playerId": %d,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.4,
                      "goodFruit": 100,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "actionResults": [
                    {
                      "playerId": %d,
                      "action": "MOVE",
                      "errorCode": "PROCESS_REQUIRED",
                      "accepted": false
                    }
                  ],
                  "contests": []
                }
                """.formatted(round, playerId, playerId));
    }

    private static JSONObject inquireAfterDockWindowDraw() {
        return JSON.parseObject("""
                {
                  "matchId": "M-DOCK-DRAW",
                  "round": 441,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S04",
                      "processType": "BOARD",
                      "processRound": 7,
                      "hasObstacle": false
                    }
                  ],
                  "edges": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S04",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 75.0,
                      "goodFruit": 42,
                      "badFruit": 2,
                      "guardActionPoint": 0,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "events": [
                    {
                      "type": "WINDOW_CONTEST_DRAW",
                      "round": 437,
                      "payload": {
                        "contestType": "DOCK",
                        "targetNodeId": "S04",
                        "redPlayerId": 1,
                        "bluePlayerId": 2
                      }
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireWithSuppressedContest() {
        return JSON.parseObject("""
                {
                  "matchId": "M-SUPPRESSED-WINDOW",
                  "round": 111,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [],
                  "edges": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S04",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 3,
                      "badFruit": 3,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "resources": {
                        "SHORT_HORSE": 1
                      },
                      "buffs": []
                    }
                  ],
                  "contests": [
                    {
                      "contestId": "SUPPRESSED:DOCK:S04",
                      "contestType": "DOCK",
                      "roundIndex": 3,
                      "redPlayerId": 1,
                      "bluePlayerId": 2,
                      "deadlineRound": 111,
                      "status": "SUPPRESSED",
                      "resolved": false
                    }
                  ]
                }
                """);
    }

    private static JSONObject inquireAfterRepeatedMirroredDockWindowReveal() {
        return JSON.parseObject("""
                {
                  "matchId": "M-MIRROR-DOCK",
                  "round": 46,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S02",
                      "processType": "TRANSFER",
                      "processRound": 4,
                      "hasObstacle": false
                    }
                  ],
                  "edges": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "CONTESTING",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.0,
                      "goodFruit": 96,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "state": "CONTESTING",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.0,
                      "goodFruit": 96,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "events": [
                    {
                      "type": "WINDOW_CARD_REVEAL",
                      "round": 44,
                      "payload": {
                        "contestId": "C_043_001",
                        "roundIndex": 1,
                        "redCard": "XIAN_GONG",
                        "blueCard": "XIAN_GONG",
                        "winner": "DRAW",
                        "redPoint": 0,
                        "bluePoint": 0
                      }
                    },
                    {
                      "type": "WINDOW_CARD_REVEAL",
                      "round": 45,
                      "payload": {
                        "contestId": "C_043_001",
                        "roundIndex": 2,
                        "redCard": "XIAN_GONG",
                        "blueCard": "XIAN_GONG",
                        "winner": "DRAW",
                        "redPoint": 0,
                        "bluePoint": 0
                      }
                    }
                  ],
                  "contests": [
                    {
                      "contestId": "C_043_001",
                      "contestType": "DOCK",
                      "targetNodeId": "S02",
                      "roundIndex": 3,
                      "totalRounds": 3,
                      "redPlayerId": 1,
                      "bluePlayerId": 2,
                      "deadlineRound": 46,
                      "resolved": false
                    }
                  ]
                }
                """);
    }

    private static JSONObject inquireAfterSingleMirroredDockWindowReveal(int round, int revealRoundIndex,
                                                                        int contestRoundIndex) {
        return JSON.parseObject("""
                {
                  "matchId": "M-MIRROR-MEMORY",
                  "round": %d,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S02",
                      "processType": "TRANSFER",
                      "processRound": 4,
                      "hasObstacle": false
                    }
                  ],
                  "edges": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "CONTESTING",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.0,
                      "goodFruit": 96,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "state": "CONTESTING",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.0,
                      "goodFruit": 96,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "events": [
                    {
                      "type": "WINDOW_CARD_REVEAL",
                      "round": %d,
                      "payload": {
                        "contestId": "C_043_001",
                        "roundIndex": %d,
                        "redCard": "XIAN_GONG",
                        "blueCard": "XIAN_GONG",
                        "winner": "DRAW",
                        "redPoint": 0,
                        "bluePoint": 0
                      }
                    }
                  ],
                  "contests": [
                    {
                      "contestId": "C_043_001",
                      "contestType": "DOCK",
                      "targetNodeId": "S02",
                      "roundIndex": %d,
                      "totalRounds": 3,
                      "redPlayerId": 1,
                      "bluePlayerId": 2,
                      "deadlineRound": %d,
                      "resolved": false
                    }
                  ]
                }
                """.formatted(round, round - 1, revealRoundIndex, contestRoundIndex, round));
    }

    private static JSONObject inquireAfterOpponentAbstainDockWindowDraw() {
        return JSON.parseObject("""
                {
                  "matchId": "M-ABSTAIN-DOCK",
                  "round": 45,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S02",
                      "processType": "TRANSFER",
                      "processRound": 4,
                      "hasObstacle": false
                    }
                  ],
                  "edges": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "CONTESTING",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.0,
                      "goodFruit": 96,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "state": "CONTESTING",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.0,
                      "goodFruit": 96,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "events": [
                    {
                      "type": "WINDOW_CARD_REVEAL",
                      "round": 44,
                      "payload": {
                        "contestId": "C_043_001",
                        "roundIndex": 1,
                        "redCard": "XIAN_GONG",
                        "blueCard": "ABSTAIN",
                        "winner": "DRAW",
                        "redPoint": 0,
                        "bluePoint": 0
                      }
                    }
                  ],
                  "contests": [
                    {
                      "contestId": "C_043_001",
                      "contestType": "DOCK",
                      "targetNodeId": "S02",
                      "roundIndex": 2,
                      "totalRounds": 3,
                      "redPlayerId": 1,
                      "bluePlayerId": 2,
                      "deadlineRound": 45,
                      "resolved": false
                    }
                  ]
                }
                """);
    }

    private static JSONObject inquireNextDockWindowAfterOpponentAbstainDraw() {
        return JSON.parseObject("""
                {
                  "matchId": "M-ABSTAIN-DOCK",
                  "round": 51,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S02",
                      "processType": "TRANSFER",
                      "processRound": 4,
                      "hasObstacle": false
                    }
                  ],
                  "edges": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "CONTESTING",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.0,
                      "goodFruit": 94,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "state": "CONTESTING",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.0,
                      "goodFruit": 98,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "contests": [
                    {
                      "contestId": "C_050_002",
                      "contestType": "DOCK",
                      "targetNodeId": "S02",
                      "roundIndex": 1,
                      "totalRounds": 3,
                      "redPlayerId": 1,
                      "bluePlayerId": 2,
                      "deadlineRound": 51,
                      "resolved": false
                    }
                  ]
                }
                """);
    }

    private static JSONObject inquireInitialDockWindowAgainst(String opponentName, int opponentSquadAvailable) {
        return JSON.parseObject("""
                {
                  "matchId": "M-INITIAL-DOCK-PROFILE",
                  "round": 44,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S02",
                      "processType": "TRANSFER",
                      "processRound": 4,
                      "hasObstacle": false
                    }
                  ],
                  "edges": [],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "name": "all-purpose-1",
                      "state": "CONTESTING",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.0,
                      "goodFruit": 100,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "squadAvailable": 7,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "name": "%s",
                      "state": "CONTESTING",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.0,
                      "goodFruit": 100,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "squadAvailable": %d,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "contests": [
                    {
                      "contestId": "C_043_001",
                      "contestType": "DOCK",
                      "targetNodeId": "S02",
                      "roundIndex": 1,
                      "totalRounds": 3,
                      "redPlayerId": 1,
                      "bluePlayerId": 2,
                      "deadlineRound": 44,
                      "resolved": false
                    }
                  ]
                }
                """.formatted(opponentName, opponentSquadAvailable));
    }

    private static JSONObject inquireLateAtPalaceStation() {
        return JSON.parseObject("""
                {
                  "matchId": "M-LATE-S13",
                  "round": 592,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S13",
                      "processType": "PALACE_TRANSFER",
                      "processRound": 5,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S13-S14",
                      "fromNodeId": "S13",
                      "toNodeId": "S14",
                      "distance": 5,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S13",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 64.0,
                      "goodFruit": 72,
                      "badFruit": 3,
                      "guardActionPoint": 0,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireLateAtPalaceStationWithLowValueTask() {
        return JSON.parseObject("""
                {
                  "matchId": "M-LATE-S13-TASK",
                  "round": 415,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S13",
                      "nodeType": "PALACE_STATION",
                      "processType": "PALACE_TRANSFER",
                      "processRound": 5,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S15",
                      "nodeType": "FINISH",
                      "terminal": true,
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S13-S14",
                      "fromNodeId": "S13",
                      "toNodeId": "S14",
                      "distance": 18,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S14-S15",
                      "fromNodeId": "S14",
                      "toNodeId": "S15",
                      "distance": 10,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S13",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 75.8,
                      "goodFruit": 98,
                      "badFruit": 0,
                      "guardActionPoint": 4,
                      "rushTacticUsedCount": 0,
                      "taskScore": 45,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "state": "DELIVERED",
                      "currentNodeId": "S15",
                      "nextNodeId": "",
                      "verified": true,
                      "delivered": true,
                      "freshness": 73.0,
                      "goodFruit": 97,
                      "badFruit": 2,
                      "guardActionPoint": 4,
                      "taskScore": 45,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_008",
                      "nodeId": "S13",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "STATION_PROCESS",
                      "processRound": 5,
                      "requiredResourceTypes": [],
                      "score": 15,
                      "expireRound": 420
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireWithTaskRacerLeadingNearestTask() {
        return JSON.parseObject("""
                {
                  "matchId": "M-ANTI-ADVANCED",
                  "round": 67,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S02",
                      "processType": "TRANSFER",
                      "processRound": 4,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S03",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S04",
                      "processType": "BOARD",
                      "processRound": 7,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S07",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S09",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S10",
                      "hasObstacle": true
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S02-S03",
                      "fromNodeId": "S02",
                      "toNodeId": "S03",
                      "distance": 25,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S02-S04",
                      "fromNodeId": "S02",
                      "toNodeId": "S04",
                      "distance": 20,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S03-S07",
                      "fromNodeId": "S03",
                      "toNodeId": "S07",
                      "distance": 54,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S07-S09",
                      "fromNodeId": "S07",
                      "toNodeId": "S09",
                      "distance": 46,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S04-S05",
                      "fromNodeId": "S04",
                      "toNodeId": "S05",
                      "distance": 44,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S05-S09",
                      "fromNodeId": "S05",
                      "toNodeId": "S09",
                      "distance": 48,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S09-S10",
                      "fromNodeId": "S09",
                      "toNodeId": "S10",
                      "distance": 40,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S10-S14",
                      "fromNodeId": "S10",
                      "toNodeId": "S14",
                      "distance": 80,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.4,
                      "goodFruit": 96,
                      "badFruit": 2,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "name": "advanced-full-rules-2",
                      "state": "MOVING",
                      "currentNodeId": "S02",
                      "nextNodeId": "S04",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.6,
                      "goodFruit": 96,
                      "badFruit": 2,
                      "guardActionPoint": 1,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_001",
                      "nodeId": "S03",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "PASS_NODE",
                      "processRound": 3,
                      "score": 30,
                      "expireRound": 221
                    },
                    {
                      "taskId": "T_002",
                      "nodeId": "S04",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "CLAIM_TASK",
                      "processRound": 4,
                      "score": 30,
                      "expireRound": 221
                    }
                  ],
                  "messages": [
                    {
                      "type": "PROCESS_COMPLETE",
                      "payload": {
                        "playerId": 1,
                        "processType": "TRANSFER",
                        "targetNodeId": "S02"
                      }
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireWithTaskRacerSmallLeadOnWaterTask() {
        return JSON.parseObject("""
                {
                  "matchId": "M-CLOSE-TASK-RACE",
                  "round": 67,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S02",
                      "processType": "TRANSFER",
                      "processRound": 4,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S03",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S04",
                      "processType": "BOARD",
                      "processRound": 7,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S05",
                      "processType": "WATER_TRANSFER",
                      "processRound": 6,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S09",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S10",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S02-S03",
                      "fromNodeId": "S02",
                      "toNodeId": "S03",
                      "distance": 25,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S03-S09",
                      "fromNodeId": "S03",
                      "toNodeId": "S09",
                      "distance": 40,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S02-S04",
                      "fromNodeId": "S02",
                      "toNodeId": "S04",
                      "distance": 20,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S04-S05",
                      "fromNodeId": "S04",
                      "toNodeId": "S05",
                      "distance": 30,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S05-S09",
                      "fromNodeId": "S05",
                      "toNodeId": "S09",
                      "distance": 30,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S09-S10",
                      "fromNodeId": "S09",
                      "toNodeId": "S10",
                      "distance": 40,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S10-S14",
                      "fromNodeId": "S10",
                      "toNodeId": "S14",
                      "distance": 80,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.4,
                      "goodFruit": 96,
                      "badFruit": 2,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "name": "advanced-full-rules-2",
                      "state": "MOVING",
                      "currentNodeId": "S02",
                      "nextNodeId": "S04",
                      "currentEdgeCost": 28,
                      "moveProgressRound": 2,
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.6,
                      "goodFruit": 96,
                      "badFruit": 2,
                      "guardActionPoint": 1,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_002",
                      "nodeId": "S04",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "CLAIM_TASK",
                      "processRound": 4,
                      "score": 30,
                      "expireRound": 221
                    }
                  ],
                  "messages": [
                    {
                      "type": "PROCESS_COMPLETE",
                      "payload": {
                        "playerId": 1,
                        "processType": "TRANSFER",
                        "targetNodeId": "S02"
                      }
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireWithTaskRacerFinishingClaimTaskBeforeArrival() {
        return JSON.parseObject("""
                {
                  "matchId": "M-CLAIM-TASK-SNIPED",
                  "round": 67,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S02",
                      "processType": "TRANSFER",
                      "processRound": 4,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S03",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S04",
                      "processType": "BOARD",
                      "processRound": 7,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S05",
                      "processType": "WATER_TRANSFER",
                      "processRound": 6,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S09",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S10",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S02-S03",
                      "fromNodeId": "S02",
                      "toNodeId": "S03",
                      "distance": 25,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S03-S09",
                      "fromNodeId": "S03",
                      "toNodeId": "S09",
                      "distance": 40,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S02-S04",
                      "fromNodeId": "S02",
                      "toNodeId": "S04",
                      "distance": 20,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S04-S05",
                      "fromNodeId": "S04",
                      "toNodeId": "S05",
                      "distance": 30,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S05-S09",
                      "fromNodeId": "S05",
                      "toNodeId": "S09",
                      "distance": 30,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S09-S10",
                      "fromNodeId": "S09",
                      "toNodeId": "S10",
                      "distance": 40,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S10-S14",
                      "fromNodeId": "S10",
                      "toNodeId": "S14",
                      "distance": 80,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.4,
                      "goodFruit": 96,
                      "badFruit": 2,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "name": "advanced-full-rules-2",
                      "state": "MOVING",
                      "currentNodeId": "S02",
                      "nextNodeId": "S04",
                      "currentEdgeCost": 28,
                      "moveProgressRound": 5,
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.6,
                      "goodFruit": 96,
                      "badFruit": 2,
                      "guardActionPoint": 1,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_002",
                      "nodeId": "S04",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "CLAIM_TASK",
                      "processRound": 4,
                      "score": 30,
                      "expireRound": 221
                    }
                  ],
                  "messages": [
                    {
                      "type": "PROCESS_COMPLETE",
                      "payload": {
                        "playerId": 1,
                        "processType": "TRANSFER",
                        "targetNodeId": "S02"
                      }
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireWithGenericOpponentJustEnteringWaterTaskCorridor() {
        JSONObject inquire = inquireWithTaskRacerFinishingClaimTaskBeforeArrival();
        inquire.put("matchId", "M-GENERIC-WATER-CORRIDOR-ENTRY");
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("name", "competitor-2");
        opponent.put("playerName", "competitor-2");
        opponent.put("moveProgressRound", 0);
        opponent.put("taskScore", 0);
        opponent.put("guardActionPoint", 1);
        opponent.put("squadAvailable", 8);
        opponent.put("squadInFlight", 0);
        JSONObject waterTask = inquire.getJSONArray("tasks").getJSONObject(0);
        waterTask.put("routeBucket", "WATER");
        inquire.getJSONArray("nodes").getJSONObject(2).put("nodeType", "DOCK");
        return inquire;
    }

    private static JSONObject inquireWithEqualFinishWaterTaskCorridor() {
        JSONObject inquire = inquireWithGenericOpponentJustEnteringWaterTaskCorridor();
        inquire.put("matchId", "M-EQUAL-FINISH-WATER-CORRIDOR");
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("currentEdgeCost", 28);
        opponent.put("moveProgressRound", 4);
        opponent.put("guardActionPoint", 3);
        return inquire;
    }

    private static JSONObject inquireWithEqualFinishWaterTaskCorridorAndRoadTaskBait() {
        JSONObject inquire = inquireWithEqualFinishWaterTaskCorridor();
        inquire.put("matchId", "M-EQUAL-FINISH-WATER-CORRIDOR-ROAD-BAIT");
        inquire.getJSONArray("players").getJSONObject(1).put("moveProgressRound", 5);
        inquire.getJSONArray("tasks").add(JSON.parseObject("""
                {
                  "taskId": "T_001",
                  "nodeId": "S03",
                  "active": true,
                  "completed": false,
                  "failed": false,
                  "processType": "PASS_NODE",
                  "processRound": 3,
                  "score": 30,
                  "routeBucket": "ROAD",
                  "expireRound": 221
                }
                """));
        inquire.getJSONArray("nodes").add(JSON.parseObject("""
                {
                  "nodeId": "S07",
                  "nodeType": "STATION",
                  "hasObstacle": false,
                  "resourceStock": {}
                }
                """));
        inquire.getJSONArray("edges").add(JSON.parseObject("""
                {
                  "edgeId": "E-S03-S07",
                  "fromNodeId": "S03",
                  "toNodeId": "S07",
                  "distance": 54,
                  "routeType": "ROAD",
                  "bidirectional": true
                }
                """));
        inquire.getJSONArray("edges").add(JSON.parseObject("""
                {
                  "edgeId": "E-S07-S09",
                  "fromNodeId": "S07",
                  "toNodeId": "S09",
                  "distance": 46,
                  "routeType": "ROAD",
                  "bidirectional": true
                }
                """));
        inquire.getJSONArray("tasks").add(JSON.parseObject("""
                {
                  "taskId": "T_004",
                  "nodeId": "S07",
                  "active": true,
                  "completed": false,
                  "failed": false,
                  "processType": "STATION_PROCESS",
                  "processRound": 4,
                  "score": 30,
                  "routeBucket": "ROAD",
                  "expireRound": 210
                }
                """));
        return inquire;
    }

    private static JSONObject inquireAtS02WithCloserRoadAndWaterTask() {
        return JSON.parseObject("""
                {
                  "matchId": "M-WATER-TASK-CHAIN",
                  "round": 68,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S02",
                      "processType": "TRANSFER",
                      "processRound": 4,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S03",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S04",
                      "nodeType": "DOCK",
                      "processType": "BOARD",
                      "processRound": 7,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S05",
                      "nodeType": "WATER_STATION",
                      "processType": "WATER_TRANSFER",
                      "processRound": 6,
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S09",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S02-S03",
                      "fromNodeId": "S02",
                      "toNodeId": "S03",
                      "distance": 12,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S03-S09",
                      "fromNodeId": "S03",
                      "toNodeId": "S09",
                      "distance": 72,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S02-S04",
                      "fromNodeId": "S02",
                      "toNodeId": "S04",
                      "distance": 28,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S04-S05",
                      "fromNodeId": "S04",
                      "toNodeId": "S05",
                      "distance": 30,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S05-S09",
                      "fromNodeId": "S05",
                      "toNodeId": "S09",
                      "distance": 30,
                      "routeType": "WATER",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S09-S14",
                      "fromNodeId": "S09",
                      "toNodeId": "S14",
                      "distance": 40,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "S02",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 96.4,
                      "goodFruit": 96,
                      "badFruit": 2,
                      "guardActionPoint": 2,
                      "rushTacticUsedCount": 0,
                      "taskScore": 30,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_ROAD",
                      "nodeId": "S03",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "PASS_NODE",
                      "processRound": 3,
                      "score": 45,
                      "routeBucket": "ROAD",
                      "expireRound": 221
                    },
                    {
                      "taskId": "T_WATER",
                      "nodeId": "S04",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "CLAIM_TASK",
                      "processRound": 4,
                      "score": 30,
                      "routeBucket": "WATER",
                      "expireRound": 221
                    }
                  ],
                  "messages": [
                    {
                      "type": "PROCESS_COMPLETE",
                      "payload": {
                        "playerId": 1,
                        "processType": "TRANSFER",
                        "targetNodeId": "S02"
                      }
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireWithTaskRacerAndRoadWaterChoice() {
        JSONObject inquire = inquireAtS02WithCloserRoadAndWaterTask();
        inquire.put("matchId", "M-TASK-RACER-ROAD-TEMPO");
        inquire.getJSONArray("players").add(JSON.parseObject("""
                {
                  "playerId": 2,
                  "teamId": "BLUE",
                  "name": "score-raider-2",
                  "state": "MOVING",
                  "currentNodeId": "S02",
                  "nextNodeId": "S03",
                  "currentEdgeCost": 12,
                  "moveProgressRound": 4,
                  "verified": false,
                  "delivered": false,
                  "freshness": 96.8,
                  "goodFruit": 96,
                  "badFruit": 1,
                  "guardActionPoint": 1,
                  "taskScore": 0,
                  "resources": {},
                  "buffs": []
                }
                """));
        return inquire;
    }

    private static JSONObject inquireWithCombatControllerAndRoadWaterChoice() {
        JSONObject inquire = inquireAtS02WithCloserRoadAndWaterTask();
        inquire.put("matchId", "M-COMBAT-ROAD-TASK-TEMPO");
        inquire.getJSONArray("players").add(JSON.parseObject("""
                {
                  "playerId": 2,
                  "teamId": "BLUE",
                  "name": "contest-controller-2",
                  "state": "IDLE",
                  "currentNodeId": "S09",
                  "nextNodeId": "",
                  "currentEdgeCost": 0,
                  "moveProgressRound": 0,
                  "verified": false,
                  "delivered": false,
                  "freshness": 96.8,
                  "goodFruit": 96,
                  "badFruit": 1,
                  "guardActionPoint": 4,
                  "taskScore": 0,
                  "resources": {},
                  "buffs": []
                }
                """));
        return inquire;
    }

    private static JSONObject inquireWithGenericOpponentThreateningWaterTask() {
        JSONObject inquire = inquireAtS02WithCloserRoadAndWaterTask();
        inquire.put("matchId", "M-GENERIC-TASK-INTERCEPT");
        inquire.getJSONArray("players").add(JSON.parseObject("""
                {
                  "playerId": 2,
                  "teamId": "BLUE",
                  "name": "baseline-demo-2",
                  "state": "MOVING",
                  "currentNodeId": "S02",
                  "nextNodeId": "S04",
                  "currentEdgeCost": 39,
                  "moveProgressRound": 0,
                  "verified": false,
                  "delivered": false,
                  "freshness": 96.8,
                  "goodFruit": 96,
                  "badFruit": 1,
                  "guardActionPoint": 2,
                  "taskScore": 30,
                  "resources": {},
                  "buffs": []
                }
                """));
        return inquire;
    }

    private static JSONObject inquireAtS09TaskNodeWithoutRequiredFuel() {
        return JSON.parseObject("""
                {
                  "matchId": "M-TASK-NODE-GUARD",
                  "round": 224,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S07",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S09",
                      "nodeType": "STATION",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S10",
                      "nodeType": "KEY_PASS",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S07-S09",
                      "fromNodeId": "S07",
                      "toNodeId": "S09",
                      "distance": 46,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S09-S10",
                      "fromNodeId": "S09",
                      "toNodeId": "S10",
                      "distance": 40,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S10-S14",
                      "fromNodeId": "S10",
                      "toNodeId": "S14",
                      "distance": 80,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "S09",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 86.0,
                      "goodFruit": 92,
                      "badFruit": 1,
                      "guardActionPoint": 3,
                      "rushTacticUsedCount": 0,
                      "taskScore": 120,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "name": "contest-controller-2",
                      "state": "MOVING",
                      "currentNodeId": "S07",
                      "nextNodeId": "S09",
                      "currentEdgeCost": 64,
                      "moveProgressRound": 45,
                      "verified": false,
                      "delivered": false,
                      "freshness": 87.0,
                      "goodFruit": 92,
                      "badFruit": 1,
                      "guardActionPoint": 4,
                      "taskScore": 0,
                      "resources": {
                        "SHORT_HORSE": 1
                      },
                      "buffs": []
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_005",
                      "nodeId": "S09",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "CLAIM_TASK",
                      "processRound": 3,
                      "requiredResourceTypes": ["FAST_HORSE", "SHORT_HORSE"],
                      "score": 30,
                      "routeBucket": "WATER",
                      "expireRound": 320
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireAtS09TaskNodeWithDistantOpponent() {
        JSONObject inquire = inquireAtS09TaskNodeWithoutRequiredFuel();
        inquire.put("matchId", "M-TASK-NODE-GUARD-DISTANT");
        inquire.getJSONArray("nodes").add(JSON.parseObject("""
                {
                  "nodeId": "S08",
                  "nodeType": "STATION",
                  "hasObstacle": false,
                  "resourceStock": {}
                }
                """));
        inquire.getJSONArray("edges").add(JSON.parseObject("""
                {
                  "edgeId": "E-S07-S08",
                  "fromNodeId": "S07",
                  "toNodeId": "S08",
                  "distance": 40,
                  "routeType": "ROAD",
                  "bidirectional": true
                }
                """));
        inquire.getJSONArray("edges").add(JSON.parseObject("""
                {
                  "edgeId": "E-S08-S09",
                  "fromNodeId": "S08",
                  "toNodeId": "S09",
                  "distance": 10,
                  "routeType": "ROAD",
                  "bidirectional": true
                }
                """));
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("state", "MOVING");
        opponent.put("currentNodeId", "S07");
        opponent.put("nextNodeId", "S08");
        opponent.put("currentEdgeCost", 40);
        opponent.put("moveProgressRound", 4);
        return inquire;
    }

    private static JSONObject inquireAtKeyPassWithMediumLead() {
        return JSON.parseObject("""
                {
                  "matchId": "M-KEY-PASS-GUARD-PRESSURE",
                  "round": 180,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S07",
                      "nodeType": "STATION",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S10",
                      "nodeType": "KEY_PASS",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false,
                      "resourceStock": {}
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S07-S10",
                      "fromNodeId": "S07",
                      "toNodeId": "S10",
                      "distance": 70,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S10-S14",
                      "fromNodeId": "S10",
                      "toNodeId": "S14",
                      "distance": 80,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "S10",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 88.0,
                      "goodFruit": 90,
                      "badFruit": 0,
                      "guardActionPoint": 2,
                      "rushTacticUsedCount": 0,
                      "taskScore": 80,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "name": "baseline-demo-2",
                      "state": "IDLE",
                      "currentNodeId": "S07",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 90,
                      "badFruit": 0,
                      "guardActionPoint": 1,
                      "taskScore": 0,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireAtS09WithHorseTaskAndFuel() {
        return JSON.parseObject("""
                {
                  "matchId": "M-S09-TASK",
                  "round": 221,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S09",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S09-S14",
                      "fromNodeId": "S09",
                      "toNodeId": "S14",
                      "distance": 20,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S09",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 88.0,
                      "goodFruit": 90,
                      "badFruit": 1,
                      "guardActionPoint": 2,
                      "rushTacticUsedCount": 0,
                      "taskScore": 30,
                      "resources": {
                        "FAST_HORSE": 1
                      },
                      "buffs": []
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_005",
                      "nodeId": "S09",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "CLAIM_TASK",
                      "processRound": 3,
                      "requiredResourceTypes": ["FAST_HORSE", "SHORT_HORSE"],
                      "score": 30,
                      "expireRound": 320
                    }
                  ],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireBeforeHighDefenseKeyGuard() {
        return JSON.parseObject("""
                {
                  "matchId": "M-HIGH-GUARD",
                  "round": 307,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S09",
                      "nodeType": "STATION",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S10",
                      "nodeType": "KEY_PASS",
                      "hasObstacle": false,
                      "guard": {
                        "active": true,
                        "defense": 6,
                        "ownerTeamId": "BLUE"
                      },
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S09-S10",
                      "fromNodeId": "S09",
                      "toNodeId": "S10",
                      "distance": 40,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S10-S14",
                      "fromNodeId": "S10",
                      "toNodeId": "S14",
                      "distance": 80,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S09",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 82.0,
                      "goodFruit": 91,
                      "badFruit": 0,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "taskScore": 60,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S10",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 87.0,
                      "goodFruit": 90,
                      "badFruit": 0,
                      "guardActionPoint": 1,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireBeforePredictedGuardOnNextHop() {
        JSONObject inquire = inquireBeforeHighDefenseKeyGuard();
        inquire.put("round", 240);
        JSONArray nodes = inquire.getJSONArray("nodes");
        JSONObject guard = nodes.getJSONObject(1).getJSONObject("guard");
        guard.put("active", false);
        guard.put("defense", 0);
        nodes.add(JSON.parseObject("""
                {
                  "nodeId": "S08",
                  "nodeType": "BRANCH",
                  "hasObstacle": false,
                  "resourceStock": {}
                }
                """));
        inquire.getJSONArray("edges").add(JSON.parseObject("""
                {
                  "edgeId": "E-S08-S10",
                  "fromNodeId": "S08",
                  "toNodeId": "S10",
                  "distance": 60,
                  "routeType": "BRANCH",
                  "bidirectional": true
                }
                """));
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("state", "MOVING");
        opponent.put("currentNodeId", "S08");
        opponent.put("nextNodeId", "S10");
        opponent.put("currentEdgeCost", 60);
        opponent.put("moveProgressRound", 52);
        opponent.put("taskScore", 180);
        opponent.put("waterRounds", 100);
        opponent.put("mainRoute", "WATER");
        opponent.put("routeTaskScore", "WATER:180");
        return inquire;
    }

    private static JSONObject inquireBeforeSameEdgePredictedGuardOnNextHop() {
        JSONObject inquire = inquireBeforePredictedGuardOnNextHop();
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("state", "MOVING");
        opponent.put("currentNodeId", "S09");
        opponent.put("nextNodeId", "S10");
        opponent.put("progress", 0.13D);
        opponent.put("currentEdgeCost", 55);
        opponent.put("moveProgressRound", 7);
        return inquire;
    }

    private static JSONObject inquireBeforeTaskPressureSameEdgePredictedGuard() {
        JSONObject inquire = inquireBeforeSameEdgePredictedGuardOnNextHop();
        inquire.getJSONArray("tasks").add(JSON.parseObject("""
                {
                  "taskId": "T_S10_PRESSURE",
                  "nodeId": "S10",
                  "active": true,
                  "completed": false,
                  "failed": false,
                  "processType": "PASS_NODE",
                  "processRound": 3,
                  "routeBucket": "ROAD",
                  "score": 30,
                  "expireRound": 400
                }
                """));
        return inquire;
    }

    private static JSONObject inquireBeforeHighDefenseKeyGuardWithCurrentResource() {
        JSONObject inquire = inquireBeforeHighDefenseKeyGuard();
        inquire.getJSONArray("nodes").getJSONObject(0)
                .put("resourceStock", JSON.parseObject("""
                        {
                          "OFFICIAL_PERMIT": 1
                        }
                        """));
        return inquire;
    }

    private static JSONObject inquireAtS11WithLateCurrentTaskAgainst(String opponentName) {
        return JSON.parseObject("""
                {
                  "matchId": "M-LATE-TASK-TEMPO",
                  "round": 382,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S11",
                      "nodeType": "PASS",
                      "processType": "PASS_TRANSFER",
                      "processRound": 5,
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S11-S14",
                      "fromNodeId": "S11",
                      "toNodeId": "S14",
                      "distance": 55,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "name": "all-purpose-1",
                      "state": "IDLE",
                      "currentNodeId": "S11",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 78.0,
                      "goodFruit": 94,
                      "badFruit": 1,
                      "guardActionPoint": 1,
                      "rushTacticUsedCount": 0,
                      "taskScore": 120,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "name": "%s",
                      "state": "MOVING",
                      "currentNodeId": "S10",
                      "nextNodeId": "S11",
                      "verified": false,
                      "delivered": false,
                      "freshness": 88.0,
                      "goodFruit": 92,
                      "badFruit": 1,
                      "guardActionPoint": 1,
                      "taskScore": 120,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [
                    {
                      "taskId": "T_015",
                      "nodeId": "S11",
                      "active": true,
                      "completed": false,
                      "failed": false,
                      "processType": "STATION_PROCESS",
                      "processRound": 4,
                      "score": 30,
                      "routeBucket": "MOUNTAIN",
                      "expireRound": 430
                    }
                  ],
                  "contests": []
                }
                """.formatted(opponentName));
    }

    private static JSONObject inquireAtGuardNodeWithOpponentAlreadyThere() {
        return JSON.parseObject("""
                {
                  "matchId": "M-SKIP-LATE-GUARD",
                  "round": 292,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S10",
                      "nodeType": "KEY_PASS",
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S11",
                      "nodeType": "PASS",
                      "processType": "PASS_TRANSFER",
                      "processRound": 5,
                      "hasObstacle": false,
                      "resourceStock": {}
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S10-S11",
                      "fromNodeId": "S10",
                      "toNodeId": "S11",
                      "distance": 36,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S11-S14",
                      "fromNodeId": "S11",
                      "toNodeId": "S14",
                      "distance": 55,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "BLUE",
                      "state": "IDLE",
                      "currentNodeId": "S10",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 84.0,
                      "goodFruit": 97,
                      "badFruit": 1,
                      "guardActionPoint": 4,
                      "rushTacticUsedCount": 0,
                      "taskScore": 30,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "RED",
                      "state": "IDLE",
                      "currentNodeId": "S10",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 84.0,
                      "goodFruit": 98,
                      "badFruit": 1,
                      "guardActionPoint": 4,
                      "taskScore": 45,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireMovingTowardGuardedNodeWithDetour() {
        return JSON.parseObject("""
                {
                  "matchId": "M-MOVING-GUARD-DETOUR",
                  "round": 236,
                  "weather": {
                    "active": [],
                    "forecast": []
                  },
                  "nodes": [
                    {
                      "nodeId": "S07",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S08",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S09",
                      "hasObstacle": false,
                      "guard": {
                        "active": true,
                        "ownerTeamId": "BLUE",
                        "defense": 4
                      }
                    },
                    {
                      "nodeId": "S10",
                      "hasObstacle": false
                    },
                    {
                      "nodeId": "S14",
                      "nodeType": "GATE",
                      "hasObstacle": false
                    }
                  ],
                  "edges": [
                    {
                      "edgeId": "E-S07-S09",
                      "fromNodeId": "S07",
                      "toNodeId": "S09",
                      "distance": 46,
                      "routeType": "ROAD",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S07-S08",
                      "fromNodeId": "S07",
                      "toNodeId": "S08",
                      "distance": 42,
                      "routeType": "MOUNTAIN",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S08-S10",
                      "fromNodeId": "S08",
                      "toNodeId": "S10",
                      "distance": 46,
                      "routeType": "BRANCH",
                      "bidirectional": true
                    },
                    {
                      "edgeId": "E-S10-S14",
                      "fromNodeId": "S10",
                      "toNodeId": "S14",
                      "distance": 80,
                      "routeType": "ROAD",
                      "bidirectional": true
                    }
                  ],
                  "players": [
                    {
                      "playerId": 1,
                      "teamId": "RED",
                      "name": "all-purpose-1",
                      "state": "MOVING",
                      "currentNodeId": "S07",
                      "nextNodeId": "S09",
                      "verified": false,
                      "delivered": false,
                      "freshness": 90.0,
                      "goodFruit": 96,
                      "badFruit": 1,
                      "guardActionPoint": 3,
                      "taskScore": 120,
                      "resources": {},
                      "buffs": []
                    },
                    {
                      "playerId": 2,
                      "teamId": "BLUE",
                      "name": "guard-controller-2",
                      "state": "IDLE",
                      "currentNodeId": "S09",
                      "nextNodeId": "",
                      "verified": false,
                      "delivered": false,
                      "freshness": 88.0,
                      "goodFruit": 92,
                      "badFruit": 1,
                      "guardActionPoint": 2,
                      "taskScore": 180,
                      "resources": {},
                      "buffs": []
                    }
                  ],
                  "tasks": [],
                  "contests": []
                }
                """);
    }

    private static JSONObject inquireMovingTowardGuardedNodeWithExpensiveDetour() {
        JSONObject inquire = inquireMovingTowardGuardedNodeWithDetour();
        inquire.put("matchId", "M-MOVING-GUARD-EXPENSIVE-DETOUR");
        JSONArray edges = inquire.getJSONArray("edges");
        for (int i = 0; i < edges.size(); i++) {
            JSONObject edge = edges.getJSONObject(i);
            if ("E-S07-S08".equals(edge.getString("edgeId"))
                    || "E-S08-S10".equals(edge.getString("edgeId"))) {
                edge.put("distance", 90);
            }
        }
        edges.add(JSON.parseObject("""
                {
                  "edgeId": "E-S09-S10",
                  "fromNodeId": "S09",
                  "toNodeId": "S10",
                  "distance": 40,
                  "routeType": "ROAD",
                  "bidirectional": true
                }
                """));
        return inquire;
    }

    private static JSONObject inquireMovingAfterMoveBlockedByGuardWithoutNodeGuard() {
        JSONObject inquire = inquireMovingTowardGuardedNodeWithDetour();
        inquire.put("matchId", "M-MOVING-GUARD-BLOCKED-MEMORY");
        inquire.getJSONArray("nodes").stream()
                .map(JSONObject.class::cast)
                .filter(node -> "S09".equals(node.getString("nodeId")))
                .findFirst()
                .orElseThrow()
                .remove("guard");
        inquire.put("actionResults", JSON.parseArray("""
                [
                  {
                    "playerId": 1,
                    "accepted": false,
                    "action": "MOVE",
                    "errorCode": "MOVE_BLOCKED_BY_GUARD"
                  }
                ]
                """));
        return inquire;
    }
}
