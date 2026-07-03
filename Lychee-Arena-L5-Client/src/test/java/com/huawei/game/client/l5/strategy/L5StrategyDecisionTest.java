package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class L5StrategyDecisionTest {
    @Test
    void avoidsWaterTaskWhenHeavyRainForecastThreatensWaterRoute() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startWithWeatherAndRoadChoices());
        snapshot.updateInquire(inquireAtStartWithTwoTasks());

        L5StrategyConfig config = L5StrategyConfig.defaults();
        ActionCommand action = new L5Strategy(config).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S03");
    }

    @Test
    void startsRequiredDockProcessBeforeServerRejectsMovement() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateInquire(inquireAtBoardNode());

        ActionCommand action = new ProcessPlanner().plan(snapshot, snapshot.getSelf(), L5StrategyConfig.defaults());

        assertThat(action).isNotNull();
        assertThat(action.getAction()).isEqualTo("dock");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void claimsCurrentHorseBeforeLeavingForReachableHorseTask() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForHorseTaskRoute());
        snapshot.updateInquire(inquireAtHorseResourceBeforeHorseTask());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
        assertThat(action.getResourceType()).isEqualTo("SHORT_HORSE");
    }

    @Test
    void claimsLocalHorseBeforeLeavingDockEvenWhenHorseTaskHasNotRefreshed() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForDockHorseRoute());
        snapshot.updateInquire(inquireAtDockHorseBeforeHorseTaskRefresh());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
        assertThat(action.getResourceType()).isEqualTo("SHORT_HORSE");
    }

    @Test
    void ignoresSuppressedWindowContestAfterRepeatedDraw() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForSuppressedTaskRoute());
        snapshot.updateInquire(inquireAtSuppressedTaskWindow());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("WAIT");
        assertThat(action.getSupplementalActions())
                .noneMatch(item -> "WINDOW_CARD".equals(item.getAction()));
    }

    @Test
    void holdsIceBoxWhenFreshnessIsStillPlayableAndTempoMatters() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForSuppressedTaskRoute());
        snapshot.updateInquire(inquireWithHeldIceBoxOnDeliveryRoute());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getResourceType()).isNull();
    }

    @Test
    void skipsCurrentTaskWhenOpponentAlreadyOwnsTheObjectLock() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForBusyTaskRace());
        snapshot.updateInquire(inquireAtBusyTaskWithAlternativeAhead());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
    }

    @Test
    void avoidsClearingObstacleForTaskThatWillExpireAfterClear() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startWithExpiringObstacleTask());
        snapshot.updateInquire(inquireBeforeExpiringObstacleTask());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S05");
    }

    @Test
    void avoidsBranchDetourWhenHotWeatherWillBurnFreshness() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startWithHotBranchAndRoadChoices());
        snapshot.updateInquire(inquireDuringHotWeatherWithBranchAndRoadTasks());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S03");
    }

    @Test
    void claimsSafeCurrentTaskBeforeLeavingDuringDeliveryClosure() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForLateSafeTaskClosure());
        snapshot.updateInquire(inquireAtSafeCurrentTaskDuringClosure());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("T_SAFE_CURRENT");
    }

    @Test
    void waitsAtGateWhenOpponentAlreadyOwnsVerifyProcess() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForLateSafeTaskClosure());
        snapshot.updateInquire(inquireAtGateWhileOpponentIsVerifying());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("WAIT");
    }

    @Test
    void doesNotDispatchSquadClearWhenOnlyOneSquadMemberIsAvailable() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForLateSafeTaskClosure());
        snapshot.updateInquire(inquireWithOneSquadMemberAndRemoteObstacle());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getSupplementalActions())
                .noneMatch(item -> "SQUAD_CLEAR".equals(item.getAction()));
    }

    @Test
    void skipsLowOddsCurrentTaskRaceWhenFreshnessCannotPayTributeCard() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForLowOddsTaskRace());
        snapshot.updateInquire(inquireAtLowOddsTaskRace());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_TASK");
    }

    @Test
    void usesHeldHorseAfterTaskDiscountMilestoneInsteadOfSavingItForDistantHorseTask() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForDockHorseRoute());
        snapshot.updateInquire(inquireWithHeldHorseAfterTaskMilestone());

        ActionCommand action = new ResourcePlanner().planHeldResource(
                snapshot, snapshot.getSelf(), L5StrategyConfig.defaults());

        assertThat(action).isNotNull();
        assertThat(action.getAction()).isEqualTo("USE_RESOURCE");
        assertThat(action.getResourceType()).isEqualTo("FAST_HORSE");
    }

    @Test
    void startsDeliveryAfterRawTaskScoreReachesFullTaskScoreCap() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForLateSafeTaskClosure());
        snapshot.updateInquire(inquireAtCurrentTaskAtFullScoreCap());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S14");
    }

    @Test
    void keepsForwardTempoAfterWaterOpeningInsteadOfBacktrackingForEarlyTask() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForWaterOpeningTempo());
        snapshot.updateInquire(inquireAtWaterOpeningWithBacktrackAndForwardTasks());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S05");
    }

    @Test
    void racesPreferredWaterTaskBeforeOptionalTransferProcess() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForOpeningTransferRace());
        snapshot.updateInquire(inquireAtContestedTransferBeforeWaterTask(false));

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void processesTransferAfterServerRequiresItBeforeWaterTask() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForOpeningTransferRace());
        snapshot.updateInquire(inquireAtContestedTransferBeforeWaterTask(true));

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("PROCESS");
        assertThat(action.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void continuesMovingInsteadOfClaimingResourceAtCurrentNode() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForMovingResourceGuard());
        snapshot.updateInquire(inquireWhileMovingAcrossResourceNode(true));

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void continuesMoveWhenAlreadyCommittedToGuardedNextNode() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForMovingResourceGuard());
        snapshot.updateInquire(inquireWhileCommittedToGuardedNextNode());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void handlesEnemyGuardOnPlannedNextHopBeforeMoving() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForMovingResourceGuard());
        snapshot.updateInquire(inquireIdleBeforeGuardedNextHop());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isIn("FORCED_PASS", "BREAK_GUARD");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void handlesEnemyGuardDuringUrgentDeliveryClosure() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForMovingResourceGuard());
        snapshot.updateInquire(inquireLateIdleBeforeGuardedNextHop());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isIn("FORCED_PASS", "BREAK_GUARD");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void continuesReachableTaskChainBeforeLateDeliveryWhenScoreIsStillLow() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForLateTaskChainChoice());
        snapshot.updateInquire(inquireLateBeforeReachableTaskWithLowScore());

        L5StrategyConfig config = L5StrategyConfig.defaults();
        DynamicMapAdapter.apply(snapshot, config);
        RouteEvaluator evaluator = new RouteEvaluator();
        String scoreTarget = new RoutePlanner(new TaskPlanner()).chooseScoreTaskTarget(
                snapshot, snapshot.getSelf(), config, new WindowObjectiveMemory());
        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(config.gateNodeId).isEqualTo("S14");
        assertThat(config.terminalNodeId).isEqualTo("S15");
        assertThat(evaluator.weightedCost(snapshot, "S05", "S09", true, true, config)).isLessThan(100);
        assertThat(evaluator.weightedCost(snapshot, "S09", "S14", true, true, config)).isLessThan(100);
        assertThat(scoreTarget).isEqualTo("S09");
        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
    }

    @Test
    void waitsWhenMovingStateHasNoNextNodeInsteadOfClaimingResource() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForMovingResourceGuard());
        snapshot.updateInquire(inquireWhileMovingAcrossResourceNode(false));

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("WAIT");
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
                node("S02", "CHECKPOINT", null),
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

    private JSONObject startForSuppressedTaskRoute() {
        JSONObject start = new JSONObject(true);
        start.put("durationRound", 600);
        start.put("nodes", array(
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S10", "STATION", null),
                node("S11", "PASS", "PASS_TRANSFER"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S07", "S09", "ROAD", 46),
                edge("S09", "S10", "ROAD", 40),
                edge("S10", "S11", "ROAD", 36),
                edge("S11", "S14", "ROAD", 30),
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

    private JSONObject inquireAtSuppressedTaskWindow() {
        JSONObject suppressed = new JSONObject(true);
        suppressed.put("contestId", "SUPPRESSED:TASK:T_010");
        suppressed.put("contestType", "TASK");
        suppressed.put("status", "SUPPRESSED");
        suppressed.put("targetNodeId", "S07");
        suppressed.put("taskId", "T_010");
        suppressed.put("objectKey", "TASK:T_010");
        suppressed.put("remainRound", 14);
        suppressed.put("redPlayerId", 2002);
        suppressed.put("bluePlayerId", 1002);

        JSONObject task = task("T_010", "S07", "ROAD");
        task.put("expireRound", 321);
        task.put("processType", "STATION_PROCESS");
        task.put("processRound", 4);

        JSONObject self = player(1002, "green", "IDLE", "S07", 150);
        JSONObject resources = new JSONObject(true);
        resources.put("ICE_BOX", 1);
        self.put("resources", resources);
        self.put("freshness", 89.0D);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 188);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                self,
                player(2002, "blue", "IDLE", "S07", 90)));
        JSONObject current = node("S07", "STATION", null);
        JSONObject stock = new JSONObject(true);
        stock.put("ICE_BOX", 1);
        current.put("resourceStock", stock);
        inquire.put("nodes", array(
                current,
                node("S09", "STATION", null),
                node("S10", "STATION", null),
                node("S11", "PASS", "PASS_TRANSFER"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(task));
        inquire.put("contests", array(suppressed));
        return inquire;
    }

    private JSONObject inquireWithHeldIceBoxOnDeliveryRoute() {
        JSONObject self = player(1002, "green", "IDLE", "S07", 150);
        JSONObject resources = new JSONObject(true);
        resources.put("ICE_BOX", 1);
        self.put("resources", resources);
        self.put("freshness", 89.0D);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 188);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                self,
                player(2002, "blue", "IDLE", "S03", 150)));
        inquire.put("nodes", array(
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S10", "STATION", null),
                node("S11", "PASS", "PASS_TRANSFER"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array());
        return inquire;
    }

    private JSONObject startForBusyTaskRace() {
        JSONObject start = new JSONObject(true);
        start.put("durationRound", 600);
        start.put("nodes", array(
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S07", "S09", "ROAD", 12),
                edge("S09", "S14", "ROAD", 18),
                edge("S14", "S15", "ROAD", 8)));
        return start;
    }

    private JSONObject inquireAtBusyTaskWithAlternativeAhead() {
        JSONObject opponent = player(2002, "blue", "PROCESSING", "S07", 60);
        JSONObject currentProcess = new JSONObject(true);
        currentProcess.put("processType", "CLAIM_TASK");
        currentProcess.put("taskId", "T_BUSY");
        currentProcess.put("targetTaskId", "T_BUSY");
        currentProcess.put("targetNodeId", "S07");
        opponent.put("currentProcess", currentProcess);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 172);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S07", 60),
                opponent));
        inquire.put("nodes", array(
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        JSONObject busy = task("T_BUSY", "S07", "ROAD");
        busy.put("processType", "STATION_PROCESS");
        busy.put("processRound", 4);
        busy.put("expireRound", 260);
        JSONObject ahead = task("T_AHEAD", "S09", "ROAD");
        ahead.put("processType", "STATION_PROCESS");
        ahead.put("processRound", 4);
        ahead.put("expireRound", 320);
        inquire.put("tasks", array(busy, ahead));
        return inquire;
    }

    private JSONObject startWithExpiringObstacleTask() {
        JSONObject start = new JSONObject(true);
        start.put("durationRound", 600);
        start.put("nodes", array(
                node("S07", "STATION", null),
                node("S08", "MOUNTAIN_PASS", null),
                node("S05", "WATER_STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S07", "S08", "MOUNTAIN", 1),
                edge("S08", "S14", "MOUNTAIN", 12),
                edge("S07", "S05", "WATER", 1),
                edge("S05", "S09", "WATER", 8),
                edge("S09", "S14", "ROAD", 12),
                edge("S14", "S15", "ROAD", 8)));
        return start;
    }

    private JSONObject inquireBeforeExpiringObstacleTask() {
        JSONObject obstacle = node("S08", "MOUNTAIN_PASS", null);
        obstacle.put("hasObstacle", true);
        JSONObject expiring = task("T_EXPIRING", "S08", "MOUNTAIN");
        expiring.put("processType", "STATION_PROCESS");
        expiring.put("processRound", 4);
        expiring.put("expireRound", 195);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 188);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        JSONObject self = player(1002, "green", "IDLE", "S07", 90);
        self.put("goodFruit", 1);
        inquire.put("players", array(
                self,
                player(2002, "blue", "IDLE", "S03", 90)));
        inquire.put("nodes", array(
                node("S07", "STATION", null),
                obstacle,
                node("S05", "WATER_STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(expiring));
        return inquire;
    }

    private JSONObject startWithHotBranchAndRoadChoices() {
        JSONObject start = new JSONObject(true);
        start.put("durationRound", 600);
        start.put("nodes", array(
                node("S01", null, null),
                node("S02", null, null),
                node("S03", null, null),
                node("S15", "GATE", "VERIFY")));
        start.put("edges", array(
                edge("S01", "S02", "BRANCH", 8),
                edge("S02", "S15", "BRANCH", 8),
                edge("S01", "S03", "ROAD", 10),
                edge("S03", "S15", "ROAD", 10)));
        return start;
    }

    private JSONObject inquireDuringHotWeatherWithBranchAndRoadTasks() {
        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 120);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S01", 0),
                player(2002, "blue", "IDLE", "S01", 0)));
        inquire.put("nodes", array(
                node("S01", null, null),
                node("S02", null, null),
                node("S03", null, null),
                node("S15", "GATE", "VERIFY")));
        inquire.put("tasks", array(
                task("T_BRANCH", "S02", "BRANCH"),
                task("T_ROAD", "S03", "ROAD")));
        JSONObject weather = new JSONObject(true);
        weather.put("active", array(weather("HOT1", "HOT", "ALL", 100, 120)));
        weather.put("forecast", new JSONArray());
        inquire.put("weather", weather);
        return inquire;
    }

    private JSONObject startForLateSafeTaskClosure() {
        JSONObject start = new JSONObject(true);
        start.put("durationRound", 600);
        start.put("nodes", array(
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S07", "S14", "ROAD", 20),
                edge("S14", "S15", "ROAD", 10)));
        return start;
    }

    private JSONObject inquireAtSafeCurrentTaskDuringClosure() {
        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 431);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S07", 90),
                player(2002, "blue", "IDLE", "S03", 90)));
        inquire.put("nodes", array(
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        JSONObject task = task("T_SAFE_CURRENT", "S07", "ROAD");
        task.put("expireRound", 560);
        inquire.put("tasks", array(task));
        return inquire;
    }

    private JSONObject inquireAtGateWhileOpponentIsVerifying() {
        JSONObject opponent = player(2002, "blue", "VERIFYING", "S14", 180);
        JSONObject currentProcess = new JSONObject(true);
        currentProcess.put("processType", "VERIFY_GATE");
        currentProcess.put("targetNodeId", "S14");
        opponent.put("currentProcess", currentProcess);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 465);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S14", 180),
                opponent));
        inquire.put("nodes", array(
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", new JSONArray());
        return inquire;
    }

    private JSONObject inquireWithOneSquadMemberAndRemoteObstacle() {
        JSONObject self = player(1002, "green", "IDLE", "S07", 30);
        self.put("squadAvailable", 1);
        JSONObject obstacle = node("S10", "MOUNTAIN_PASS", null);
        obstacle.put("hasObstacle", true);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 120);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                self,
                player(2002, "blue", "IDLE", "S03", 30)));
        inquire.put("nodes", array(
                node("S07", "STATION", null),
                obstacle,
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", new JSONArray());
        return inquire;
    }

    private JSONObject startForLowOddsTaskRace() {
        JSONObject start = new JSONObject(true);
        start.put("durationRound", 600);
        start.put("nodes", array(
                node("S11", "PASS", "PASS_TRANSFER"),
                node("S12", "STATION", null),
                node("S13", "STATION", "PALACE_TRANSFER"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S11", "S12", "ROAD", 1),
                edge("S12", "S13", "ROAD", 1),
                edge("S13", "S14", "ROAD", 1),
                edge("S14", "S15", "ROAD", 1)));
        return start;
    }

    private JSONObject inquireAtLowOddsTaskRace() {
        JSONObject self = player(1002, "green", "IDLE", "S11", 120);
        self.put("freshness", 79.5D);
        JSONObject resources = new JSONObject(true);
        resources.put("OFFICIAL_PERMIT", 1);
        self.put("resources", resources);
        JSONObject opponent = player(2002, "blue", "IDLE", "S11", 120);

        JSONObject task = task("T_RISKY", "S11", "MOUNTAIN");
        task.put("score", 30);
        task.put("expireRound", 520);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 358);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(self, opponent));
        inquire.put("nodes", array(
                node("S11", "PASS", "PASS_TRANSFER"),
                node("S12", "STATION", null),
                node("S13", "STATION", "PALACE_TRANSFER"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(task));
        return inquire;
    }

    private JSONObject inquireWithHeldHorseAfterTaskMilestone() {
        JSONObject self = player(1002, "green", "IDLE", "S09", 150);
        JSONObject resources = new JSONObject(true);
        resources.put("FAST_HORSE", 1);
        self.put("resources", resources);

        JSONObject distantHorseTask = task("T_DISTANT_HORSE", "S04", "WATER");
        distantHorseTask.put("taskTemplateId", "T06");
        distantHorseTask.put("processType", "WIN_HORSE_WINDOW");
        distantHorseTask.put("expireRound", 520);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 260);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                self,
                player(2002, "blue", "IDLE", "S07", 150)));
        inquire.put("nodes", array(
                node("S04", "DOCK", "BOARD"),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(distantHorseTask));
        return inquire;
    }

    private JSONObject inquireAtCurrentTaskAtFullScoreCap() {
        JSONObject task = task("T_FINAL_STEP", "S07", "ROAD");
        task.put("score", 15);
        task.put("processType", "STATION_PROCESS");
        task.put("processRound", 4);
        task.put("expireRound", 520);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 431);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S07", 150),
                player(2002, "blue", "IDLE", "S03", 150)));
        inquire.put("nodes", array(
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(task));
        return inquire;
    }

    private JSONObject startForWaterOpeningTempo() {
        JSONObject start = new JSONObject(true);
        start.put("durationRound", 600);
        start.put("nodes", array(
                node("S02", "CHECKPOINT", "TRANSFER"),
                node("S03", "PASS", null),
                node("S04", "DOCK", "BOARD"),
                node("S05", "WATER_STATION", "WATER_TRANSFER"),
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S02", "S03", "ROAD", 25),
                edge("S03", "S07", "ROAD", 54),
                edge("S07", "S09", "ROAD", 46),
                edge("S09", "S14", "ROAD", 58),
                edge("S14", "S15", "ROAD", 10),
                edge("S02", "S04", "ROAD", 20),
                edge("S04", "S05", "WATER", 44),
                edge("S05", "S09", "WATER", 48),
                edge("S04", "S07", "BRANCH", 54)));
        return start;
    }

    private JSONObject inquireAtWaterOpeningWithBacktrackAndForwardTasks() {
        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 102);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S04", 30),
                player(2002, "blue", "MOVING", "S04", 60)));
        inquire.put("nodes", array(
                node("S02", "CHECKPOINT", "TRANSFER"),
                node("S03", "PASS", null),
                node("S04", "DOCK", "BOARD"),
                node("S05", "WATER_STATION", "WATER_TRANSFER"),
                node("S07", "STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        JSONObject backtrackTask = task("T_BACKTRACK_ROAD", "S03", "ROAD");
        backtrackTask.put("expireRound", 221);
        JSONObject forwardTask = task("T_FORWARD_WATER", "S05", "WATER");
        forwardTask.put("expireRound", 320);
        inquire.put("tasks", array(backtrackTask, forwardTask));
        inquire.put("events", array(processComplete(1002, "BOARD", "S04")));
        return inquire;
    }

    private JSONObject startForMovingResourceGuard() {
        JSONObject start = new JSONObject(true);
        start.put("durationRound", 600);
        start.put("nodes", array(
                node("S09", "STATION", null),
                node("S10", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S09", "S10", "ROAD", 40),
                edge("S10", "S14", "ROAD", 54),
                edge("S14", "S15", "ROAD", 10)));
        return start;
    }

    private JSONObject inquireWhileMovingAcrossResourceNode(boolean includeNextNode) {
        JSONObject self = player(1002, "green", "MOVING", "S09", 45);
        if (includeNextNode) {
            self.put("nextNodeId", "S10");
        }
        JSONObject s09 = node("S09", "STATION", null);
        JSONObject stock = new JSONObject(true);
        stock.put("FAST_HORSE", 1);
        s09.put("resourceStock", stock);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 252);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                self,
                player(2002, "blue", "MOVING", "S09", 120)));
        inquire.put("nodes", array(
                s09,
                node("S10", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", new JSONArray());
        return inquire;
    }

    private JSONObject startForOpeningTransferRace() {
        JSONObject start = new JSONObject(true);
        start.put("durationRound", 600);
        start.put("nodes", array(
                node("S02", "CHECKPOINT", "TRANSFER"),
                node("S04", "DOCK", "BOARD"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S02", "S04", "WATER", 25),
                edge("S04", "S14", "WATER", 120),
                edge("S14", "S15", "ROAD", 10)));
        return start;
    }

    private JSONObject inquireAtContestedTransferBeforeWaterTask(boolean processRequired) {
        JSONObject opponent = player(2002, "blue", processRequired ? "IDLE" : "PROCESSING", "S02", 0);
        if (!processRequired) {
            JSONObject currentProcess = new JSONObject(true);
            currentProcess.put("processType", "TRANSFER");
            currentProcess.put("targetNodeId", "S02");
            opponent.put("currentProcess", currentProcess);
        }

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 50);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S02", 0),
                opponent));
        inquire.put("nodes", array(
                node("S02", "CHECKPOINT", "TRANSFER"),
                node("S04", "DOCK", "BOARD"),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(task("T_WATER_OPENING", "S04", "WATER")));
        if (processRequired) {
            JSONObject result = new JSONObject(true);
            result.put("playerId", 1002);
            result.put("round", 49);
            result.put("errorCode", "PROCESS_REQUIRED");
            inquire.put("actionResults", array(result));
        }
        return inquire;
    }

    private JSONObject inquireWhileCommittedToGuardedNextNode() {
        JSONObject self = player(1002, "green", "WAITING", "S09", 90);
        self.put("nextNodeId", "S10");
        JSONObject s10 = node("S10", "STATION", null);
        JSONObject guard = new JSONObject(true);
        guard.put("ownerTeamId", "blue");
        guard.put("defense", 3);
        s10.put("guard", guard);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 430);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                self,
                player(2002, "blue", "DELIVERED", "S15", 150)));
        inquire.put("nodes", array(
                node("S09", "STATION", null),
                s10,
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", new JSONArray());
        return inquire;
    }

    private JSONObject inquireIdleBeforeGuardedNextHop() {
        JSONObject self = player(1002, "green", "IDLE", "S09", 90);
        JSONObject s10 = node("S10", "STATION", null);
        JSONObject guard = new JSONObject(true);
        guard.put("ownerTeamId", "blue");
        guard.put("defense", 6);
        s10.put("guard", guard);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 291);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                self,
                player(2002, "blue", "DELIVERED", "S15", 150)));
        inquire.put("nodes", array(
                node("S09", "STATION", null),
                s10,
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", new JSONArray());
        return inquire;
    }

    private JSONObject inquireLateIdleBeforeGuardedNextHop() {
        JSONObject inquire = inquireIdleBeforeGuardedNextHop();
        inquire.put("round", 430);
        return inquire;
    }

    private JSONObject startForLateTaskChainChoice() {
        JSONObject start = new JSONObject(true);
        start.put("durationRound", 600);
        start.put("nodes", array(
                node("S05", "WATER_STATION", null),
                node("S09", "STATION", null),
                node("S10", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S05", "S10", "ROAD", 12),
                edge("S10", "S14", "ROAD", 12),
                edge("S05", "S09", "WATER", 18),
                edge("S09", "S14", "WATER", 50),
                edge("S14", "S15", "ROAD", 10)));
        return start;
    }

    private JSONObject inquireLateBeforeReachableTaskWithLowScore() {
        JSONObject task = task("T_LATE_REACHABLE", "S09", "WATER");
        task.put("expireRound", 560);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 420);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S05", 75),
                player(2002, "blue", "IDLE", "S11", 150)));
        inquire.put("nodes", array(
                node("S05", "WATER_STATION", null),
                node("S09", "STATION", null),
                node("S10", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(task));
        return inquire;
    }

    private JSONObject processComplete(int playerId, String processType, String targetNodeId) {
        JSONObject event = new JSONObject(true);
        event.put("type", "PROCESS_COMPLETE");
        JSONObject payload = new JSONObject(true);
        payload.put("playerId", playerId);
        payload.put("processType", processType);
        payload.put("targetNodeId", targetNodeId);
        event.put("payload", payload);
        return event;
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
