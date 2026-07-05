package com.huawei.game.client.l4.strategy;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l4.config.L4StrategyConfig;
import com.huawei.game.client.l4.model.ActionCommand;
import com.huawei.game.client.l4.model.GameSnapshot;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class L4StrategyDecisionTest {
    @Test
    void avoidsWaterTaskWhenHeavyRainForecastThreatensWaterRoute() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startWithWeatherAndRoadChoices());
        snapshot.updateInquire(inquireAtStartWithTwoTasks());

        L4StrategyConfig config = L4StrategyConfig.defaults();
        ActionCommand action = new L4Strategy(config).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S03");
    }

    @Test
    void startsRequiredDockProcessBeforeServerRejectsMovement() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateInquire(inquireAtBoardNode());

        ActionCommand action = new ProcessPlanner().plan(snapshot, snapshot.getSelf(), L4StrategyConfig.defaults());

        assertThat(action).isNotNull();
        assertThat(action.getAction()).isEqualTo("dock");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void claimsCurrentHorseBeforeLeavingForReachableHorseTask() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForHorseTaskRoute());
        snapshot.updateInquire(inquireAtHorseResourceBeforeHorseTask());

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
        assertThat(action.getResourceType()).isEqualTo("SHORT_HORSE");
    }

    @Test
    void claimsLocalHorseBeforeLeavingDockEvenWhenHorseTaskHasNotRefreshed() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForDockHorseRoute());
        snapshot.updateInquire(inquireAtDockHorseBeforeHorseTaskRefresh());

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
        assertThat(action.getResourceType()).isEqualTo("SHORT_HORSE");
    }

    @Test
    void claimsCurrentResourceBeforeOpponentArrivesInsteadOfWaitingForContest() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S07", "S09", "ROAD", 40),
                edge("S09", "S14", "ROAD", 40),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 188);
        inquire.put("phase", "NORMAL");
        JSONObject self = player(1002, "green", "IDLE", "S07", 90);
        self.put("freshness", 89.0D);
        inquire.put("players", array(
                self,
                movingPlayer(2002, "blue", "S05", "S07", 60)));
        JSONObject s07 = node("S07", "STATION", null);
        JSONObject stock = new JSONObject(true);
        stock.put("ICE_BOX", 1);
        s07.put("resourceStock", stock);
        inquire.put("nodes", array(
                s07,
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array());
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
        assertThat(action.getResourceType()).isEqualTo("ICE_BOX");
    }

    @Test
    void takesSpeedResourceFirstWhenOpponentIsStillMovingTowardCurrentNode() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S07", "S09", "ROAD", 40),
                edge("S09", "S14", "ROAD", 40),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 188);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S07", 30),
                movingPlayer(2002, "blue", "S05", "S07", 60)));
        JSONObject s07 = node("S07", "STATION", null);
        JSONObject stock = new JSONObject(true);
        stock.put("FAST_HORSE", 1);
        s07.put("resourceStock", stock);
        inquire.put("nodes", array(
                s07,
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array());
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
        assertThat(action.getResourceType()).isEqualTo("FAST_HORSE");
    }

    @Test
    void waitsWhenOpponentIsProcessingRequiredOpeningTransfer() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = startForOpeningRoadAndWaterChoice();
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 43);
        inquire.put("phase", "NORMAL");
        JSONObject opponent = player(2002, "blue", "PROCESSING", "S02", 0);
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S02", 0),
                opponent));
        inquire.put("nodes", array(
                node("S02", "CHECKPOINT", "TRANSFER"),
                node("S03", "PASS", null),
                node("S04", "DOCK", "BOARD"),
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(
                task("T_ROAD", "S03", "ROAD"),
                task("T_WATER", "S04", "WATER")));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("WAIT");
    }

    @Test
    void leavesContestedIceBoxWhenEarlyRoadTaskIsStillReachable() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S03", "PASS", null),
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S03", "S07", "ROAD", 40),
                edge("S07", "S14", "ROAD", 40),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 86);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S03", 0),
                player(2002, "blue", "IDLE", "S03", 30)));
        JSONObject s03 = node("S03", "PASS", null);
        JSONObject stock = new JSONObject(true);
        stock.put("ICE_BOX", 1);
        s03.put("resourceStock", stock);
        inquire.put("nodes", array(
                s03,
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(task("T_ROAD_AHEAD", "S07", "ROAD")));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
    }

    @Test
    void usesHorseWhenHorseTaskIsTooFarForItsExpiryBudget() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S04", "DOCK", null),
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S04", "S07", "ROAD", 80),
                edge("S07", "S09", "ROAD", 80),
                edge("S09", "S14", "ROAD", 40),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 100);
        inquire.put("phase", "NORMAL");
        JSONObject self = player(1002, "green", "IDLE", "S04", 30);
        JSONObject resources = new JSONObject(true);
        resources.put("SHORT_HORSE", 1);
        self.put("resources", resources);
        inquire.put("players", array(
                self,
                player(2002, "blue", "IDLE", "S03", 30)));
        inquire.put("nodes", array(
                node("S04", "DOCK", null),
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        JSONObject horseTask = task("T_HORSE_FAR", "S09", "WATER");
        horseTask.put("taskTemplateId", "T06");
        horseTask.put("processType", "CLAIM_TASK");
        horseTask.put("expireRound", 220);
        inquire.put("tasks", array(horseTask));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("USE_RESOURCE");
        assertThat(action.getResourceType()).isEqualTo("SHORT_HORSE");
    }

    @Test
    void forcePassesGuardWhenUrgentTaskBehindGuardWouldExpireDuringBreaks() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S09", "STATION", null),
                node("S10", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S09", "S10", "ROAD", 40),
                edge("S10", "S14", "ROAD", 40),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 275);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S09", 30),
                player(2002, "blue", "IDLE", "S10", 60)));
        JSONObject guarded = node("S10", "STATION", null);
        JSONObject guard = new JSONObject(true);
        guard.put("ownerTeamId", "blue");
        guard.put("defense", 6);
        guarded.put("guard", guard);
        inquire.put("nodes", array(
                node("S09", "STATION", null),
                guarded,
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        JSONObject task = task("T_URGENT", "S10", "ROAD");
        task.put("expireRound", 320);
        task.put("processRound", 4);
        inquire.put("tasks", array(task));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("FORCED_PASS");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void reroutesMovingConvoyWhenNextNodeBecomesGuardedAndBranchCanReachGate() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S09", "STATION", null),
                node("S10", "KEY_PASS", null),
                node("S11", "BRANCH", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S09", "S10", "ROAD", 35),
                edge("S10", "S14", "ROAD", 45),
                edge("S09", "S11", "BRANCH", 45),
                edge("S11", "S14", "BRANCH", 45),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 210);
        inquire.put("phase", "NORMAL");
        JSONObject self = player(1002, "red", "MOVING", "S09", 90);
        self.put("nextNodeId", "S10");
        inquire.put("players", array(
                self,
                player(2002, "blue", "IDLE", "S10", 60)));
        JSONObject guarded = node("S10", "KEY_PASS", null);
        JSONObject guard = new JSONObject(true);
        guard.put("ownerTeamId", "blue");
        guard.put("defense", 6);
        guarded.put("guard", guard);
        inquire.put("nodes", array(
                node("S09", "STATION", null),
                guarded,
                node("S11", "BRANCH", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", new JSONArray());
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S11");
    }

    @Test
    void processesDockBeforeUsingHorseEvenWhenFutureHorseTaskTemplateIsUnrefreshed() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = startForDockHorseRoute();
        JSONObject horseTemplate = new JSONObject(true);
        horseTemplate.put("taskTemplateId", "T06");
        horseTemplate.put("processType", "CLAIM_TASK");
        horseTemplate.put("requiredResourceTypes", array("FAST_HORSE", "SHORT_HORSE"));
        horseTemplate.put("candidateNodeIds", array("S09"));
        start.put("taskTemplates", array(horseTemplate));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 83);
        inquire.put("phase", "NORMAL");
        JSONObject self = player(1002, "green", "IDLE", "S04", 30);
        JSONObject resources = new JSONObject(true);
        resources.put("SHORT_HORSE", 1);
        self.put("resources", resources);
        inquire.put("players", array(
                self,
                player(2002, "blue", "MOVING", "S03", 30)));
        inquire.put("nodes", array(
                node("S04", "DOCK", "BOARD"),
                node("S05", "WATER_STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(task("T_AHEAD", "S07", "ROAD")));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("dock");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void processesTransferNodeBeforeLeavingForNextTaskResourceNode() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S02", "CHECKPOINT", "TRANSFER"),
                node("S03", "PASS", null),
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S02", "S03", "ROAD", 25),
                edge("S03", "S07", "ROAD", 54),
                edge("S07", "S14", "ROAD", 46),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 43);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "red", "IDLE", "S02", 0),
                player(2002, "blue", "IDLE", "S01", 0)));
        JSONObject s03 = node("S03", "PASS", null);
        JSONObject stock = new JSONObject(true);
        stock.put("ICE_BOX", 1);
        s03.put("resourceStock", stock);
        inquire.put("nodes", array(
                node("S02", "CHECKPOINT", "TRANSFER"),
                s03,
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(task("T_ROAD", "S03", "ROAD")));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("PROCESS");
        assertThat(action.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void processesTransferNodeBeforeLeavingForDockRoute() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S02", "CHECKPOINT", "TRANSFER"),
                node("S04", "DOCK", "BOARD"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S02", "S04", "WATER", 25),
                edge("S04", "S14", "WATER", 120),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 50);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "red", "IDLE", "S02", 0),
                player(2002, "blue", "MOVING", "S04", 0)));
        inquire.put("nodes", array(
                node("S02", "CHECKPOINT", "TRANSFER"),
                node("S04", "DOCK", "BOARD"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(task("T_WATER_OPENING", "S04", "WATER")));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("PROCESS");
        assertThat(action.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void contestsEfficientWaterOpeningWhenOpponentCommittedThere() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S02", "CHECKPOINT", null),
                node("S03", "PASS", null),
                node("S04", "DOCK", "BOARD"),
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S02", "S03", "ROAD", 25),
                edge("S02", "S04", "WATER", 25),
                edge("S03", "S07", "ROAD", 54),
                edge("S04", "S07", "WATER", 64),
                edge("S07", "S14", "ROAD", 90),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 50);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "red", "IDLE", "S02", 0),
                movingPlayer(2002, "blue", "S02", "S04", 0)));
        JSONObject s04 = node("S04", "DOCK", "BOARD");
        JSONObject stock = new JSONObject(true);
        stock.put("SHORT_HORSE", 1);
        s04.put("resourceStock", stock);
        inquire.put("nodes", array(
                node("S02", "CHECKPOINT", null),
                node("S03", "PASS", null),
                s04,
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(
                task("T_ROAD_OPENING", "S03", "ROAD"),
                task("T_WATER_OPENING", "S04", "WATER")));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void ignoresStaleNextNodeWhenIdleAfterArrivingAtRouteNode() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S10", "STATION", null),
                node("S11", "CHECKPOINT", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S07", "S09", "ROAD", 35),
                edge("S09", "S10", "ROAD", 35),
                edge("S10", "S11", "ROAD", 35),
                edge("S11", "S14", "ROAD", 35),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 330);
        inquire.put("phase", "NORMAL");
        JSONObject self = player(1002, "red", "IDLE", "S10", 90);
        self.put("nextNodeId", "S07");
        inquire.put("players", array(
                self,
                player(2002, "blue", "IDLE", "S09", 60)));
        inquire.put("nodes", array(
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S10", "STATION", null),
                node("S11", "CHECKPOINT", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", new JSONArray());
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getTargetNodeId()).isNotEqualTo("S07");
    }

    @Test
    void closesDeliveryLoopAtSixtyTaskScoreInsteadOfBacktrackingForRemoteTask() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S04", "DOCK", "BOARD"),
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S10", "KEY_PASS", null),
                node("S11", "PASS", "PASS_TRANSFER"),
                node("S12", "JUNCTION", null),
                node("S13", "PALACE_STATION", "PALACE_TRANSFER"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S04", "S07", "WATER", 70),
                edge("S07", "S09", "ROAD", 45),
                edge("S09", "S10", "ROAD", 40),
                edge("S10", "S11", "ROAD", 35),
                edge("S11", "S12", "ROAD", 20),
                edge("S12", "S13", "ROAD", 20),
                edge("S13", "S14", "ROAD", 12),
                edge("S14", "S15", "ROAD", 5)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 180);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "red", "IDLE", "S07", 60),
                player(2002, "blue", "IDLE", "S09", 60)));
        inquire.put("nodes", array(
                node("S04", "DOCK", "BOARD"),
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S10", "KEY_PASS", null),
                node("S11", "PASS", "PASS_TRANSFER"),
                node("S12", "JUNCTION", null),
                node("S13", "PALACE_STATION", "PALACE_TRANSFER"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(task("T_REMOTE_WATER", "S04", "WATER")));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
    }

    @Test
    void stillClaimsCurrentDeliveryPathTaskAfterSixtyTaskScore() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S10", "KEY_PASS", null),
                node("S11", "PASS", "PASS_TRANSFER"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S10", "S11", "ROAD", 35),
                edge("S11", "S14", "ROAD", 35),
                edge("S14", "S15", "ROAD", 5)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 260);
        inquire.put("phase", "NORMAL");
        JSONObject self = player(1002, "red", "IDLE", "S10", 60);
        self.put("goodFruit", 1);
        inquire.put("players", array(
                self,
                player(2002, "blue", "IDLE", "S09", 90)));
        inquire.put("nodes", array(
                node("S10", "KEY_PASS", null),
                node("S11", "PASS", "PASS_TRANSFER"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        JSONObject onPathTask = task("T_ON_PATH", "S10", "ROAD");
        onPathTask.put("expireRound", 400);
        inquire.put("tasks", array(onPathTask));
        snapshot.updateInquire(inquire);

        L4StrategyConfig config = L4StrategyConfig.defaults();
        config.minTaskScoreBeforeDeliveryClosure = 60;
        ActionCommand action = new L4Strategy(config).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("T_ON_PATH");
    }

    @Test
    void keepsClaimingSafeCurrentPathTasksAfterNinetyTaskScore() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S11", "PASS", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S11", "S14", "ROAD", 35),
                edge("S14", "S15", "ROAD", 5)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 360);
        inquire.put("phase", "NORMAL");
        JSONObject self = player(1002, "red", "IDLE", "S11", 90);
        self.put("goodFruit", 5);
        self.put("freshness", 78.0);
        inquire.put("players", array(
                self,
                player(2002, "blue", "IDLE", "S10", 90)));
        inquire.put("nodes", array(
                node("S11", "PASS", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        JSONObject onPathTask = task("T_SAFE_PASS", "S11", "ROAD");
        onPathTask.put("expireRound", 520);
        inquire.put("tasks", array(onPathTask));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("T_SAFE_PASS");
    }

    @Test
    void claimsCurrentPathTaskDuringMidgameDeliveryGuardWhenItStillLeavesDeliveryTime() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S05", "WATER_STATION", "WATER_TRANSFER"),
                node("S09", "STATION", null),
                node("S10", "KEY_PASS", null),
                node("S11", "PASS", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S05", "S09", "WATER", 48),
                edge("S09", "S10", "ROAD", 40),
                edge("S10", "S11", "ROAD", 36),
                edge("S11", "S14", "ROAD", 96),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 259);
        inquire.put("phase", "NORMAL");
        JSONObject self = player(1002, "red", "IDLE", "S05", 30);
        self.put("freshness", 82.0D);
        self.put("goodFruit", 96);
        inquire.put("players", array(
                self,
                player(2002, "blue", "IDLE", "S09", 90)));
        inquire.put("nodes", array(
                node("S05", "WATER_STATION", "WATER_TRANSFER"),
                node("S09", "STATION", null),
                node("S10", "KEY_PASS", null),
                node("S11", "PASS", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        JSONObject currentTask = task("T_CURRENT_PATH", "S05", "WATER");
        currentTask.put("expireRound", 320);
        currentTask.put("processRound", 4);
        inquire.put("tasks", array(currentTask));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("T_CURRENT_PATH");
    }

    @Test
    void claimsLateCurrentPathTaskWhenStillSafeBeforeDelivery() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S11", "PASS", "PASS_TRANSFER"),
                node("S12", "JUNCTION", null),
                node("S13", "PALACE_STATION", "PALACE_TRANSFER"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S11", "S12", "ROAD", 20),
                edge("S12", "S13", "ROAD", 25),
                edge("S13", "S14", "ROAD", 18),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 444);
        inquire.put("phase", "RUSH");
        JSONObject self = player(1002, "red", "IDLE", "S11", 60);
        self.put("freshness", 70.9D);
        self.put("goodFruit", 94);
        inquire.put("players", array(
                self,
                player(2002, "blue", "IDLE", "S14", 90)));
        inquire.put("nodes", array(
                node("S11", "PASS", "PASS_TRANSFER"),
                node("S12", "JUNCTION", null),
                node("S13", "PALACE_STATION", "PALACE_TRANSFER"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        JSONObject lateTask = task("T_LATE_PATH", "S11", "ROAD");
        lateTask.put("expireRound", 600);
        lateTask.put("processRound", 4);
        inquire.put("tasks", array(lateTask));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("T_LATE_PATH");
    }

    @Test
    void skipsContestedSpeedResourceAfterDeliveryClosureScore() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S09", "STATION", null),
                node("S10", "KEY_PASS", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S09", "S10", "ROAD", 35),
                edge("S10", "S14", "ROAD", 50),
                edge("S14", "S15", "ROAD", 5)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 250);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "red", "IDLE", "S09", 90),
                player(2002, "blue", "IDLE", "S09", 90)));
        JSONObject s09 = node("S09", "STATION", null);
        JSONObject stock = new JSONObject(true);
        stock.put("FAST_HORSE", 1);
        stock.put("OFFICIAL_PERMIT", 1);
        s09.put("resourceStock", stock);
        inquire.put("nodes", array(
                s09,
                node("S10", "KEY_PASS", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", new JSONArray());
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void leavesMandatoryChokepointInsteadOfCampingWithGuard() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S09", "STATION", null),
                node("S10", "KEY_PASS", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S09", "S10", "ROAD", 40),
                edge("S10", "S14", "ROAD", 45),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 180);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "red", "IDLE", "S10", 90),
                player(2002, "blue", "IDLE", "S09", 90)));
        inquire.put("nodes", array(
                node("S09", "STATION", null),
                node("S10", "KEY_PASS", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", new JSONArray());
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S14");
    }

    @Test
    void forcePassesMandatoryChokepointGuardInsteadOfPartialBreakingForever() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S09", "STATION", null),
                node("S10", "KEY_PASS", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S09", "S10", "ROAD", 40),
                edge("S10", "S14", "ROAD", 45),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 280);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "red", "IDLE", "S09", 90),
                player(2002, "blue", "IDLE", "S10", 90)));
        JSONObject guarded = node("S10", "KEY_PASS", null);
        JSONObject guard = new JSONObject(true);
        guard.put("ownerTeamId", "blue");
        guard.put("defense", 7);
        guarded.put("guard", guard);
        inquire.put("nodes", array(
                node("S09", "STATION", null),
                guarded,
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", new JSONArray());
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("FORCED_PASS");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void avoidsMidgameBacktrackingForBehindResourceAfterScoring() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S03", "PASS", null),
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S03", "S07", "ROAD", 54),
                edge("S07", "S09", "ROAD", 46),
                edge("S09", "S14", "ROAD", 80),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 182);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "red", "IDLE", "S07", 30),
                player(2002, "blue", "MOVING", "S07", 30)));
        JSONObject s03 = node("S03", "PASS", null);
        JSONObject stock = new JSONObject(true);
        stock.put("ICE_BOX", 1);
        stock.put("PASS_TOKEN", 1);
        s03.put("resourceStock", stock);
        inquire.put("nodes", array(
                s03,
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        JSONObject behindTask = task("T_BEHIND", "S03", "ROAD");
        behindTask.put("expireRound", 320);
        inquire.put("tasks", array(behindTask));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
    }

    @Test
    void boardsDockBeforeLeavingThroughBranchRoute() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S04", "DOCK", "BOARD"),
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S04", "S07", "BRANCH", 54),
                edge("S07", "S14", "ROAD", 80),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 90);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "red", "IDLE", "S04", 30),
                player(2002, "blue", "MOVING", "S04", 0)));
        inquire.put("nodes", array(
                node("S04", "DOCK", "BOARD"),
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", new JSONArray());
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("dock");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void processesCurrentNodeBeforeUsingHeldHorse() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S04", "DOCK", "BOARD"),
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S04", "S07", "BRANCH", 54),
                edge("S07", "S14", "ROAD", 80),
                edge("S14", "S15", "ROAD", 10)));
        snapshot.updateStart(start);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 89);
        inquire.put("phase", "NORMAL");
        JSONObject self = player(1002, "red", "IDLE", "S04", 30);
        JSONObject resources = new JSONObject(true);
        resources.put("SHORT_HORSE", 1);
        self.put("resources", resources);
        inquire.put("players", array(
                self,
                player(2002, "blue", "MOVING", "S04", 0)));
        inquire.put("nodes", array(
                node("S04", "DOCK", "BOARD"),
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(task("T_AHEAD", "S07", "ROAD")));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy(L4StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("dock");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    private JSONObject startWithWeatherAndRoadChoices() {
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S01", null, null),
                node("S02", null, null),
                node("S03", null, null),
                node("S15", "GATE", "VERIFY")));
        start.put("edges", array(
                edge("S01", "S02", "WATER", 1),
                edge("S02", "S15", "WATER", 1),
                edge("S01", "S03", "ROAD", 1),
                edge("S03", "S15", "ROAD", 2)));
        return start;
    }

    private JSONObject inquireAtStartWithTwoTasks() {
        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 10);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S01", 30),
                player(2002, "blue", "IDLE", "S01", 30)));
        inquire.put("nodes", array(
                node("S01", null, null),
                node("S02", null, null),
                node("S03", null, null),
                node("S15", "GATE", "VERIFY")));
        inquire.put("tasks", array(
                task("T_WATER", "S02", "WATER"),
                task("T_ROAD", "S03", "ROAD")));
        JSONObject weather = new JSONObject(true);
        weather.put("active", new JSONArray());
        weather.put("forecast", array(weather("W1", "HEAVY_RAIN", "WATER", 20, 80)));
        inquire.put("weather", weather);
        return inquire;
    }

    private JSONObject inquireAtBoardNode() {
        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 43);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S04", 30),
                player(2002, "blue", "IDLE", "S03", 30)));
        inquire.put("nodes", array(node("S04", "DOCK", "BOARD")));
        return inquire;
    }

    private JSONObject startForHorseTaskRoute() {
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S04", "DOCK", "BOARD"),
                node("S05", "WATER_STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S04", "S05", "WATER", 1),
                edge("S05", "S09", "WATER", 1),
                edge("S09", "S14", "ROAD", 2),
                edge("S14", "S15", "ROAD", 1)));
        return start;
    }

    private JSONObject startForDockHorseRoute() {
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S02", "CHECKPOINT", "TRANSFER"),
                node("S03", "PASS", null),
                node("S04", "DOCK", "BOARD"),
                node("S05", "WATER_STATION", null),
                node("S08", "MOUNTAIN_PASS", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S04", "S02", "ROAD", 1),
                edge("S02", "S03", "ROAD", 1),
                edge("S04", "S05", "WATER", 1),
                edge("S05", "S09", "WATER", 1),
                edge("S04", "S08", "MOUNTAIN", 2),
                edge("S09", "S14", "ROAD", 2),
                edge("S14", "S15", "ROAD", 1)));
        return start;
    }

    private JSONObject startForOpeningRoadAndWaterChoice() {
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S02", "CHECKPOINT", null),
                node("S03", "PASS", null),
                node("S04", "DOCK", "BOARD"),
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S02", "S03", "ROAD", 40),
                edge("S02", "S04", "WATER", 35),
                edge("S03", "S07", "ROAD", 40),
                edge("S04", "S14", "WATER", 120),
                edge("S07", "S14", "ROAD", 60),
                edge("S14", "S15", "ROAD", 10)));
        return start;
    }

    private JSONObject inquireAtHorseResourceBeforeHorseTask() {
        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 100);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S04", 30),
                player(2002, "blue", "IDLE", "S07", 30)));
        JSONObject current = node("S04", "DOCK", "BOARD");
        JSONObject stock = new JSONObject(true);
        stock.put("SHORT_HORSE", 1);
        current.put("resourceStock", stock);
        inquire.put("nodes", array(
                current,
                node("S05", "WATER_STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        JSONObject task = task("T_HORSE", "S09", "WATER");
        task.put("taskTemplateId", "T06");
        task.put("processType", "WIN_HORSE_WINDOW");
        task.put("expireRound", 320);
        inquire.put("tasks", array(task));
        return inquire;
    }

    private JSONObject inquireAtDockHorseBeforeHorseTaskRefresh() {
        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 78);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S04", 30),
                player(2002, "blue", "IDLE", "S03", 30)));
        JSONObject current = node("S04", "DOCK", "BOARD");
        JSONObject stock = new JSONObject(true);
        stock.put("SHORT_HORSE", 1);
        current.put("resourceStock", stock);
        inquire.put("nodes", array(
                node("S02", "CHECKPOINT", null),
                node("S03", "PASS", null),
                current,
                node("S05", "WATER_STATION", null),
                node("S08", "MOUNTAIN_PASS", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(
                task("T_ROAD", "S03", "ROAD"),
                task("T_MOUNTAIN", "S08", "MOUNTAIN")));
        return inquire;
    }

    private JSONObject node(String nodeId, String nodeType, String processType) {
        JSONObject node = new JSONObject(true);
        node.put("nodeId", nodeId);
        if (nodeType != null) {
            node.put("nodeType", nodeType);
        }
        if (processType != null) {
            node.put("processType", processType);
        }
        return node;
    }

    private JSONObject edge(String from, String to, String routeType, int distance) {
        JSONObject edge = new JSONObject(true);
        edge.put("fromNode", from);
        edge.put("toNode", to);
        edge.put("routeType", routeType);
        edge.put("distance", distance);
        edge.put("bidirectional", true);
        return edge;
    }

    private JSONObject player(int playerId, String teamId, String state, String currentNodeId, int taskScore) {
        JSONObject player = new JSONObject(true);
        player.put("playerId", playerId);
        player.put("teamId", teamId);
        player.put("state", state);
        player.put("currentNodeId", currentNodeId);
        player.put("freshness", 100.0D);
        player.put("goodFruit", 100);
        player.put("taskScore", taskScore);
        return player;
    }

    private JSONObject movingPlayer(int playerId, String teamId, String currentNodeId, String nextNodeId, int taskScore) {
        JSONObject player = player(playerId, teamId, "MOVING", currentNodeId, taskScore);
        player.put("nextNodeId", nextNodeId);
        return player;
    }

    private JSONObject task(String taskId, String nodeId, String routeBucket) {
        JSONObject task = new JSONObject(true);
        task.put("taskId", taskId);
        task.put("nodeId", nodeId);
        task.put("score", 30);
        task.put("routeBucket", routeBucket);
        task.put("active", true);
        task.put("ownerPlayerId", 0);
        task.put("expireRound", 200);
        return task;
    }

    private JSONObject weather(String weatherId, String type, String region, int startRound, int durationRound) {
        JSONObject weather = new JSONObject(true);
        weather.put("weatherId", weatherId);
        weather.put("type", type);
        weather.put("region", region);
        weather.put("startRound", startRound);
        weather.put("durationRound", durationRound);
        return weather;
    }

    private JSONArray array(Object... values) {
        JSONArray array = new JSONArray();
        for (Object value : values) {
            array.add(value);
        }
        return array;
    }
}
