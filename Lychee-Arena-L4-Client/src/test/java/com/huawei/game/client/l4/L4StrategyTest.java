package com.huawei.game.client.l4;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l4.config.L4StrategyConfig;
import com.huawei.game.client.l4.model.ActionCommand;
import com.huawei.game.client.l4.model.GameSnapshot;
import com.huawei.game.client.l4.strategy.L4Strategy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class L4StrategyTest {
    @Test
    void defaultRoutePreferenceFavorsFastWaterBucketInsteadOfRoadLock() {
        L4StrategyConfig config = L4StrategyConfig.defaults();

        assertThat(config.preferredRouteBucketBonus).isPositive();
        assertThat(config.preferredTaskRouteBuckets).containsExactly("WATER");
    }

    @Test
    void prefersEfficientRouteBucketWhenTaskDetourIsComparable() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S02", "S03", "S04", "S14", "S15");
        start.put("edges", new JSONArray());
        start.getJSONArray("edges").add(edge("S02", "S03", 10));
        start.getJSONArray("edges").add(edge("S03", "S14", 100));
        JSONObject toWater = edge("S02", "S04", 10);
        toWater.put("routeType", "WATER");
        start.getJSONArray("edges").add(toWater);
        JSONObject waterToGate = edge("S04", "S14", 100);
        waterToGate.put("routeType", "WATER");
        start.getJSONArray("edges").add(waterToGate);
        start.getJSONArray("edges").add(edge("S14", "S15", 10));
        snapshot.updateStart(start);

        JSONObject inquire = inquireAt("S02", self -> self.put("taskScore", 0), new JSONArray());
        inquire.getJSONArray("tasks").add(task("T_ROAD_FIRST", "S03", 30, "ROAD"));
        inquire.getJSONArray("tasks").add(task("T_WATER_FAST", "S04", 30, "WATER"));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void emitsWindowCardTogetherWithMainActionWhenContestIsActive() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(startWithEdges("S07", "S09", "S14", "S15"));
        JSONArray contests = new JSONArray();
        JSONObject contest = new JSONObject(true);
        contest.put("contestId", "C_RESOURCE_1");
        contest.put("contestType", "RESOURCE");
        contest.put("targetNodeId", "S07");
        contest.put("resourceType", "FAST_HORSE");
        contest.put("redPlayerId", 1001);
        contest.put("bluePlayerId", 2002);
        contest.put("roundIndex", 1);
        contest.put("totalRounds", 3);
        contests.add(contest);
        snapshot.updateInquire(inquireAt("S07", self -> {
            self.put("teamId", "BLUE");
            self.put("goodFruit", 95);
            self.put("freshness", 95.0D);
            self.put("guardActionPoint", 1);
        }, contests));

        ActionCommand action = new L4Strategy().decide(snapshot);
        JSONArray actions = action.toGameActions(snapshot.getMatchId(), 2002, snapshot.getRound()).getJSONArray("actions");

        assertThat(actions).anySatisfy(item -> {
            JSONObject roleAction = (JSONObject) item;
            assertThat(roleAction.getString("action")).isEqualTo("WINDOW_CARD");
            assertThat(roleAction.getString("contestId")).isEqualTo("C_RESOURCE_1");
            assertThat(roleAction.getString("card")).isIn("YAN_DIE", "QIANG_XING", "BING_ZHENG", "XIAN_GONG");
        });
    }

    @Test
    void claimsSafeCurrentTaskAfterTaskDiscountMilestone() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(startWithEdges("S10", "S11", "S14", "S15"));
        JSONObject inquire = inquireAt("S10", self -> self.put("taskScore", 90), new JSONArray());
        JSONObject task = new JSONObject(true);
        task.put("taskId", "T_HIGH_SCORE");
        task.put("nodeId", "S10");
        task.put("score", 30);
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("expireRound", 520);
        inquire.getJSONArray("tasks").add(task);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("T_HIGH_SCORE");
    }

    @Test
    void startsDeliveryAfterRawTaskScoreReachesFullTaskScoreCap() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(startWithEdges("S07", "S14", "S15"));
        JSONObject inquire = inquireAt("S07", self -> self.put("taskScore", 135), new JSONArray());
        inquire.put("round", 431);
        JSONObject extraTask = task("T_EXTRA_AFTER_CAP", "S07", 30, "ROAD");
        extraTask.put("processType", "STATION_PROCESS");
        extraTask.put("processRound", 4);
        extraTask.put("expireRound", 520);
        inquire.getJSONArray("tasks").add(extraTask);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S14");
    }

    @Test
    void claimsCurrentNonPreferredTaskBeforeLeavingForPreferredRouteTask() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(startWithEdges("S09", "S10", "S14", "S15"));
        JSONObject inquire = inquireAt("S09", self -> self.put("taskScore", 60), new JSONArray());
        inquire.getJSONArray("tasks").add(task("T_WATER_CURRENT", "S09", 30, "WATER"));
        inquire.getJSONArray("tasks").add(task("T_ROAD_NEXT", "S10", 30, "ROAD"));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("T_WATER_CURRENT");
    }

    @Test
    void claimsSafeCurrentTaskBeforeUrgentDeliveryClosureLeavesNode() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S07", "S09", "S10", "S11", "S12", "S13", "S14", "S15");
        start.put("durationRound", 600);
        start.put("edges", new JSONArray());
        start.getJSONArray("edges").add(edge("S07", "S09", 46));
        start.getJSONArray("edges").add(edge("S09", "S10", 40));
        start.getJSONArray("edges").add(edge("S10", "S11", 36));
        start.getJSONArray("edges").add(edge("S11", "S12", 20));
        start.getJSONArray("edges").add(edge("S12", "S13", 25));
        start.getJSONArray("edges").add(edge("S13", "S14", 18));
        start.getJSONArray("edges").add(edge("S14", "S15", 10));
        start.getJSONArray("nodes").stream()
                .map(JSONObject.class::cast)
                .filter(node -> "S11".equals(node.getString("nodeId")))
                .findFirst()
                .ifPresent(node -> node.put("processType", "PASS_TRANSFER"));
        start.getJSONArray("nodes").stream()
                .map(JSONObject.class::cast)
                .filter(node -> "S13".equals(node.getString("nodeId")))
                .findFirst()
                .ifPresent(node -> node.put("processType", "PALACE_TRANSFER"));
        snapshot.updateStart(start);
        JSONObject inquire = inquireAt("S07", self -> self.put("taskScore", 30), new JSONArray());
        inquire.put("round", 260);
        JSONObject currentTask = task("T_ROAD_CURRENT", "S07", 30, "ROAD");
        currentTask.put("processType", "STATION_PROCESS");
        currentTask.put("processRound", 4);
        currentTask.put("expireRound", 520);
        inquire.getJSONArray("tasks").add(currentTask);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("T_ROAD_CURRENT");
    }

    @Test
    void claimsHorseResourceForCurrentTaskWhenExpiryBudgetIsStillSafe() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = deliveryCorridorStart();
        snapshot.updateStart(start);
        JSONObject inquire = inquireAt("S09", self -> self.put("taskScore", 30), new JSONArray());
        inquire.put("round", 305);
        JSONObject node = nodeState("S09");
        JSONObject stock = new JSONObject(true);
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        addDeliveryCorridorNodeStates(inquire, node);
        JSONObject currentTask = task("T_HORSE_CURRENT", "S09", 30, "WATER");
        currentTask.put("taskTemplateId", "T06");
        currentTask.put("processType", "CLAIM_TASK");
        currentTask.put("processRound", 3);
        currentTask.put("expireRound", 320);
        inquire.getJSONArray("tasks").add(currentTask);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getResourceType()).isEqualTo("FAST_HORSE");
    }

    @Test
    void skipsHorseResourceForCurrentTaskWhenExpiryBudgetIsAlreadyUnsafe() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = deliveryCorridorStart();
        snapshot.updateStart(start);
        JSONObject inquire = inquireAt("S09", self -> self.put("taskScore", 30), new JSONArray());
        inquire.put("round", 319);
        JSONObject node = nodeState("S09");
        JSONObject stock = new JSONObject(true);
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        addDeliveryCorridorNodeStates(inquire, node);
        JSONObject currentTask = task("T_HORSE_CURRENT", "S09", 30, "WATER");
        currentTask.put("taskTemplateId", "T06");
        currentTask.put("processType", "CLAIM_TASK");
        currentTask.put("processRound", 3);
        currentTask.put("expireRound", 320);
        inquire.getJSONArray("tasks").add(currentTask);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void routesToSafeAheadHorseTaskInsteadOfRepeatingCurrentSpeedResourceContest() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S07", "S09", "S10", "S11", "S12", "S13", "S14", "S15");
        start.put("durationRound", 600);
        start.put("edges", new JSONArray());
        start.getJSONArray("edges").add(edge("S07", "S09", 46));
        start.getJSONArray("edges").add(edge("S09", "S10", 40));
        start.getJSONArray("edges").add(edge("S10", "S11", 36));
        start.getJSONArray("edges").add(edge("S11", "S12", 20));
        start.getJSONArray("edges").add(edge("S12", "S13", 25));
        start.getJSONArray("edges").add(edge("S13", "S14", 18));
        start.getJSONArray("edges").add(edge("S14", "S15", 10));
        snapshot.updateStart(start);
        JSONObject inquire = inquireAt("S07", self -> self.put("taskScore", 30), new JSONArray());
        inquire.put("round", 241);
        JSONObject s07 = nodeState("S07");
        JSONObject s07Stock = new JSONObject(true);
        s07Stock.put("SHORT_HORSE", 1);
        s07.put("resourceStock", s07Stock);
        inquire.getJSONArray("nodes").add(s07);
        JSONObject s09 = nodeState("S09");
        JSONObject s09Stock = new JSONObject(true);
        s09Stock.put("FAST_HORSE", 1);
        s09.put("resourceStock", s09Stock);
        addDeliveryCorridorNodeStates(inquire, s09);
        JSONObject opponent = new JSONObject(true);
        opponent.put("playerId", 1002);
        opponent.put("teamId", "RED");
        opponent.put("state", "IDLE");
        opponent.put("currentNodeId", "S07");
        opponent.put("freshness", 85.0D);
        opponent.put("goodFruit", 96);
        opponent.put("resources", new JSONObject(true));
        opponent.put("buffs", new JSONArray());
        inquire.getJSONArray("players").add(opponent);
        JSONObject aheadTask = task("T_HORSE_AHEAD", "S09", 30, "WATER");
        aheadTask.put("taskTemplateId", "T06");
        aheadTask.put("processType", "CLAIM_TASK");
        aheadTask.put("processRound", 3);
        aheadTask.put("expireRound", 320);
        inquire.getJSONArray("tasks").add(aheadTask);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
    }

    @Test
    void leavesHorseTaskAfterLosingCurrentSpeedResourceWindow() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(deliveryCorridorStart());

        JSONObject inquire = inquireAt("S09", self -> self.put("taskScore", 60), new JSONArray());
        inquire.put("round", 236);
        addDeliveryCorridorNodeStates(inquire, nodeState("S09"));
        JSONObject horseTask = task("T_HORSE_AFTER_LOSS", "S09", 30, "ROAD");
        horseTask.put("processType", "CLAIM_TASK");
        horseTask.put("processRound", 3);
        horseTask.put("expireRound", 420);
        inquire.getJSONArray("tasks").add(horseTask);
        JSONArray events = new JSONArray();
        JSONObject resourceWin = new JSONObject(true);
        resourceWin.put("type", "RESOURCE_CONTEST_WIN");
        JSONObject payload = new JSONObject(true);
        payload.put("playerId", 1002);
        payload.put("targetNodeId", "S09");
        payload.put("resourceType", "FAST_HORSE");
        resourceWin.put("payload", payload);
        events.add(resourceWin);
        inquire.put("events", events);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_TASK");
    }

    @Test
    void leavesCurrentTaskAfterRepeatedWindowDrawInsteadOfRetryingSuppressedObject() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S07", "S09", "S10", "S11", "S14", "S15");
        start.put("durationRound", 600);
        snapshot.updateStart(start);

        JSONObject inquire = inquireAt("S07", self -> self.put("taskScore", 90), new JSONArray());
        inquire.put("round", 188);
        inquire.getJSONArray("tasks").add(task("T_010", "S07", 30, "ROAD"));
        JSONArray messages = new JSONArray();
        messages.add(windowDraw("C_174_001", "T_010", "S07"));
        messages.add(windowDraw("C_181_002", "T_010", "S07"));
        inquire.put("messages", messages);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
    }

    @Test
    void ignoresSuppressedWindowContestAndContinuesMainPlanAfterRepeatedDraw() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S07", "S09", "S10", "S11", "S14", "S15");
        start.put("durationRound", 600);
        snapshot.updateStart(start);

        JSONArray contests = new JSONArray();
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
        contests.add(suppressed);

        JSONObject inquire = inquireAt("S07", self -> self.put("taskScore", 90), contests);
        inquire.put("round", 188);
        inquire.getJSONArray("tasks").add(task("T_010", "S07", 30, "ROAD"));
        JSONArray messages = new JSONArray();
        messages.add(windowDraw("C_174_001", "T_010", "S07"));
        messages.add(windowDraw("C_181_002", "T_010", "S07"));
        inquire.put("messages", messages);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
        assertThat(action.getSupplementalActions())
                .noneMatch(item -> "WINDOW_CARD".equals(item.getAction()));
    }

    @Test
    void suppressedWindowContestAloneIsEnoughToAvoidTheCoolingObject() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S07", "S09", "S10", "S11", "S14", "S15");
        start.put("durationRound", 600);
        snapshot.updateStart(start);

        JSONArray contests = new JSONArray();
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
        contests.add(suppressed);

        JSONObject inquire = inquireAt("S07", self -> self.put("taskScore", 90), contests);
        inquire.put("round", 188);
        inquire.getJSONArray("tasks").add(task("T_010", "S07", 30, "ROAD"));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
    }

    @Test
    void leavesCurrentTaskAfterServerRejectsSuppressedWindowRetry() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S07", "S09", "S10", "S11", "S14", "S15");
        start.put("durationRound", 600);
        snapshot.updateStart(start);

        JSONObject inquire = inquireAt("S07", self -> self.put("taskScore", 90), new JSONArray());
        inquire.put("round", 188);
        inquire.getJSONArray("tasks").add(task("T_010", "S07", 30, "ROAD"));
        JSONArray actionResults = new JSONArray();
        JSONObject rejected = new JSONObject(true);
        rejected.put("playerId", 2002);
        rejected.put("errorCode", "WINDOW_DRAW_RETRY_LIMIT");
        rejected.put("objectKey", "TASK:T_010");
        rejected.put("taskId", "T_010");
        actionResults.add(rejected);
        inquire.put("actionResults", actionResults);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
    }

    @Test
    void leavesCurrentResourceAfterObjectBusyInsteadOfRepeatingClaim() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S07", "S09", "S10", "S11", "S14", "S15");
        start.put("durationRound", 600);
        snapshot.updateStart(start);

        JSONObject inquire = inquireAt("S07", self -> {
            self.put("taskScore", 90);
            self.put("freshness", 89.0D);
        }, new JSONArray());
        inquire.put("round", 188);
        JSONObject s07 = nodeState("S07");
        JSONObject stock = new JSONObject(true);
        stock.put("ICE_BOX", 1);
        s07.put("resourceStock", stock);
        inquire.getJSONArray("nodes").add(s07);
        addDeliveryCorridorNodeStates(inquire, nodeState("S09"));
        JSONArray actionResults = new JSONArray();
        JSONObject rejected = new JSONObject(true);
        rejected.put("playerId", 2002);
        rejected.put("errorCode", "OBJECT_BUSY");
        rejected.put("objectKey", "RESOURCE:S07:ICE_BOX");
        rejected.put("targetNodeId", "S07");
        rejected.put("resourceType", "ICE_BOX");
        actionResults.add(rejected);
        inquire.put("actionResults", actionResults);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
    }

    @Test
    void verifiesGateAtTaskDiscountMilestoneInsteadOfLeavingForExtraTask() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(startWithEdges("S10", "S11", "S14", "S15"));
        JSONObject inquire = inquireAt("S14", self -> self.put("taskScore", 90), new JSONArray());
        inquire.put("round", 340);
        JSONObject backtrackTask = task("T_BACKTRACK_EXTRA", "S10", 30, "ROAD");
        backtrackTask.put("expireRound", 520);
        inquire.getJSONArray("tasks").add(backtrackTask);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("VERIFY_GATE");
        assertThat(action.getTargetNodeId()).isEqualTo("S14");
    }

    @Test
    void waitsAtGateWhenOpponentAlreadyOwnsVerifyProcess() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(startWithEdges("S10", "S11", "S14", "S15"));
        JSONObject inquire = inquireAt("S14", self -> self.put("taskScore", 180), new JSONArray());
        inquire.put("round", 465);
        JSONObject opponent = new JSONObject(true);
        opponent.put("playerId", 1002);
        opponent.put("teamId", "RED");
        opponent.put("state", "VERIFYING");
        opponent.put("currentNodeId", "S14");
        opponent.put("freshness", 80.0D);
        opponent.put("goodFruit", 98);
        JSONObject currentProcess = new JSONObject(true);
        currentProcess.put("processType", "VERIFY_GATE");
        currentProcess.put("targetNodeId", "S14");
        opponent.put("currentProcess", currentProcess);
        opponent.put("resources", new JSONObject(true));
        opponent.put("buffs", new JSONArray());
        inquire.getJSONArray("players").add(opponent);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("WAIT");
    }

    @Test
    void doesNotDispatchSquadClearWhenOnlyOneSquadMemberIsAvailable() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(startWithEdges("S07", "S09", "S14", "S15"));
        JSONObject inquire = inquireAt("S07", self -> {
            self.put("taskScore", 30);
            self.put("squadAvailable", 1);
        }, new JSONArray());
        inquire.put("round", 120);
        JSONObject obstacle = nodeState("S10");
        obstacle.put("hasObstacle", true);
        inquire.getJSONArray("nodes").add(obstacle);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getSupplementalActions())
                .noneMatch(item -> "SQUAD_CLEAR".equals(item.getAction()));
    }

    @Test
    void prefersOpenRoadTaskWhenOpponentAlreadyOccupiesWaterOpening() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S02", "S03", "S14", "S15");
        start.getJSONArray("edges").add(edge("S02", "S04"));
        start.getJSONArray("edges").add(edge("S04", "S14"));
        JSONObject s04 = new JSONObject(true);
        s04.put("nodeId", "S04");
        s04.put("nodeType", "DOCK");
        start.getJSONArray("nodes").add(s04);
        snapshot.updateStart(start);
        JSONObject inquire = inquireAt("S02", self -> self.put("taskScore", 0), new JSONArray());
        JSONObject opponent = new JSONObject(true);
        opponent.put("playerId", 1002);
        opponent.put("teamId", "RED");
        opponent.put("state", "IDLE");
        opponent.put("currentNodeId", "S04");
        opponent.put("freshness", 100.0D);
        opponent.put("goodFruit", 100);
        opponent.put("resources", new JSONObject(true));
        opponent.put("buffs", new JSONArray());
        inquire.getJSONArray("players").add(opponent);
        inquire.getJSONArray("tasks").add(task("T_ROAD", "S03", 30, "ROAD"));
        inquire.getJSONArray("tasks").add(task("T_WATER", "S04", 30, "WATER"));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S03");
    }

    @Test
    void opensWithAlternativeTaskWhenOpponentAlreadyOwnsThePreferredRacePoint() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S02", "S03", "S14", "S15");
        JSONObject s04 = new JSONObject(true);
        s04.put("nodeId", "S04");
        start.getJSONArray("nodes").add(s04);
        start.getJSONArray("edges").add(edge("S02", "S04"));
        start.getJSONArray("edges").add(edge("S04", "S14"));
        snapshot.updateStart(start);
        JSONObject inquire = inquireAt("S02", self -> self.put("taskScore", 0), new JSONArray());
        JSONObject opponent = new JSONObject(true);
        opponent.put("playerId", 1002);
        opponent.put("teamId", "RED");
        opponent.put("state", "IDLE");
        opponent.put("currentNodeId", "S03");
        opponent.put("freshness", 100.0D);
        opponent.put("goodFruit", 100);
        opponent.put("resources", new JSONObject(true));
        opponent.put("buffs", new JSONArray());
        inquire.getJSONArray("players").add(opponent);
        inquire.getJSONArray("tasks").add(task("T_ROAD", "S03", 30, "ROAD"));
        inquire.getJSONArray("tasks").add(task("T_WATER", "S04", 30, "WATER"));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void contestsResourceRichRacePointWhenOpponentIsMovingTowardIt() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S02", "S03", "S14", "S15");
        JSONObject s04 = new JSONObject(true);
        s04.put("nodeId", "S04");
        start.getJSONArray("nodes").add(s04);
        start.getJSONArray("edges").add(edge("S02", "S04"));
        start.getJSONArray("edges").add(edge("S04", "S14"));
        snapshot.updateStart(start);
        JSONObject inquire = inquireAt("S02", self -> self.put("taskScore", 0), new JSONArray());
        JSONObject s03 = nodeState("S03");
        JSONObject stock = new JSONObject(true);
        stock.put("ICE_BOX", 1);
        stock.put("PASS_TOKEN", 1);
        s03.put("resourceStock", stock);
        inquire.getJSONArray("nodes").add(nodeState("S02"));
        inquire.getJSONArray("nodes").add(s03);
        JSONObject s04State = nodeState("S04");
        JSONObject s04Stock = new JSONObject(true);
        s04Stock.put("SHORT_HORSE", 1);
        s04State.put("resourceStock", s04Stock);
        inquire.getJSONArray("nodes").add(s04State);
        JSONObject gate = nodeState("S14");
        gate.put("nodeType", "GATE");
        gate.put("processType", "VERIFY");
        inquire.getJSONArray("nodes").add(gate);
        JSONObject terminal = nodeState("S15");
        terminal.put("nodeType", "FINISH");
        terminal.put("terminal", true);
        inquire.getJSONArray("nodes").add(terminal);
        JSONObject opponent = new JSONObject(true);
        opponent.put("playerId", 1002);
        opponent.put("teamId", "RED");
        opponent.put("state", "MOVING");
        opponent.put("currentNodeId", "S02");
        opponent.put("nextNodeId", "S03");
        opponent.put("freshness", 100.0D);
        opponent.put("goodFruit", 100);
        opponent.put("resources", new JSONObject(true));
        opponent.put("buffs", new JSONArray());
        inquire.getJSONArray("players").add(opponent);
        inquire.getJSONArray("tasks").add(task("T_ROAD", "S03", 30, "ROAD"));
        inquire.getJSONArray("tasks").add(task("T_WATER", "S04", 30, "WATER"));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void contestsPreferredRouteTaskWhenEarlyRaceCanStillBeReached() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S02", "S03", "S14", "S15");
        JSONObject s04 = new JSONObject(true);
        s04.put("nodeId", "S04");
        start.getJSONArray("nodes").add(s04);
        start.getJSONArray("edges").add(edge("S02", "S04"));
        start.getJSONArray("edges").add(edge("S04", "S14"));
        snapshot.updateStart(start);
        JSONObject inquire = inquireAt("S02", self -> self.put("taskScore", 0), new JSONArray());
        JSONObject s03 = nodeState("S03");
        JSONObject stock = new JSONObject(true);
        stock.put("ICE_BOX", 1);
        stock.put("PASS_TOKEN", 1);
        s03.put("resourceStock", stock);
        inquire.getJSONArray("nodes").add(nodeState("S02"));
        inquire.getJSONArray("nodes").add(s03);
        JSONObject s04State = nodeState("S04");
        JSONObject s04Stock = new JSONObject(true);
        s04Stock.put("SHORT_HORSE", 1);
        s04State.put("resourceStock", s04Stock);
        inquire.getJSONArray("nodes").add(s04State);
        JSONObject gate = nodeState("S14");
        gate.put("nodeType", "GATE");
        gate.put("processType", "VERIFY");
        inquire.getJSONArray("nodes").add(gate);
        JSONObject terminal = nodeState("S15");
        terminal.put("nodeType", "FINISH");
        terminal.put("terminal", true);
        inquire.getJSONArray("nodes").add(terminal);
        JSONObject opponent = new JSONObject(true);
        opponent.put("playerId", 1002);
        opponent.put("teamId", "RED");
        opponent.put("state", "IDLE");
        opponent.put("currentNodeId", "S02");
        opponent.put("freshness", 100.0D);
        opponent.put("goodFruit", 100);
        opponent.put("resources", new JSONObject(true));
        opponent.put("buffs", new JSONArray());
        inquire.getJSONArray("players").add(opponent);
        inquire.getJSONArray("tasks").add(task("T_ROAD", "S03", 30, "ROAD"));
        inquire.getJSONArray("tasks").add(task("T_WATER", "S04", 30, "WATER"));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void skipsLateWindowCostResourceWhenTaskDiscountMilestoneCanCloseDelivery() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S13", "S14", "S15");
        snapshot.updateStart(start);
        JSONObject inquire = inquireAt("S13", self -> {
            self.put("taskScore", 90);
            self.put("goodFruit", 90);
            self.put("freshness", 80.0D);
        }, new JSONArray());
        inquire.put("round", 461);
        inquire.put("phase", "RUSH");
        JSONObject s13 = nodeState("S13");
        JSONObject stock = new JSONObject(true);
        stock.put("PASS_TOKEN", 1);
        stock.put("OFFICIAL_PERMIT", 1);
        s13.put("resourceStock", stock);
        inquire.getJSONArray("nodes").add(s13);
        inquire.getJSONArray("tasks").add(task("T_GATE", "S14", 30, "ROAD"));
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("RUSH_SPEED");
    }

    @Test
    void prefersReachableExpiringHighValueTaskOverSaferLaterTask() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S03", "S07", "S14", "S15");
        JSONObject s06 = new JSONObject(true);
        s06.put("nodeId", "S06");
        JSONObject s08 = new JSONObject(true);
        s08.put("nodeId", "S08");
        start.getJSONArray("nodes").add(s06);
        start.getJSONArray("nodes").add(s08);
        JSONObject edgeToSix = edge("S03", "S06");
        edgeToSix.put("routeType", "MOUNTAIN");
        JSONObject edgeToEight = edge("S06", "S08");
        edgeToEight.put("routeType", "MOUNTAIN");
        JSONObject edgeToGate = edge("S08", "S14");
        edgeToGate.put("routeType", "MOUNTAIN");
        start.getJSONArray("edges").add(edgeToSix);
        start.getJSONArray("edges").add(edgeToEight);
        start.getJSONArray("edges").add(edgeToGate);
        snapshot.updateStart(start);
        JSONObject inquire = inquireAt("S03", self -> self.put("taskScore", 30), new JSONArray());
        inquire.put("round", 90);
        inquire.getJSONArray("tasks").add(task("T_SAFE_ROAD", "S07", 30, "ROAD"));
        JSONObject urgent = task("T_URGENT_MOUNTAIN", "S08", 30, "MOUNTAIN");
        urgent.put("expireRound", 221);
        inquire.getJSONArray("tasks").add(urgent);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S06");
    }

    @Test
    void headsToGateAtTaskDiscountMilestoneInsteadOfBacktrackingForExtraTask() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject start = startWithEdges("S10", "S11", "S14", "S15");
        JSONObject s09 = new JSONObject(true);
        s09.put("nodeId", "S09");
        JSONObject s04 = new JSONObject(true);
        s04.put("nodeId", "S04");
        start.getJSONArray("nodes").add(s09);
        start.getJSONArray("nodes").add(s04);
        start.getJSONArray("edges").add(edge("S10", "S09"));
        start.getJSONArray("edges").add(edge("S09", "S04"));
        start.getJSONArray("edges").add(edge("S04", "S14"));
        snapshot.updateStart(start);
        JSONObject inquire = inquireAt("S10", self -> self.put("taskScore", 90), new JSONArray());
        inquire.put("round", 340);
        JSONObject backtrackTask = task("T_BACKTRACK_HIGH", "S04", 30, "WATER");
        backtrackTask.put("expireRound", 520);
        inquire.getJSONArray("tasks").add(backtrackTask);
        snapshot.updateInquire(inquire);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S11");
    }

    private JSONObject startWithEdges(String... nodes) {
        JSONObject start = new JSONObject(true);
        start.put("matchId", "match_001");
        JSONArray startNodes = new JSONArray();
        for (String nodeId : nodes) {
            JSONObject node = new JSONObject(true);
            node.put("nodeId", nodeId);
            if ("S14".equals(nodeId)) {
                node.put("nodeType", "GATE");
                node.put("processType", "VERIFY");
            }
            if ("S15".equals(nodeId)) {
                node.put("nodeType", "FINISH");
                node.put("terminal", true);
            }
            startNodes.add(node);
        }
        start.put("nodes", startNodes);
        JSONArray edges = new JSONArray();
        for (int i = 0; i < nodes.length - 1; i++) {
            JSONObject edge = new JSONObject(true);
            edge.put("edgeId", nodes[i] + "_" + nodes[i + 1]);
            edge.put("fromNode", nodes[i]);
            edge.put("toNode", nodes[i + 1]);
            edge.put("distance", 10);
            edge.put("routeType", "ROAD");
            edge.put("bidirectional", true);
            edges.add(edge);
        }
        start.put("edges", edges);
        return start;
    }

    private JSONObject edge(String from, String to) {
        JSONObject edge = new JSONObject(true);
        edge.put("edgeId", from + "_" + to);
        edge.put("fromNode", from);
        edge.put("toNode", to);
        edge.put("distance", 10);
        edge.put("routeType", "ROAD");
        edge.put("bidirectional", true);
        return edge;
    }

    private JSONObject edge(String from, String to, int distance) {
        JSONObject edge = edge(from, to);
        edge.put("distance", distance);
        return edge;
    }

    private JSONObject deliveryCorridorStart() {
        JSONObject start = startWithEdges("S09", "S10", "S11", "S12", "S13", "S14", "S15");
        start.put("durationRound", 600);
        start.put("edges", new JSONArray());
        start.getJSONArray("edges").add(edge("S09", "S10", 40));
        start.getJSONArray("edges").add(edge("S10", "S11", 36));
        start.getJSONArray("edges").add(edge("S11", "S12", 20));
        start.getJSONArray("edges").add(edge("S12", "S13", 25));
        start.getJSONArray("edges").add(edge("S13", "S14", 18));
        start.getJSONArray("edges").add(edge("S14", "S15", 10));
        start.getJSONArray("nodes").stream()
                .map(JSONObject.class::cast)
                .filter(node -> "S11".equals(node.getString("nodeId")))
                .findFirst()
                .ifPresent(node -> node.put("processType", "PASS_TRANSFER"));
        start.getJSONArray("nodes").stream()
                .map(JSONObject.class::cast)
                .filter(node -> "S13".equals(node.getString("nodeId")))
                .findFirst()
                .ifPresent(node -> node.put("processType", "PALACE_TRANSFER"));
        return start;
    }

    private void addDeliveryCorridorNodeStates(JSONObject inquire, JSONObject s09) {
        inquire.getJSONArray("nodes").add(s09);
        inquire.getJSONArray("nodes").add(nodeState("S10"));
        JSONObject s11 = nodeState("S11");
        s11.put("processType", "PASS_TRANSFER");
        s11.put("processRound", 5);
        inquire.getJSONArray("nodes").add(s11);
        inquire.getJSONArray("nodes").add(nodeState("S12"));
        JSONObject s13 = nodeState("S13");
        s13.put("processType", "PALACE_TRANSFER");
        s13.put("processRound", 5);
        inquire.getJSONArray("nodes").add(s13);
        JSONObject gate = nodeState("S14");
        gate.put("nodeType", "GATE");
        gate.put("processType", "VERIFY");
        gate.put("processRound", 6);
        inquire.getJSONArray("nodes").add(gate);
        JSONObject terminal = nodeState("S15");
        terminal.put("nodeType", "FINISH");
        terminal.put("terminal", true);
        inquire.getJSONArray("nodes").add(terminal);
    }

    private JSONObject nodeState(String nodeId) {
        JSONObject node = new JSONObject(true);
        node.put("nodeId", nodeId);
        node.put("canWindow", true);
        return node;
    }

    private JSONObject task(String taskId, String nodeId, int score, String routeBucket) {
        JSONObject task = new JSONObject(true);
        task.put("taskId", taskId);
        task.put("nodeId", nodeId);
        task.put("score", score);
        task.put("routeBucket", routeBucket);
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("expireRound", 320);
        return task;
    }

    private JSONObject windowDraw(String contestId, String taskId, String nodeId) {
        JSONObject event = new JSONObject(true);
        event.put("type", "WINDOW_CONTEST_DRAW");
        JSONObject payload = new JSONObject(true);
        payload.put("contestId", contestId);
        payload.put("contestType", "TASK");
        payload.put("targetNodeId", nodeId);
        payload.put("taskId", taskId);
        event.put("payload", payload);
        return event;
    }

    private JSONObject inquireAt(String currentNodeId, java.util.function.Consumer<JSONObject> selfCustomizer,
                                 JSONArray contests) {
        JSONObject inquire = new JSONObject(true);
        inquire.put("matchId", "match_001");
        inquire.put("round", 180);
        inquire.put("phase", "NORMAL");
        JSONArray players = new JSONArray();
        JSONObject self = new JSONObject(true);
        self.put("playerId", 2002);
        self.put("teamId", "BLUE");
        self.put("state", "IDLE");
        self.put("currentNodeId", currentNodeId);
        self.put("verified", false);
        self.put("delivered", false);
        self.put("freshness", 100.0D);
        self.put("goodFruit", 100);
        self.put("badFruit", 0);
        self.put("resources", new JSONObject(true));
        self.put("buffs", new JSONArray());
        selfCustomizer.accept(self);
        players.add(self);
        inquire.put("players", players);
        inquire.put("nodes", new JSONArray());
        inquire.put("tasks", new JSONArray());
        inquire.put("contests", contests);
        return inquire;
    }
}
