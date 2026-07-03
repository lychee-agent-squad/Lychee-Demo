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
    void keepsClaimingSafeCurrentTaskUntilFullTaskScoreCap() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForLateSafeTaskClosure());
        snapshot.updateInquire(inquireAtCurrentTaskBelowFullScoreCap());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("T_FINAL_STEP");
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

        JSONObject self = player(1002, "green", "IDLE", "S07", 90);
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
        JSONObject self = player(1002, "green", "IDLE", "S07", 90);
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
                player(2002, "blue", "IDLE", "S03", 90)));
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
        JSONObject self = player(1002, "green", "IDLE", "S09", 90);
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
                player(2002, "blue", "IDLE", "S07", 90)));
        inquire.put("nodes", array(
                node("S04", "DOCK", "BOARD"),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(distantHorseTask));
        return inquire;
    }

    private JSONObject inquireAtCurrentTaskBelowFullScoreCap() {
        JSONObject task = task("T_FINAL_STEP", "S07", "ROAD");
        task.put("score", 15);
        task.put("processType", "STATION_PROCESS");
        task.put("processRound", 4);
        task.put("expireRound", 520);

        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 352);
        inquire.put("phase", "NORMAL");
        inquire.put("durationRound", 600);
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S07", 170),
                player(2002, "blue", "IDLE", "S03", 170)));
        inquire.put("nodes", array(
                node("S07", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(task));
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
