package com.huawei.game.client.l5;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.strategy.L5Strategy;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

class L5StrategyTest {
    @Test
    void claimsUsefulResourceAtCurrentNodeBeforeMoving() {
        GameSnapshot snapshot = snapshotAt("S07", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S07");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S07", node);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
        assertThat(action.getResourceType()).isEqualTo("FAST_HORSE");
    }

    @Test
    void usesHorseResourceBeforeRouteMovement() {
        GameSnapshot snapshot = snapshotAt("S01", false, false, null);
        snapshot.getSelf().getResources().put("FAST_HORSE", 1);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("USE_RESOURCE");
        assertThat(action.getResourceType()).isEqualTo("FAST_HORSE");
    }

    @Test
    void claimsActiveTaskWhenStandingOnTaskNode() {
        GameSnapshot snapshot = snapshotAt("S10", false, false, null);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_10");
        task.put("nodeId", "S10");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        snapshot.getTasks().add(task);
        JSONObject targetNode = new JSONObject();
        targetNode.put("nodeId", "S10");
        snapshot.getNodes().put("S10", targetNode);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("TASK_10");
    }

    @Test
    void prioritizesTaskOverResourceAtCurrentNodeToForceContestAndTaskScore() {
        GameSnapshot snapshot = snapshotAt("S07", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S07");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S07", node);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_AT_S07");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        snapshot.getTasks().add(task);
        JSONObject intelTargetNode = new JSONObject();
        intelTargetNode.put("nodeId", "S10");
        snapshot.getNodes().put("S10", intelTargetNode);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("TASK_AT_S07");
    }

    @Test
    void doesNotClaimExpiredTaskAtCurrentNode() {
        GameSnapshot snapshot = snapshotAt("S07", false, false, null);
        snapshot.setRound(182);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_EXPIRED");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("expireRound", 181);
        task.put("score", 20);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_TASK");
    }

    @Test
    void claimsWindowTriggeredTaskDirectlyAtCurrentNode() {
        GameSnapshot snapshot = snapshotAt("S04", false, false, null, self -> {
            JSONObject resources = new JSONObject();
            resources.put("SHORT_HORSE", 1);
            self.put("resources", resources);
        });
        JSONObject node = new JSONObject();
        node.put("nodeId", "S04");
        node.put("processType", "BOARD");
        node.put("processRound", 6);
        node.put("canWindow", true);
        snapshot.getNodes().put("S04", node);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_WINDOW_TRIGGERED");
        task.put("nodeId", "S04");
        task.put("processType", "WIN_HORSE_WINDOW");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 50);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("TASK_WINDOW_TRIGGERED");
    }

    @Test
    void claimsHorseResourceBeforeHorseWindowTaskWhenMissingStartCost() {
        GameSnapshot snapshot = snapshotAt("S04", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S04");
        node.put("processType", "BOARD");
        node.put("processRound", 6);
        JSONObject stock = new JSONObject();
        stock.put("SHORT_HORSE", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S04", node);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_HORSE_NEEDS_RESOURCE");
        task.put("taskTemplateId", "T06");
        task.put("nodeId", "S04");
        task.put("processType", "WIN_HORSE_WINDOW");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 30);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getResourceType()).isEqualTo("SHORT_HORSE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void l5ClaimsHorseResourceBeforeOrdinaryTaskWhenHorseWindowTaskIsAlsoCurrent() {
        GameSnapshot snapshot = snapshotAt("S09", false, false, null, self -> {
            JSONObject resources = new JSONObject();
            resources.put("PASS_TOKEN", 1);
            self.put("resources", resources);
        });
        JSONObject node = new JSONObject();
        node.put("nodeId", "S09");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S09", node);
        JSONObject stationTask = new JSONObject();
        stationTask.put("taskId", "TASK_STATION_S09");
        stationTask.put("taskTemplateId", "T13");
        stationTask.put("nodeId", "S09");
        stationTask.put("processType", "STATION_PROCESS");
        stationTask.put("active", true);
        stationTask.put("completed", false);
        stationTask.put("failed", false);
        stationTask.put("score", 25);
        stationTask.put("expireRound", 221);
        snapshot.getTasks().add(stationTask);
        JSONObject horseTask = new JSONObject();
        horseTask.put("taskId", "TASK_HORSE_S09");
        horseTask.put("taskTemplateId", "T06");
        horseTask.put("nodeId", "S09");
        horseTask.put("processType", "CLAIM_TASK");
        horseTask.put("active", true);
        horseTask.put("completed", false);
        horseTask.put("failed", false);
        horseTask.put("score", 30);
        horseTask.put("expireRound", 320);
        snapshot.getTasks().add(horseTask);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getResourceType()).isEqualTo("FAST_HORSE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
    }

    @Test
    void usesIntelResourceOnHighValueTargetBeforeMoving() {
        GameSnapshot snapshot = snapshotAt("S01", false, false, null, self -> {
            JSONObject resources = new JSONObject();
            resources.put("INTEL", 1);
            self.put("resources", resources);
        });
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_SCOUT_FIRST");
        task.put("nodeId", "S10");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        snapshot.getTasks().add(task);
        JSONObject intelTargetNode = new JSONObject();
        intelTargetNode.put("nodeId", "S10");
        snapshot.getNodes().put("S10", intelTargetNode);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("USE_RESOURCE");
        assertThat(action.getResourceType()).isEqualTo("INTEL");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void movesTowardHorseWindowTaskToTriggerResourceWindow() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S01", "S02", "S14"),
                "S01", false, false, null);
        snapshot.updateStart(startWithEdges("S01", "S07", "S14"));
        JSONObject node = new JSONObject();
        node.put("nodeId", "S07");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S07", node);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_HORSE_WINDOW");
        task.put("taskTemplateId", "T06");
        task.put("nodeId", "S07");
        task.put("processType", "WIN_HORSE_WINDOW");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
    }

    @Test
    void l5PrefersDockWindowTaskOverNearbyResourceObjective() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S01", "S07", "S14"),
                "S01", false, false, null);
        snapshot.updateStart(startWithEdges("S01", "S04", "S14"));
        JSONObject resourceNode = new JSONObject();
        resourceNode.put("nodeId", "S07");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        resourceNode.put("resourceStock", stock);
        snapshot.getNodes().put("S07", resourceNode);
        JSONObject dockNode = new JSONObject();
        dockNode.put("nodeId", "S04");
        dockNode.put("processType", "BOARD");
        dockNode.put("processRound", 6);
        dockNode.put("canWindow", true);
        snapshot.getNodes().put("S04", dockNode);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_DOCK_WINDOW");
        task.put("taskTemplateId", "T08");
        task.put("nodeId", "S04");
        task.put("processType", "WIN_DOCK_WINDOW");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void l5PrioritizesEarlyTaskOverFastHorseResourceDetour() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S02", "S14", 20, "ROAD"),
                edge("S02", "S03", 40, "ROAD"),
                edge("S03", "S14", 30, "ROAD"),
                edge("S02", "S04", 10, "ROAD"),
                edge("S04", "S14", 15, "ROAD")),
                "S02", false, false, null);
        JSONObject resourceNode = new JSONObject();
        resourceNode.put("nodeId", "S04");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        resourceNode.put("resourceStock", stock);
        snapshot.getNodes().put("S04", resourceNode);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_PASS_NODE");
        task.put("taskTemplateId", "T01");
        task.put("nodeId", "S03");
        task.put("processType", "PASS_NODE");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 30);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S03");
    }

    @Test
    void l5PreservesHorseResourceBeforeHorseWindowTaskRefresh() {
        GameSnapshot snapshot = snapshotAt("S04", false, false, null);
        snapshot.setRound(120);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S04");
        node.put("processType", "BOARD");
        node.put("processRound", 6);
        JSONObject stock = new JSONObject();
        stock.put("SHORT_HORSE", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S04", node);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_RESOURCE");
        assertThat(action.getAction()).isEqualTo("dock");
    }

    @Test
    void l5UsesPassTokenToBreakS07FastHorseResourceWindowTie() {
        GameSnapshot snapshot = snapshotAt("S07", false, false, null, self -> {
            JSONObject resources = new JSONObject();
            resources.put("PASS_TOKEN", 1);
            resources.put("FAST_HORSE", 1);
            self.put("resources", resources);
            self.put("teamId", "RED");
            self.put("guardActionPoint", 1);
            self.put("freshness", 95.0D);
            self.put("goodFruit", 80);
        });
        JSONArray contests = new JSONArray();
        JSONObject contest = activeContest("C_RESOURCE_COUNTER", "RESOURCE", "S09");
        contest.put("redPlayerId", 2002);
        contest.put("bluePlayerId", 1001);
        contest.put("resourceType", "FAST_HORSE");
        contest.put("roundIndex", 1);
        contests.add(contest);
        snapshot.updateInquire(inquireAt("S09", false, false, null, self -> {
            JSONObject resources = new JSONObject();
            resources.put("PASS_TOKEN", 1);
            resources.put("FAST_HORSE", 1);
            self.put("resources", resources);
            self.put("teamId", "RED");
            self.put("guardActionPoint", 1);
            self.put("freshness", 95.0D);
            self.put("goodFruit", 80);
        }, contests, null));

        ActionCommand action = new L5Strategy().decide(snapshot);
        JSONArray actions = action.toGameActions(snapshot.getMatchId(), 2002, snapshot.getRound()).getJSONArray("actions");

        assertThat(actions).anySatisfy(item -> {
            JSONObject roleAction = (JSONObject) item;
            assertThat(roleAction.getString("action")).isEqualTo("WINDOW_CARD");
            assertThat(roleAction.getString("card")).isEqualTo("YAN_DIE");
        });
    }

    @Test
    void l5RedKeepsFreshTributeWhenBlueLikelyUsesFreshTributeCounter() {
        GameSnapshot snapshot = snapshotAt("S03", false, false, null, self -> {
            self.put("teamId", "RED");
            self.put("guardActionPoint", 1);
            self.put("freshness", 95.0D);
            self.put("goodFruit", 90);
        });
        JSONArray contests = new JSONArray();
        JSONObject contest = activeContest("C_TASK_COUNTER", "TASK", "S03");
        contest.put("taskId", "T_001");
        contest.put("redPlayerId", 2002);
        contest.put("bluePlayerId", 1001);
        contest.put("roundIndex", 3);
        contests.add(contest);
        snapshot.updateInquire(inquireAt("S03", false, false, null, self -> {
            self.put("teamId", "RED");
            self.put("guardActionPoint", 1);
            self.put("freshness", 95.0D);
            self.put("goodFruit", 90);
        }, contests, null));

        ActionCommand action = new L5Strategy().decide(snapshot);
        JSONArray actions = action.toGameActions(snapshot.getMatchId(), 2002, snapshot.getRound()).getJSONArray("actions");

        assertThat(actions).anySatisfy(item -> {
            JSONObject roleAction = (JSONObject) item;
            assertThat(roleAction.getString("action")).isEqualTo("WINDOW_CARD");
            assertThat(roleAction.getString("contestId")).isEqualTo("C_TASK_COUNTER");
            assertThat(roleAction.getString("card")).isEqualTo("XIAN_GONG");
        });
    }

    @Test
    void l5BlueAlsoUsesCounterCardInsteadOfTeamBiasedRotation() {
        GameSnapshot snapshot = snapshotAt("S09", false, false, null, self -> {
            self.put("teamId", "BLUE");
            self.put("guardActionPoint", 1);
            self.put("freshness", 95.0D);
            self.put("goodFruit", 90);
        });
        JSONArray contests = new JSONArray();
        JSONObject contest = activeContest("C_RESOURCE_BLUE_COUNTER", "RESOURCE", "S09");
        contest.put("resourceType", "FAST_HORSE");
        contest.put("redPlayerId", 1001);
        contest.put("bluePlayerId", 2002);
        contest.put("roundIndex", 1);
        contests.add(contest);
        snapshot.updateInquire(inquireAt("S09", false, false, null, self -> {
            self.put("teamId", "BLUE");
            self.put("guardActionPoint", 1);
            self.put("freshness", 95.0D);
            self.put("goodFruit", 90);
        }, contests, null));

        ActionCommand action = new L5Strategy().decide(snapshot);
        JSONArray actions = action.toGameActions(snapshot.getMatchId(), 2002, snapshot.getRound()).getJSONArray("actions");

        assertThat(actions).anySatisfy(item -> {
            JSONObject roleAction = (JSONObject) item;
            assertThat(roleAction.getString("action")).isEqualTo("WINDOW_CARD");
            assertThat(roleAction.getString("contestId")).isEqualTo("C_RESOURCE_BLUE_COUNTER");
            assertThat(roleAction.getString("card")).isEqualTo("XIAN_GONG");
        });
    }

    @Test
    void sameWindowInputUsesSameCardForRedAndBlueTeamIds() {
        L5Strategy strategy = new L5Strategy();
        String redCard = decidedWindowCard(strategy, "RED");
        String blueCard = decidedWindowCard(strategy, "BLUE");

        assertThat(redCard).isEqualTo(blueCard);
    }

    @Test
    void clearsObstacleWhenNextHopIsBlocked() {
        GameSnapshot snapshot = snapshotAt("S01", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S07");
        node.put("hasObstacle", true);
        snapshot.getNodes().put("S07", node);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLEAR");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
    }

    @Test
    void prefersOpenAlternativeBeforeClearingObstacle() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S01", "S06", "S14"),
                "S01", false, false, null);
        snapshot.updateStart(startWithEdges("S01", "S07", "S14"));
        JSONObject obstacle = new JSONObject();
        obstacle.put("nodeId", "S06");
        obstacle.put("hasObstacle", true);
        snapshot.getNodes().put("S06", obstacle);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
    }

    @Test
    void bindsBreakOrderWhenVerifyingGateInRushPhase() {
        GameSnapshot snapshot = snapshotAt("S14", false, false, null);
        snapshot.setRound(410);
        snapshot.getSelf().setBreakOrderReady(true);
        snapshot.updateInquire(inquireAt("S14", false, false, null, self -> {
            self.put("breakOrderReady", true);
        }, new JSONArray(), null, "RUSH"));

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("VERIFY_GATE");
        assertThat(action.getTargetNodeId()).isEqualTo("S14");
        assertThat(action.getRushTactic()).isEqualTo("BREAK_ORDER");
    }

    @Test
    void playsWindowCardForActiveContest() {
        GameSnapshot snapshot = snapshotAt("S07", false, false, null, self -> {
            JSONObject resources = new JSONObject();
            resources.put("PASS_TOKEN", 1);
            self.put("resources", resources);
            self.put("guardActionPoint", 1);
        });
        JSONArray contests = new JSONArray();
        JSONObject contest = new JSONObject();
        contest.put("contestId", "C_RESOURCE_1");
        contest.put("contestType", "RESOURCE");
        contest.put("targetNodeId", "S07");
        contest.put("resourceType", "ICE_BOX");
        contest.put("redPlayerId", 1001);
        contest.put("bluePlayerId", 2002);
        contest.put("roundIndex", 1);
        contest.put("totalRounds", 3);
        contest.put("redPoint", 0);
        contest.put("bluePoint", 0);
        contest.put("deadlineRound", snapshot.getRound());
        contests.add(contest);
        snapshot.updateInquire(inquireAt("S07", false, false, null, self -> {
            JSONObject resources = new JSONObject();
            resources.put("PASS_TOKEN", 1);
            self.put("resources", resources);
            self.put("guardActionPoint", 1);
        }, contests, null));

        ActionCommand action = new L5Strategy().decide(snapshot);
        JSONArray actions = action.toGameActions(snapshot.getMatchId(), 2002, snapshot.getRound()).getJSONArray("actions");

        assertThat(actions).anySatisfy(item -> {
            JSONObject roleAction = (JSONObject) item;
            assertThat(roleAction.getString("action")).isEqualTo("WINDOW_CARD");
            assertThat(roleAction.getString("contestId")).isEqualTo("C_RESOURCE_1");
            assertThat(roleAction.getString("card")).isIn("YAN_DIE", "QIANG_XING", "BING_ZHENG", "XIAN_GONG");
        });
    }

    @Test
    void rotatesWindowCardAfterSameObjectDrawToAvoidRepeatTie() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAt("S07", false, false, null, self -> {
            JSONObject resources = new JSONObject();
            resources.put("PASS_TOKEN", 1);
            resources.put("FAST_HORSE", 1);
            self.put("resources", resources);
            self.put("guardActionPoint", 1);
            self.put("freshness", 95.0D);
            self.put("goodFruit", 80);
            self.put("teamId", "BLUE");
        });
        snapshot.updateInquire(inquireWithEvents(windowDrawEvent(
                "EV_DRAW_1", "RESOURCE", "S07", null, "ICE_BOX")));
        JSONArray contests = new JSONArray();
        JSONObject contest = activeContest("C_RESOURCE_2", "RESOURCE", "S07");
        contest.put("resourceType", "ICE_BOX");
        contests.add(contest);
        snapshot.updateInquire(inquireAt("S07", false, false, null, self -> {
            JSONObject resources = new JSONObject();
            resources.put("PASS_TOKEN", 1);
            resources.put("FAST_HORSE", 1);
            self.put("resources", resources);
            self.put("guardActionPoint", 1);
            self.put("freshness", 95.0D);
            self.put("goodFruit", 80);
            self.put("teamId", "BLUE");
        }, contests, null));

        ActionCommand action = strategy.decide(snapshot);
        JSONArray actions = action.toGameActions(snapshot.getMatchId(), 2002, snapshot.getRound()).getJSONArray("actions");

        assertThat(actions).anySatisfy(item -> {
            JSONObject roleAction = (JSONObject) item;
            assertThat(roleAction.getString("action")).isEqualTo("WINDOW_CARD");
            assertThat(roleAction.getString("contestId")).isEqualTo("C_RESOURCE_2");
            assertThat(roleAction.getString("card")).isEqualTo("QIANG_XING");
        });
    }

    @Test
    void avoidsClaimingSameResourceAfterDrawRetryLimitWouldTrigger() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAt("S07", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S07");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S07", node);
        snapshot.updateInquire(inquireWithEvents(windowDrawEvent(
                "EV_DRAW_1", "RESOURCE", "S07", null, "FAST_HORSE")));
        strategy.decide(snapshot);
        snapshot.updateInquire(inquireWithEvents(windowDrawEvent(
                "EV_DRAW_2", "RESOURCE", "S07", null, "FAST_HORSE")));

        ActionCommand action = strategy.decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_RESOURCE");
    }

    @Test
    void avoidsClaimingResourceAfterResourceWindowAlreadyResolved() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAt("S07", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S07");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S07", node);
        snapshot.updateInquire(inquireWithEvents(
                windowStartEvent("EV_START_1", "C_RESOURCE_1", "RESOURCE", "S07", null, "FAST_HORSE"),
                windowEndEvent("EV_END_1", "C_RESOURCE_1")));

        ActionCommand action = strategy.decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_RESOURCE");
    }

    @Test
    void leavesResourceNodeForUrgentTaskAfterOneResourceDraw() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S03", "S07", "S14"),
                "S03", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S03");
        JSONObject stock = new JSONObject();
        stock.put("PASS_TOKEN", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S03", node);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_URGENT_S07");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("expireRound", 181);
        task.put("score", 20);
        snapshot.getTasks().add(task);
        snapshot.updateInquire(inquireWithEvents(windowDrawEvent(
                "EV_DRAW_RESOURCE_S03", "RESOURCE", "S03", null, "ICE_BOX")));
        snapshot.setRound(90);
        strategy.decide(snapshot);

        ActionCommand action = strategy.decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_RESOURCE");
        assertThat(action.getAction()).isIn("MOVE", "SET_GUARD");
    }

    @Test
    void claimsCurrentTaskBeforeDeliveryClosureMove() {
        GameSnapshot snapshot = snapshotAt("S07", false, false, null);
        snapshot.setRound(170);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_ON_ROUTE_S07");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("expireRound", 220);
        task.put("score", 20);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("TASK_ON_ROUTE_S07");
    }

    @Test
    void avoidsTaskAfterOpponentWinsTaskContest() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAt("S07", false, false, null);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_CONTEST_LOST");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("expireRound", 220);
        task.put("score", 20);
        snapshot.getTasks().add(task);
        snapshot.updateInquire(inquireWithEvents(
                taskContestWinEvent("EV_TASK_WIN_LOST", "C_TASK_1", 1001, "TASK_CONTEST_LOST", "S07")));

        ActionCommand action = strategy.decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_TASK");
    }

    @Test
    void avoidsClaimingSameTaskAfterDrawRetryLimitWouldTrigger() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAt("S07", false, false, null);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_REPEAT_DRAW");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        snapshot.getTasks().add(task);
        snapshot.updateInquire(inquireWithEvents(windowDrawEvent(
                "EV_DRAW_1", "TASK", "S07", "TASK_REPEAT_DRAW", null)));
        strategy.decide(snapshot);
        snapshot.updateInquire(inquireWithEvents(windowDrawEvent(
                "EV_DRAW_2", "TASK", "S07", "TASK_REPEAT_DRAW", null)));

        ActionCommand action = strategy.decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_TASK");
    }

    @Test
    void retriesOpeningKeyTaskAfterOneDrawToPreventOpponentFreeScore() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAt("S03", false, false, null);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_SINGLE_DRAW");
        task.put("nodeId", "S03");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 25);
        snapshot.getTasks().add(task);
        snapshot.updateInquire(inquireWithEvents(windowDrawEvent(
                "EV_DRAW_SINGLE", "TASK", "S03", "TASK_SINGLE_DRAW", null)));

        ActionCommand action = strategy.decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("TASK_SINGLE_DRAW");
    }

    @Test
    void keepsContestingLateTaskAfterOneDrawToDenyOpponentScore() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAt("S13", false, false, null);
        snapshot.setRound(446);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_LATE_DRAW");
        task.put("nodeId", "S13");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 25);
        task.put("expireRound", 520);
        snapshot.getTasks().add(task);
        snapshot.updateInquire(inquireWithEvents(windowDrawEvent(
                "EV_DRAW_LATE", "TASK", "S13", "TASK_LATE_DRAW", null)));
        snapshot.setRound(446);

        ActionCommand action = strategy.decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("TASK_LATE_DRAW");
    }

    @Test
    void l5DoesNotDetourForResourceAfterDrawRetryLimitWouldTrigger() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S01", "S02", 20, "ROAD"),
                edge("S02", "S14", 20, "ROAD"),
                edge("S01", "S07", 18, "ROAD"),
                edge("S07", "S14", 28, "ROAD")),
                "S01", false, false, null);
        JSONObject resourceNode = new JSONObject();
        resourceNode.put("nodeId", "S07");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        resourceNode.put("resourceStock", stock);
        snapshot.getNodes().put("S07", resourceNode);
        snapshot.updateInquire(inquireWithEvents(windowDrawEvent(
                "EV_DRAW_1", "RESOURCE", "S07", null, "FAST_HORSE")));
        strategy.decide(snapshot);
        snapshot.updateInquire(inquireWithEvents(windowDrawEvent(
                "EV_DRAW_2", "RESOURCE", "S07", null, "FAST_HORSE")));

        ActionCommand action = strategy.decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void dispatchesSquadClearAlongsideMainMoveBeforeRush() {
        GameSnapshot snapshot = snapshotAt("S01", false, false, null, self -> self.put("squadAvailable", 3));
        JSONObject obstacle = new JSONObject();
        obstacle.put("nodeId", "S08");
        obstacle.put("hasObstacle", true);
        obstacle.put("x", 6);
        obstacle.put("y", 5);
        snapshot.getNodes().put("S08", obstacle);

        ActionCommand action = new L5Strategy().decide(snapshot);
        JSONArray actions = action.toGameActions(snapshot.getMatchId(), 2002, snapshot.getRound()).getJSONArray("actions");

        assertThat(actions).anySatisfy(item ->
                assertThat(((JSONObject) item).getString("action")).isEqualTo("MOVE"));
        assertThat(actions).anySatisfy(item -> {
            JSONObject roleAction = (JSONObject) item;
            assertThat(roleAction.getString("action")).isEqualTo("SQUAD_CLEAR");
            assertThat(roleAction.getString("targetNodeId")).isEqualTo("S08");
        });
    }

    @Test
    void doesNotDispatchDuplicateSquadClearBeforePreviousOrderLands() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAt("S01", false, false, null, self -> self.put("squadAvailable", 3));
        JSONObject obstacle = new JSONObject();
        obstacle.put("nodeId", "S06");
        obstacle.put("hasObstacle", true);
        snapshot.getNodes().put("S06", obstacle);

        ActionCommand first = strategy.decide(snapshot);
        ActionCommand second = strategy.decide(snapshot);
        JSONArray firstActions = first.toGameActions(snapshot.getMatchId(), 2002, snapshot.getRound()).getJSONArray("actions");
        JSONArray secondActions = second.toGameActions(snapshot.getMatchId(), 2002, snapshot.getRound()).getJSONArray("actions");

        assertThat(firstActions).anySatisfy(item -> {
            JSONObject roleAction = (JSONObject) item;
            assertThat(roleAction.getString("action")).isEqualTo("SQUAD_CLEAR");
            assertThat(roleAction.getString("targetNodeId")).isEqualTo("S06");
        });
        assertThat(secondActions).noneSatisfy(item -> {
            JSONObject roleAction = (JSONObject) item;
            assertThat(roleAction.getString("action")).isEqualTo("SQUAD_CLEAR");
            assertThat(roleAction.getString("targetNodeId")).isEqualTo("S06");
        });
    }

    @Test
    void scoutsS09BeforeHorseTaskWindowInsteadOfRepeatingRemoteClearRace() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S03", "S07", 54, "ROAD"),
                edge("S07", "S09", 46, "ROAD"),
                edge("S09", "S14", 80, "ROAD")),
                "S03", false, false, null, self -> {
                    self.put("squadAvailable", 2);
                    self.put("taskScore", 0);
                });
        snapshot.setRound(125);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S09");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S09", node);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_HORSE_S09");
        task.put("taskTemplateId", "T06");
        task.put("nodeId", "S09");
        task.put("processType", "CLAIM_TASK");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 30);
        task.put("expireRound", 320);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);
        JSONArray actions = action.toGameActions(snapshot.getMatchId(), 2002, snapshot.getRound())
                .getJSONArray("actions");

        assertThat(actions).anySatisfy(item -> {
            JSONObject roleAction = (JSONObject) item;
            assertThat(roleAction.getString("action")).isEqualTo("SQUAD_SCOUT");
            assertThat(roleAction.getString("targetNodeId")).isEqualTo("S09");
        });
    }

    @Test
    void breaksEnemyGuardOnNextHopBeforeMoving() {
        GameSnapshot snapshot = snapshotAt("S07", false, false, null, self -> {
            self.put("goodFruit", 3);
            self.put("badFruit", 2);
            self.put("teamId", "BLUE");
        });
        JSONObject guarded = guardedNode("S10", "RED", 5, "KEY_PASS");
        snapshot.getNodes().put("S10", guarded);

        ActionCommand action = new L5Strategy().decide(snapshot);
        JSONObject roleAction = action.toGameActions(snapshot.getMatchId(), 2002, snapshot.getRound())
                .getJSONArray("actions").getJSONObject(0);

        assertThat(roleAction.getString("action")).isEqualTo("BREAK_GUARD");
        assertThat(roleAction.getString("targetNodeId")).isEqualTo("S10");
        assertThat(roleAction.getIntValue("goodFruit") + roleAction.getIntValue("badFruit")).isGreaterThan(0);
    }

    @Test
    void breaksEnemyGuardOnNextHopEvenWhileMoving() {
        GameSnapshot snapshot = snapshotAt("S09", false, false, "S11", self -> {
            self.put("goodFruit", 3);
            self.put("badFruit", 2);
            self.put("teamId", "BLUE");
        });
        JSONObject guarded = guardedNode("S11", "RED", 5, "PASS");
        snapshot.getNodes().put("S11", guarded);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isIn("BREAK_GUARD", "FORCED_PASS");
        assertThat(action.getTargetNodeId()).isEqualTo("S11");
    }

    @Test
    void setsGuardAtStrategicPassWhenOpponentIsBehind() {
        GameSnapshot snapshot = snapshotWithOpponent("S10", "S07", 120);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S10");
        node.put("nodeType", "KEY_PASS");
        snapshot.getNodes().put("S10", node);

        ActionCommand action = new L5Strategy().decide(snapshot);
        JSONObject roleAction = action.toGameActions(snapshot.getMatchId(), 2002, snapshot.getRound())
                .getJSONArray("actions").getJSONObject(0);

        assertThat(roleAction.getString("action")).isEqualTo("SET_GUARD");
        assertThat(roleAction.getString("targetNodeId")).isEqualTo("S10");
        assertThat(roleAction.getIntValue("extraGoodFruit")).isBetween(0, 2);
    }

    @Test
    void usesDockActionAtBoardProcessNode() {
        GameSnapshot snapshot = snapshotAt("S04", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S04");
        node.put("processType", "BOARD");
        node.put("processRound", 6);
        node.put("canWindow", true);
        snapshot.getNodes().put("S04", node);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("dock");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void retriesProcessWhenServerReportsProcessRequired() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAt("S02", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S02");
        node.put("processType", "TRANSFER");
        node.put("processRound", 4);
        snapshot.getNodes().put("S02", node);

        ActionCommand first = strategy.decide(snapshot);
        snapshot.updateInquire(processRequiredActionResult());
        ActionCommand second = strategy.decide(snapshot);

        assertThat(first.getAction()).isEqualTo("PROCESS");
        assertThat(second.getAction()).isEqualTo("PROCESS");
        assertThat(second.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void reprocessesNodeAfterFreshEntryEvenIfSameNodeWasCompletedEarlier() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S01", "S02", "S04", "S14", "S15"),
                "S02", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S02");
        node.put("processType", "TRANSFER");
        node.put("processRound", 4);
        snapshot.getNodes().put("S02", node);

        JSONObject completed = inquireAt("S02", false, false, null, self -> {
        }, new JSONArray(), null);
        completed.put("round", 20);
        completed.put("events", eventArray(processCompleteEvent("EV_PROCESS_DONE_S02", 2002, "S02", "TRANSFER")));
        snapshot.updateInquire(completed);
        strategy.decide(snapshot);

        JSONObject reentered = inquireAt("S02", false, false, null, self -> {
        }, new JSONArray(), null);
        reentered.put("round", 41);
        reentered.put("events", eventArray(nodeEnterEvent("EV_ENTER_S02_AGAIN", 2002, "S02")));
        snapshot.updateInquire(reentered);
        ActionCommand action = strategy.decide(snapshot);

        assertThat(action.getAction()).isEqualTo("PROCESS");
        assertThat(action.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void waitsAtSharedProcessNodeOutsideOwnRetrySlotToAvoidRoundConflict() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S01", "S02", "S04", "S14", "S15"),
                "S02", false, false, null);
        JSONObject inquire = inquireAt("S02", false, false, null, self -> {
        }, new JSONArray(), "S02");
        inquire.put("round", 43);
        snapshot.updateInquire(inquire);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S02");
        node.put("processType", "TRANSFER");
        node.put("processRound", 4);
        snapshot.getNodes().put("S02", node);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("WAIT");
    }

    @Test
    void retriesPublicProcessAfterRoundConflictOnOwnRetrySlot() {
        GameSnapshot snapshot = snapshotAt("S02", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S02");
        node.put("processType", "TRANSFER");
        node.put("processRound", 4);
        snapshot.getNodes().put("S02", node);
        snapshot.updateInquire(processRoundConflictActionResult(44));

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("PROCESS");
        assertThat(action.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void retriesAfterSilentPublicProcessStartFailureOnOwnRetrySlot() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S01", "S02", "S04", "S14", "S15"),
                "S02", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S02");
        node.put("processType", "TRANSFER");
        node.put("processRound", 4);
        snapshot.getNodes().put("S02", node);
        snapshot.setRound(43);

        ActionCommand first = strategy.decide(snapshot);
        JSONObject nextInquire = inquireAt("S02", false, false, null, self -> {
        }, new JSONArray(), null);
        nextInquire.put("round", 44);
        snapshot.updateInquire(nextInquire);
        ActionCommand second = strategy.decide(snapshot);

        assertThat(first.getAction()).isEqualTo("PROCESS");
        assertThat(second.getAction()).isEqualTo("PROCESS");
        assertThat(second.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void claimsWindowTaskWhenItAppearsAfterDockProcess() {
        L5Strategy strategy = new L5Strategy();
        GameSnapshot snapshot = snapshotAt("S04", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S04");
        node.put("processType", "BOARD");
        node.put("processRound", 6);
        snapshot.getNodes().put("S04", node);
        ActionCommand first = strategy.decide(snapshot);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_DOCK_AFTER_PROCESS");
        task.put("nodeId", "S04");
        task.put("processType", "WIN_DOCK_WINDOW");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        snapshot.getTasks().add(task);

        ActionCommand second = strategy.decide(snapshot);

        assertThat(first.getAction()).isEqualTo("dock");
        assertThat(second.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(second.getTaskId()).isEqualTo("TASK_DOCK_AFTER_PROCESS");
    }

    @Test
    void l5ProcessesCurrentDockBeforeRoutingForScoreTask() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S04", "S07", "S14", "S15"),
                "S04", false, false, null, self -> self.put("taskScore", 20));
        snapshot.setRound(120);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S04");
        node.put("processType", "BOARD");
        node.put("processRound", 6);
        snapshot.getNodes().put("S04", node);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_AFTER_DOCK");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        task.put("expireRound", 260);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("dock");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void l5RoutesToGateFromFarAwayDuringRushInsteadOfChasingResource() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S01", "S07", "S08", "S14", "S15"),
                "S07", false, false, null);
        snapshot.updateStart(startWithEdges("S07", "S09", "S15"));
        snapshot.updateInquire(inquireAt("S07", false, false, null, self -> {
        }, new JSONArray(), null, "RUSH"));
        JSONObject node = new JSONObject();
        node.put("nodeId", "S09");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S09", node);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S08");
    }

    @Test
    void l5StartsDeliveryClosureBeforeRushPhaseAfterNinetyTaskScore() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S04", "S05", 20, "ROAD"),
                edge("S05", "S14", 30, "ROAD"),
                edge("S04", "S07", 12, "ROAD"),
                edge("S07", "S08", 12, "ROAD"),
                edge("S08", "S14", 55, "ROAD"),
                edge("S14", "S15", 10, "ROAD")),
                "S04", false, false, null, self -> self.put("taskScore", 90));
        snapshot.setRound(320);
        JSONObject task = new JSONObject();
        task.put("taskId", "LATE_ATTRACTIVE_TASK");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 30);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S05");
    }

    @Test
    void l5ClosesGateRouteAfterEightyTaskScoreInsteadOfBacktrackingForDockTask() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S12", 20, "ROAD"),
                edge("S12", "S13", 25, "ROAD"),
                edge("S13", "S14", 18, "ROAD"),
                edge("S09", "S05", 48, "WATER"),
                edge("S05", "S04", 44, "WATER")),
                "S09", false, false, null, self -> self.put("taskScore", 80));
        snapshot.setRound(222);
        JSONObject task = new JSONObject();
        task.put("taskId", "MIDGAME_DOCK_TASK");
        task.put("nodeId", "S05");
        task.put("processType", "WIN_DOCK_WINDOW");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        task.put("expireRound", 360);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void l5ClosesAfterSeventyFiveTaskScoreInsteadOfBacktrackingForDockTask() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S12", 20, "ROAD"),
                edge("S12", "S13", 25, "ROAD"),
                edge("S13", "S14", 18, "ROAD"),
                edge("S09", "S05", 48, "WATER"),
                edge("S05", "S04", 44, "WATER")),
                "S09", false, false, null, self -> self.put("taskScore", 75));
        snapshot.setRound(405);
        JSONObject task = new JSONObject();
        task.put("taskId", "LATE_DOCK_TASK");
        task.put("nodeId", "S05");
        task.put("processType", "WIN_DOCK_WINDOW");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 30);
        task.put("expireRound", 600);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void l5HardClosesAtGateAfterRound470EvenWhenLowValueTaskIsOpen() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S14", "S15", 10, "ROAD"),
                edge("S14", "S07", 18, "ROAD")),
                "S14", false, false, null, self -> self.put("taskScore", 20));
        snapshot.setRound(470);
        JSONObject task = new JSONObject();
        task.put("taskId", "LATE_LOW_VALUE_TASK");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        task.put("expireRound", 600);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("VERIFY_GATE");
        assertThat(action.getTargetNodeId()).isEqualTo("S14");
    }

    @Test
    void l5KeepsChasingReachableTaskBeforeTaskScoreMilestone() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S04", "S05", 20, "ROAD"),
                edge("S05", "S14", 30, "ROAD"),
                edge("S04", "S07", 12, "ROAD"),
                edge("S07", "S08", 12, "ROAD"),
                edge("S08", "S14", 55, "ROAD"),
                edge("S14", "S15", 10, "ROAD")),
                "S04", false, false, null, self -> self.put("taskScore", 20));
        snapshot.setRound(320);
        JSONObject task = new JSONObject();
        task.put("taskId", "LATE_ATTRACTIVE_TASK");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 30);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isIn("MOVE", "SET_GUARD");
        if ("MOVE".equals(action.getAction())) {
            assertThat(action.getTargetNodeId()).isEqualTo("S07");
        }
    }

    @Test
    void l5SkipsLowValueIntelWhenUrgentTaskNeedsMilestoneScore() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S03", "S07", "S14"),
                "S03", false, false, null, self -> self.put("taskScore", 20));
        snapshot.setRound(90);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S03");
        JSONObject stock = new JSONObject();
        stock.put("INTEL", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S03", node);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_URGENT_S07");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("expireRound", 181);
        task.put("score", 20);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isIn("MOVE", "SET_GUARD");
        if ("MOVE".equals(action.getAction())) {
            assertThat(action.getTargetNodeId()).isEqualTo("S07");
        }
    }

    @Test
    void l5MovesAlongWaterTaskChainInsteadOfSpendingIntelOnSideTask() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S04", "S05", 44, "WATER"),
                edge("S05", "S09", 48, "WATER"),
                edge("S04", "S07", 54, "BRANCH"),
                edge("S07", "S08", 42, "MOUNTAIN"),
                edge("S07", "S09", 46, "ROAD"),
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S12", 20, "ROAD"),
                edge("S12", "S13", 25, "ROAD"),
                edge("S13", "S14", 18, "ROAD"),
                edge("S14", "S15", 10, "ROAD")),
                "S04", false, false, null, self -> {
                    self.put("taskScore", 30);
                    JSONObject resources = new JSONObject();
                    resources.put("INTEL", 1);
                    self.put("resources", resources);
                });
        snapshot.setRound(130);
        JSONObject sideNode = new JSONObject();
        sideNode.put("nodeId", "S08");
        snapshot.getNodes().put("S08", sideNode);
        JSONObject waterNode = new JSONObject();
        waterNode.put("nodeId", "S09");
        snapshot.getNodes().put("S09", waterNode);
        JSONObject sideTask = new JSONObject();
        sideTask.put("taskId", "TASK_SIDE_S08");
        sideTask.put("taskTemplateId", "T11");
        sideTask.put("nodeId", "S08");
        sideTask.put("processType", "PASS_NODE");
        sideTask.put("routeBucket", "MOUNTAIN");
        sideTask.put("active", true);
        sideTask.put("completed", false);
        sideTask.put("failed", false);
        sideTask.put("score", 30);
        sideTask.put("expireRound", 320);
        snapshot.getTasks().add(sideTask);
        JSONObject waterTask = new JSONObject();
        waterTask.put("taskId", "TASK_WATER_S09");
        waterTask.put("taskTemplateId", "T06");
        waterTask.put("nodeId", "S09");
        waterTask.put("processType", "CLAIM_TASK");
        waterTask.put("routeBucket", "WATER");
        waterTask.put("active", true);
        waterTask.put("completed", false);
        waterTask.put("failed", false);
        waterTask.put("score", 30);
        waterTask.put("expireRound", 320);
        snapshot.getTasks().add(waterTask);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S05");
    }

    @Test
    void l5DetoursFromWaterTransferToS07WhenSecondTaskIsNeeded() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S05", "S09", 48, "WATER"),
                edge("S05", "S07", 46, "BRANCH"),
                edge("S07", "S08", 42, "MOUNTAIN"),
                edge("S08", "S10", 46, "BRANCH"),
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S12", 20, "ROAD"),
                edge("S12", "S13", 25, "ROAD"),
                edge("S13", "S14", 18, "ROAD"),
                edge("S14", "S15", 10, "ROAD")),
                "S05", false, false, null, self -> self.put("taskScore", 30));
        snapshot.updateInquire(inquireWithEvents(processCompleteEvent("P_S05", 2002, "S05", "WATER_TRANSFER")));
        snapshot.setRound(150);
        JSONObject task = new JSONObject();
        task.put("taskId", "T_004");
        task.put("nodeId", "S07");
        task.put("processType", "STATION_PROCESS");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 30);
        task.put("expireRound", 320);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
    }

    @Test
    void l5SkipsLowValueDockResourcesAfterFirstWaterTaskAndKeepsMoving() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S04", "S05", 44, "WATER"),
                edge("S05", "S09", 48, "WATER"),
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S12", 20, "ROAD"),
                edge("S12", "S13", 25, "ROAD"),
                edge("S13", "S14", 18, "ROAD"),
                edge("S14", "S15", 10, "ROAD")),
                "S04", false, false, null, self -> self.put("taskScore", 30));
        snapshot.setRound(88);
        JSONObject currentNode = new JSONObject();
        currentNode.put("nodeId", "S04");
        JSONObject stock = new JSONObject();
        stock.put("INTEL", 1);
        stock.put("BOAT_RIGHT", 1);
        currentNode.put("resourceStock", stock);
        snapshot.getNodes().put("S04", currentNode);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S05");
    }

    @Test
    void l5ClaimsPassTokenBeforeMovingToReachableHorseWindowTask() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S03", "S07", "S14"),
                "S03", false, false, null, self -> self.put("taskScore", 25));
        snapshot.setRound(108);
        JSONObject currentNode = new JSONObject();
        currentNode.put("nodeId", "S03");
        JSONObject stock = new JSONObject();
        stock.put("PASS_TOKEN", 1);
        currentNode.put("resourceStock", stock);
        snapshot.getNodes().put("S03", currentNode);
        JSONObject horseTask = new JSONObject();
        horseTask.put("taskId", "TASK_HORSE_WINDOW_S07");
        horseTask.put("taskTemplateId", "T06");
        horseTask.put("nodeId", "S07");
        horseTask.put("processType", "WIN_HORSE_WINDOW");
        horseTask.put("active", true);
        horseTask.put("completed", false);
        horseTask.put("failed", false);
        horseTask.put("score", 30);
        horseTask.put("expireRound", 320);
        snapshot.getTasks().add(horseTask);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S03");
        assertThat(action.getResourceType()).isEqualTo("PASS_TOKEN");
    }

    @Test
    void l5ChallengesOpeningS03TaskInsteadOfDetouringForIceBox() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(startWithEdges("S03", "S07", "S14"));
        snapshot.updateInquire(inquireAt("S03", false, false, null, self -> {
            self.put("taskScore", 0);
            self.put("teamId", "RED");
        }, new JSONArray(), "S03"));
        snapshot.setRound(99);
        JSONObject currentNode = new JSONObject();
        currentNode.put("nodeId", "S03");
        JSONObject stock = new JSONObject();
        stock.put("ICE_BOX", 1);
        stock.put("PASS_TOKEN", 1);
        currentNode.put("resourceStock", stock);
        snapshot.getNodes().put("S03", currentNode);
        JSONObject openingTask = new JSONObject();
        openingTask.put("taskId", "TASK_OPENING_PASS_S03");
        openingTask.put("taskTemplateId", "T01");
        openingTask.put("nodeId", "S03");
        openingTask.put("processType", "PASS_NODE");
        openingTask.put("active", true);
        openingTask.put("completed", false);
        openingTask.put("failed", false);
        openingTask.put("score", 25);
        openingTask.put("expireRound", 221);
        snapshot.getTasks().add(openingTask);
        JSONObject horseTask = new JSONObject();
        horseTask.put("taskId", "TASK_EARLY_HORSE_S07");
        horseTask.put("taskTemplateId", "T06");
        horseTask.put("nodeId", "S07");
        horseTask.put("processType", "WIN_HORSE_WINDOW");
        horseTask.put("active", true);
        horseTask.put("completed", false);
        horseTask.put("failed", false);
        horseTask.put("score", 30);
        horseTask.put("expireRound", 320);
        snapshot.getTasks().add(horseTask);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("TASK_OPENING_PASS_S03");
    }

    @Test
    void l5ClaimsOpeningS03TaskBeforeS07HorseTaskBecomesVisible() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(startWithEdges("S03", "S07", "S14"));
        snapshot.updateInquire(inquireAt("S03", false, false, null, self -> {
            self.put("taskScore", 0);
            self.put("teamId", "RED");
        }, new JSONArray(), "S03"));
        snapshot.setRound(99);
        JSONObject currentNode = new JSONObject();
        currentNode.put("nodeId", "S03");
        JSONObject stock = new JSONObject();
        stock.put("ICE_BOX", 1);
        stock.put("PASS_TOKEN", 1);
        currentNode.put("resourceStock", stock);
        snapshot.getNodes().put("S03", currentNode);
        JSONObject openingTask = new JSONObject();
        openingTask.put("taskId", "TASK_OPENING_PASS_S03");
        openingTask.put("taskTemplateId", "T01");
        openingTask.put("nodeId", "S03");
        openingTask.put("processType", "PASS_NODE");
        openingTask.put("active", true);
        openingTask.put("completed", false);
        openingTask.put("failed", false);
        openingTask.put("score", 25);
        openingTask.put("expireRound", 221);
        snapshot.getTasks().add(openingTask);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("TASK_OPENING_PASS_S03");
    }

    @Test
    void l5RushesEarlyS09HorseTaskInsteadOfStoppingForPassTokenWhenScoreless() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S03", "S07", "S09", "S14"),
                "S03", false, false, null, self -> self.put("taskScore", 0));
        snapshot.setRound(106);
        JSONObject currentNode = new JSONObject();
        currentNode.put("nodeId", "S03");
        JSONObject stock = new JSONObject();
        stock.put("PASS_TOKEN", 1);
        currentNode.put("resourceStock", stock);
        snapshot.getNodes().put("S03", currentNode);
        JSONObject horseTask = new JSONObject();
        horseTask.put("taskId", "TASK_EARLY_HORSE_S09");
        horseTask.put("taskTemplateId", "T06");
        horseTask.put("nodeId", "S09");
        horseTask.put("processType", "WIN_HORSE_WINDOW");
        horseTask.put("active", true);
        horseTask.put("completed", false);
        horseTask.put("failed", false);
        horseTask.put("score", 30);
        horseTask.put("expireRound", 320);
        snapshot.getTasks().add(horseTask);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
    }

    @Test
    void l5TakesHorseResourceAtS07InsteadOfSettingGuardWhenAheadOfOpponent() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(startWithEdges("S03", "S07", "S09", "S14"));
        snapshot.updateInquire(inquireAt("S07", false, false, null, self -> {
            self.put("taskScore", 0);
            self.put("teamId", "RED");
            self.put("goodFruit", 96);
            self.put("guardActionPoint", 4);
        }, new JSONArray(), "S03"));
        snapshot.setRound(174);
        JSONObject currentNode = new JSONObject();
        currentNode.put("nodeId", "S07");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        currentNode.put("resourceStock", stock);
        snapshot.getNodes().put("S07", currentNode);
        JSONObject horseTask = new JSONObject();
        horseTask.put("taskId", "TASK_HORSE_S07");
        horseTask.put("taskTemplateId", "T06");
        horseTask.put("nodeId", "S07");
        horseTask.put("processType", "CLAIM_TASK");
        horseTask.put("active", true);
        horseTask.put("completed", false);
        horseTask.put("failed", false);
        horseTask.put("score", 30);
        horseTask.put("expireRound", 320);
        snapshot.getTasks().add(horseTask);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
        assertThat(action.getResourceType()).isEqualTo("FAST_HORSE");
    }

    @Test
    void l5KeepsCurrentS07StationTaskAfterHorseTaskInsteadOfRacingAway() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S07", "S09", "S11", "S14"),
                "S07", false, false, null, self -> self.put("taskScore", 30));
        snapshot.setRound(184);
        JSONObject stationTask = new JSONObject();
        stationTask.put("taskId", "TASK_OLD_STATION_S07");
        stationTask.put("taskTemplateId", "T02");
        stationTask.put("nodeId", "S07");
        stationTask.put("processType", "STATION_PROCESS");
        stationTask.put("active", true);
        stationTask.put("completed", false);
        stationTask.put("failed", false);
        stationTask.put("score", 25);
        stationTask.put("expireRound", 221);
        snapshot.getTasks().add(stationTask);
        JSONObject passTask = new JSONObject();
        passTask.put("taskId", "TASK_MAINLINE_S11");
        passTask.put("taskTemplateId", "T01");
        passTask.put("nodeId", "S11");
        passTask.put("processType", "PASS_NODE");
        passTask.put("active", true);
        passTask.put("completed", false);
        passTask.put("failed", false);
        passTask.put("score", 25);
        passTask.put("expireRound", 420);
        snapshot.getTasks().add(passTask);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("TASK_OLD_STATION_S07");
    }

    @Test
    void l5KeepsCurrentS07StationTaskBeforeExpectedS11Refresh() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S07", "S09", "S11", "S14"),
                "S07", false, false, null, self -> self.put("taskScore", 30));
        snapshot.setRound(184);
        JSONObject stationTask = new JSONObject();
        stationTask.put("taskId", "TASK_VISIBLE_OLD_STATION_S07");
        stationTask.put("taskTemplateId", "T02");
        stationTask.put("nodeId", "S07");
        stationTask.put("processType", "STATION_PROCESS");
        stationTask.put("active", true);
        stationTask.put("completed", false);
        stationTask.put("failed", false);
        stationTask.put("score", 25);
        stationTask.put("expireRound", 221);
        snapshot.getTasks().add(stationTask);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("TASK_VISIBLE_OLD_STATION_S07");
    }

    @Test
    void l5ClaimsOfficialPermitBeforeMovingToReachableTaskContest() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S09", "S11", "S14"),
                "S09", false, false, null, self -> self.put("taskScore", 55));
        snapshot.setRound(255);
        JSONObject currentNode = new JSONObject();
        currentNode.put("nodeId", "S09");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        stock.put("OFFICIAL_PERMIT", 1);
        currentNode.put("resourceStock", stock);
        snapshot.getNodes().put("S09", currentNode);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_S11_WINDOW");
        task.put("taskTemplateId", "T01");
        task.put("nodeId", "S11");
        task.put("processType", "PASS_NODE");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 25);
        task.put("expireRound", 420);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
        assertThat(action.getResourceType()).isEqualTo("OFFICIAL_PERMIT");
    }

    @Test
    void l5MovesToReachableTaskAfterHoldingWindowPermitInsteadOfClaimingExtraSpeedResource() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S09", "S10", "S11", "S14"),
                "S09", false, false, null, self -> {
                    self.put("taskScore", 55);
                    JSONObject resources = new JSONObject();
                    resources.put("OFFICIAL_PERMIT", 1);
                    self.put("resources", resources);
                });
        snapshot.setRound(256);
        JSONObject currentNode = new JSONObject();
        currentNode.put("nodeId", "S09");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        currentNode.put("resourceStock", stock);
        snapshot.getNodes().put("S09", currentNode);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_S11_WINDOW");
        task.put("taskTemplateId", "T01");
        task.put("nodeId", "S11");
        task.put("processType", "PASS_NODE");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 25);
        task.put("expireRound", 420);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void l5TurnsToSafeDockTaskWhenOpponentIsCloserToMainlineTask() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S12", 20, "ROAD"),
                edge("S12", "S13", 25, "ROAD"),
                edge("S13", "S14", 18, "ROAD"),
                edge("S05", "S09", 48, "WATER")),
                "S09", false, false, null, self -> {
                    self.put("taskScore", 30);
                    JSONObject resources = new JSONObject();
                    resources.put("OFFICIAL_PERMIT", 1);
                    self.put("resources", resources);
                });
        snapshot.updateInquire(inquireAt("S09", false, false, null, self -> {
            self.put("taskScore", 30);
            JSONObject resources = new JSONObject();
            resources.put("OFFICIAL_PERMIT", 1);
            self.put("resources", resources);
        }, new JSONArray(), "S10"));
        snapshot.setRound(260);
        JSONObject dockTask = new JSONObject();
        dockTask.put("taskId", "TASK_SAFE_DOCK");
        dockTask.put("taskTemplateId", "T08");
        dockTask.put("nodeId", "S05");
        dockTask.put("processType", "CLAIM_TASK");
        dockTask.put("active", true);
        dockTask.put("completed", false);
        dockTask.put("failed", false);
        dockTask.put("score", 30);
        dockTask.put("expireRound", 420);
        snapshot.getTasks().add(dockTask);
        JSONObject passTask = new JSONObject();
        passTask.put("taskId", "TASK_MAINLINE_PASS");
        passTask.put("taskTemplateId", "T01");
        passTask.put("nodeId", "S11");
        passTask.put("processType", "PASS_NODE");
        passTask.put("active", true);
        passTask.put("completed", false);
        passTask.put("failed", false);
        passTask.put("score", 25);
        passTask.put("expireRound", 420);
        snapshot.getTasks().add(passTask);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S05");
    }

    @Test
    void l5ClaimsFastHorseBeforeSafeDockDetourInsteadOfPermit() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S12", 20, "ROAD"),
                edge("S12", "S13", 25, "ROAD"),
                edge("S13", "S14", 18, "ROAD"),
                edge("S05", "S09", 48, "WATER")),
                "S09", false, false, null, self -> self.put("taskScore", 30));
        snapshot.updateInquire(inquireAt("S09", false, false, null,
                self -> self.put("taskScore", 30), new JSONArray(), null));
        snapshot.setRound(254);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S09");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        stock.put("OFFICIAL_PERMIT", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S09", node);
        JSONObject dockTask = new JSONObject();
        dockTask.put("taskId", "TASK_SAFE_DOCK");
        dockTask.put("taskTemplateId", "T08");
        dockTask.put("nodeId", "S05");
        dockTask.put("processType", "CLAIM_TASK");
        dockTask.put("active", true);
        dockTask.put("completed", false);
        dockTask.put("failed", false);
        dockTask.put("score", 30);
        dockTask.put("expireRound", 420);
        snapshot.getTasks().add(dockTask);
        JSONObject passTask = new JSONObject();
        passTask.put("taskId", "TASK_MAINLINE_PASS");
        passTask.put("taskTemplateId", "T01");
        passTask.put("nodeId", "S11");
        passTask.put("processType", "PASS_NODE");
        passTask.put("active", true);
        passTask.put("completed", false);
        passTask.put("failed", false);
        passTask.put("score", 25);
        passTask.put("expireRound", 420);
        snapshot.getTasks().add(passTask);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
        assertThat(action.getResourceType()).isEqualTo("FAST_HORSE");
    }

    @Test
    void l5UsesSpeedAdvantageToRaceMainlineTaskInsteadOfDockDetour() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S12", 20, "ROAD"),
                edge("S12", "S13", 25, "ROAD"),
                edge("S13", "S14", 18, "ROAD"),
                edge("S05", "S09", 48, "WATER")),
                "S09", false, false, null, self -> {
                    self.put("taskScore", 30);
                    JSONArray buffs = new JSONArray();
                    JSONObject buff = new JSONObject();
                    buff.put("type", "FAST_HORSE");
                    buffs.add(buff);
                    self.put("buffs", buffs);
                });
        snapshot.updateInquire(inquireAt("S09", false, false, null, self -> {
            self.put("taskScore", 30);
            JSONArray buffs = new JSONArray();
            JSONObject buff = new JSONObject();
            buff.put("type", "FAST_HORSE");
            buffs.add(buff);
            self.put("buffs", buffs);
        }, new JSONArray(), "S10"));
        snapshot.setRound(256);
        JSONObject currentNode = new JSONObject();
        currentNode.put("nodeId", "S09");
        JSONObject stock = new JSONObject();
        stock.put("OFFICIAL_PERMIT", 1);
        currentNode.put("resourceStock", stock);
        snapshot.getNodes().put("S09", currentNode);
        JSONObject dockTask = new JSONObject();
        dockTask.put("taskId", "TASK_SAFE_DOCK");
        dockTask.put("taskTemplateId", "T08");
        dockTask.put("nodeId", "S05");
        dockTask.put("processType", "CLAIM_TASK");
        dockTask.put("active", true);
        dockTask.put("completed", false);
        dockTask.put("failed", false);
        dockTask.put("score", 30);
        dockTask.put("expireRound", 420);
        snapshot.getTasks().add(dockTask);
        JSONObject passTask = new JSONObject();
        passTask.put("taskId", "TASK_MAINLINE_PASS");
        passTask.put("taskTemplateId", "T01");
        passTask.put("nodeId", "S11");
        passTask.put("processType", "PASS_NODE");
        passTask.put("active", true);
        passTask.put("completed", false);
        passTask.put("failed", false);
        passTask.put("score", 25);
        passTask.put("expireRound", 420);
        snapshot.getTasks().add(passTask);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void l5DoesNotBacktrackFromS10ToS09ForLateTaskBelowMilestone() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S12", 20, "ROAD"),
                edge("S12", "S13", 25, "ROAD"),
                edge("S13", "S14", 18, "ROAD")),
                "S10", false, false, null, self -> self.put("taskScore", 30));
        snapshot.setRound(300);
        JSONObject lateBackTask = new JSONObject();
        lateBackTask.put("taskId", "TASK_LATE_BACK_S09");
        lateBackTask.put("taskTemplateId", "T02");
        lateBackTask.put("nodeId", "S09");
        lateBackTask.put("processType", "STATION_PROCESS");
        lateBackTask.put("active", true);
        lateBackTask.put("completed", false);
        lateBackTask.put("failed", false);
        lateBackTask.put("score", 25);
        lateBackTask.put("expireRound", 520);
        snapshot.getTasks().add(lateBackTask);
        JSONObject passTask = new JSONObject();
        passTask.put("taskId", "TASK_MAINLINE_S11");
        passTask.put("taskTemplateId", "T01");
        passTask.put("nodeId", "S11");
        passTask.put("processType", "PASS_NODE");
        passTask.put("active", true);
        passTask.put("completed", false);
        passTask.put("failed", false);
        passTask.put("score", 25);
        passTask.put("expireRound", 420);
        snapshot.getTasks().add(passTask);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S11");
    }

    @Test
    void l5ClosesToGateAfterStrongTaskScoreInsteadOfChasingLastFivePoints() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S05", "S07", 46, "BRANCH"),
                edge("S05", "S09", 48, "WATER"),
                edge("S07", "S09", 46, "ROAD"),
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S12", 20, "ROAD"),
                edge("S12", "S13", 25, "ROAD"),
                edge("S13", "S14", 18, "ROAD"),
                edge("S14", "S15", 10, "ROAD")),
                "S05", false, false, null, self -> self.put("taskScore", 85));
        snapshot.setRound(318);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_LAST_FIVE");
        task.put("taskTemplateId", "T02");
        task.put("nodeId", "S07");
        task.put("processType", "STATION_PROCESS");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 25);
        task.put("expireRound", 480);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
    }

    @Test
    void l5KeepsHorseResourceForReachableHorseTaskInsteadOfUsingItAsSpeedBuff() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S03", "S04", "S14", "S15"),
                "S03", false, false, null, self -> {
                    self.put("taskScore", 20);
                    JSONObject resources = new JSONObject();
                    resources.put("FAST_HORSE", 1);
                    self.put("resources", resources);
                });
        snapshot.setRound(100);
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_HORSE_NEXT_NODE");
        task.put("taskTemplateId", "T06");
        task.put("nodeId", "S04");
        task.put("processType", "WIN_HORSE_WINDOW");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 30);
        task.put("expireRound", 320);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void l5UsesShortestGateHopFromS09DuringLateClosure() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S12", 20, "ROAD"),
                edge("S12", "S13", 25, "ROAD"),
                edge("S13", "S14", 18, "ROAD"),
                edge("S09", "S11", 72, "BRANCH")),
                "S09", false, false, null);
        snapshot.setRound(430);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void skipsS09HorseWhenS11TaskRaceWouldBeLostByResourceStop() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S14", 60, "ROAD")),
                "S09", false, false, null, self -> self.put("taskScore", 30));
        snapshot.updateInquire(inquireAt("S09", false, false, null, self -> self.put("taskScore", 30),
                new JSONArray(), "S10"));
        JSONObject node = new JSONObject();
        node.put("nodeId", "S09");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S09", node);
        JSONObject task = new JSONObject();
        task.put("taskId", "T_006");
        task.put("taskTemplateId", "T01");
        task.put("nodeId", "S11");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 25);
        task.put("expireRound", 420);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void l5ClaimsCurrentNodeTaskAfterEarlyWindowPhaseBeforeClosing() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S07", "S09", 46, "ROAD"),
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S14", 60, "ROAD")),
                "S07", false, false, null, self -> self.put("taskScore", 60));
        snapshot.setRound(205);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S07");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S07", node);
        JSONObject task = new JSONObject();
        task.put("taskId", "LATE_NODE_TASK");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("LATE_NODE_TASK");
    }

    @Test
    void usesRushProtectWhenFreshnessIsRiskyAndSpeedIsTooCostly() {
        GameSnapshot snapshot = snapshotAt("S12", false, false, null, self -> {
            self.put("freshness", 72.0D);
            self.put("goodFruit", 1);
            self.put("rushTacticUsedCount", 0);
        });
        snapshot.setRound(410);
        snapshot.updateInquire(inquireAt("S12", false, false, null, self -> {
            self.put("freshness", 72.0D);
            self.put("goodFruit", 1);
            self.put("rushTacticUsedCount", 0);
        }, new JSONArray(), null, "RUSH"));

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("RUSH_PROTECT");
    }

    @Test
    void l5UsesRushProtectDuringClosureWhenFiftyTaskScoreNeedsFreshness() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S13", "S14", "S15"),
                "S13", false, false, null, self -> {
                    self.put("taskScore", 50);
                    self.put("freshness", 75.0D);
                    self.put("goodFruit", 96);
                    self.put("rushTacticUsedCount", 0);
                });
        snapshot.setRound(410);
        snapshot.updateInquire(inquireAt("S13", false, false, null, self -> {
            self.put("taskScore", 50);
            self.put("freshness", 75.0D);
            self.put("goodFruit", 96);
            self.put("rushTacticUsedCount", 0);
        }, new JSONArray(), null, "RUSH"));

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("RUSH_PROTECT");
    }

    @Test
    void usesRushSpeedBeforeClosureMoveWhenHighTaskScoreStillNeedsGate() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S09", "S10", "S11", "S12", "S13", "S14", "S15"),
                "S09", false, false, null, self -> {
                    self.put("taskScore", 85);
                    self.put("freshness", 72.0D);
                    self.put("goodFruit", 90);
                    self.put("rushTacticUsedCount", 0);
                });
        snapshot.setRound(430);
        snapshot.updateInquire(inquireAt("S09", false, false, null, self -> {
            self.put("taskScore", 85);
            self.put("freshness", 72.0D);
            self.put("goodFruit", 90);
            self.put("rushTacticUsedCount", 0);
        }, new JSONArray(), null, "RUSH"));

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("RUSH_SPEED");
    }

    @Test
    void doesNotUseRushTacticBeforeServerRushPhaseEvenAfterConfiguredRound() {
        GameSnapshot snapshot = snapshotAt("S12", false, false, null, self -> {
            self.put("freshness", 72.0D);
            self.put("goodFruit", 1);
            self.put("rushTacticUsedCount", 0);
        });
        snapshot.setRound(410);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isNotIn("RUSH_PROTECT", "RUSH_SPEED");
    }

    @Test
    void closesDeliveryLoopBeforeRushPhaseAfterNinetyTaskScoreEvenWhenNormalTaskIsOpen() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S01", "S02", 20, "ROAD"),
                edge("S02", "S14", 20, "ROAD"),
                edge("S01", "S07", 18, "ROAD"),
                edge("S07", "S14", 45, "ROAD")),
                "S01", false, false, null, self -> self.put("taskScore", 90));
        snapshot.setRound(410);
        JSONObject task = new JSONObject();
        task.put("taskId", "LATE_NORMAL_TASK");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void l5ClaimsCurrentTaskAfterOldClosureRoundUntilNinetyTaskScoreTarget() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S09", "S10", 40, "ROAD"),
                edge("S10", "S13", 40, "ROAD"),
                edge("S13", "S14", 20, "ROAD")),
                "S09", false, false, null, self -> self.put("taskScore", 55));
        snapshot.setRound(260);
        JSONObject task = new JSONObject();
        task.put("taskId", "FORWARD_MIXED_SCORE_TASK");
        task.put("nodeId", "S09");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 35);
        task.put("expireRound", 430);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("FORWARD_MIXED_SCORE_TASK");
    }

    @Test
    void l5ChoosesLowerTravelCostPathEvenWhenItHasMoreHops() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S01", "S02", 90, "ROAD"),
                edge("S02", "S14", 90, "ROAD"),
                edge("S01", "S03", 10, "ROAD"),
                edge("S03", "S04", 10, "ROAD"),
                edge("S04", "S14", 10, "ROAD")),
                "S01", false, false, null);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S03");
    }

    @Test
    void l5RouteWeightsMatchCurrentServerBalance() {
        L5StrategyConfig config = L5StrategyConfig.defaults();

        assertThat(config.routeTypeCostPercent)
                .containsEntry("ROAD", 138)
                .containsEntry("BRANCH", 155)
                .containsEntry("WATER", 125)
                .containsEntry("MOUNTAIN", 178);
    }

    @Test
    void l5CanTakeMountainShortcutWhenCurrentServerBalanceMakesItFaster() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S01", "S02", 20, "ROAD"),
                edge("S02", "S14", 20, "ROAD"),
                edge("S01", "S14", 30, "MOUNTAIN")),
                "S01", false, false, null);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S14");
    }

    @Test
    void l5DetoursForNearbyHighValueSpeedResourceBeforeGate() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S01", "S02", 20, "ROAD"),
                edge("S02", "S14", 20, "ROAD"),
                edge("S01", "S07", 18, "ROAD"),
                edge("S07", "S14", 28, "ROAD")),
                "S01", false, false, null);
        JSONObject resourceNode = new JSONObject();
        resourceNode.put("nodeId", "S07");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        resourceNode.put("resourceStock", stock);
        snapshot.getNodes().put("S07", resourceNode);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
    }

    @Test
    void l5IgnoresExpiringLowValueTaskWhenGateRouteIsBetter() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S01", "S02", 20, "ROAD"),
                edge("S02", "S14", 20, "ROAD"),
                edge("S01", "S09", 30, "ROAD"),
                edge("S09", "S14", 45, "ROAD")),
                "S01", false, false, null);
        JSONObject task = new JSONObject();
        task.put("taskId", "LOW_TASK");
        task.put("nodeId", "S09");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 5);
        task.put("expireRound", 8);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void l5AvoidsLateBacktrackingTaskBeforeGateClosure() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S12", 20, "ROAD"),
                edge("S12", "S13", 25, "ROAD"),
                edge("S13", "S14", 18, "ROAD"),
                edge("S14", "S15", 10, "ROAD")),
                "S12", false, false, null, self -> self.put("taskScore", 20));
        snapshot.setRound(374);
        JSONObject task = new JSONObject();
        task.put("taskId", "T_006");
        task.put("nodeId", "S10");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        task.put("expireRound", 520);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S13");
    }

    @Test
    void l5VerifiesGateInsteadOfWaitingForUnreachableBacktrackTask() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithWeightedEdges(
                edge("S10", "S11", 36, "ROAD"),
                edge("S11", "S12", 20, "ROAD"),
                edge("S12", "S13", 25, "ROAD"),
                edge("S13", "S14", 18, "ROAD"),
                edge("S14", "S15", 10, "ROAD")),
                "S14", false, false, null, self -> self.put("taskScore", 20));
        snapshot.setRound(443);
        JSONObject task = new JSONObject();
        task.put("taskId", "T_006");
        task.put("nodeId", "S10");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        task.put("expireRound", 520);
        snapshot.getTasks().add(task);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("VERIFY_GATE");
        assertThat(action.getTargetNodeId()).isEqualTo("S14");
    }

    @Test
    void l5PrioritizesGateOverResourceWhenClosingDeliveryLoopInRush() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S01", "S07", "S10", "S13", "S14", "S15"),
                "S13", false, false, null);
        snapshot.setRound(500);
        snapshot.updateInquire(inquireAt("S13", false, false, null, self -> {
        }, new JSONArray(), null, "RUSH"));
        JSONObject node = new JSONObject();
        node.put("nodeId", "S13");
        JSONObject stock = new JSONObject();
        stock.put("INTEL", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S13", node);

        ActionCommand action = new L5Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S14");
    }

    @Test
    void l5MovesFromVerifiedGateToTerminalAndDelivers() {
        GameSnapshot atGate = snapshotAtWithStart(startWithEdges("S01", "S07", "S10", "S13", "S14", "S15"),
                "S14", true, false, null);
        ActionCommand moveToTerminal = new L5Strategy().decide(atGate);

        assertThat(moveToTerminal.getAction()).isEqualTo("MOVE");
        assertThat(moveToTerminal.getTargetNodeId()).isEqualTo("S15");

        GameSnapshot atTerminal = snapshotAt("S15", true, false, null);
        ActionCommand deliver = new L5Strategy().decide(atTerminal);

        assertThat(deliver.getAction()).isEqualTo("DELIVER");
    }

    private GameSnapshot snapshotAt(String currentNodeId, boolean verified, boolean delivered, String nextNodeId) {
        return snapshotAt(currentNodeId, verified, delivered, nextNodeId, self -> {
        });
    }

    private GameSnapshot snapshotAt(String currentNodeId, boolean verified, boolean delivered, String nextNodeId,
                                    Consumer<JSONObject> selfCustomizer) {
        return snapshotAtWithStart(startWithEdges("S01", "S07", "S10", "S14", "S15"),
                currentNodeId, verified, delivered, nextNodeId, selfCustomizer);
    }

    private GameSnapshot snapshotAtWithStart(JSONObject start, String currentNodeId, boolean verified,
                                             boolean delivered, String nextNodeId) {
        return snapshotAtWithStart(start, currentNodeId, verified, delivered, nextNodeId, self -> {
        });
    }

    private GameSnapshot snapshotAtWithStart(JSONObject start, String currentNodeId, boolean verified,
                                             boolean delivered, String nextNodeId,
                                             Consumer<JSONObject> selfCustomizer) {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(start);
        snapshot.updateInquire(inquireAt(currentNodeId, verified, delivered, nextNodeId,
                selfCustomizer, new JSONArray(), null));
        return snapshot;
    }

    private GameSnapshot snapshotWithOpponent(String currentNodeId, String opponentNodeId, int round) {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(startWithEdges("S01", "S07", "S10", "S14", "S15"));
        snapshot.updateInquire(inquireAt(currentNodeId, false, false, null, self -> {
            self.put("teamId", "BLUE");
            self.put("goodFruit", 6);
        }, new JSONArray(), opponentNodeId));
        snapshot.setRound(round);
        return snapshot;
    }

    private JSONObject inquireAt(String currentNodeId, boolean verified, boolean delivered, String nextNodeId,
                                 Consumer<JSONObject> selfCustomizer, JSONArray contests, String opponentNodeId) {
        return inquireAt(currentNodeId, verified, delivered, nextNodeId, selfCustomizer, contests, opponentNodeId,
                "NORMAL");
    }

    private JSONObject inquireAt(String currentNodeId, boolean verified, boolean delivered, String nextNodeId,
                                 Consumer<JSONObject> selfCustomizer, JSONArray contests, String opponentNodeId,
                                 String phase) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match_001");
        inquire.put("round", 7);
        inquire.put("phase", phase);
        JSONArray players = new JSONArray();
        JSONObject self = new JSONObject();
        self.put("playerId", 2002);
        self.put("currentNodeId", currentNodeId);
        self.put("nextNodeId", nextNodeId);
        self.put("verified", verified);
        self.put("delivered", delivered);
        self.put("freshness", 100.0D);
        self.put("goodFruit", 100);
        self.put("badFruit", 0);
        self.put("breakOrderReady", false);
        self.put("rushTacticUsedCount", 0);
        self.put("state", nextNodeId == null ? "IDLE" : "MOVING");
        self.put("resources", new JSONObject());
        self.put("buffs", new JSONArray());
        self.put("teamId", "BLUE");
        self.put("squadAvailable", 0);
        self.put("guardActionPoint", 0);
        selfCustomizer.accept(self);
        players.add(self);
        if (opponentNodeId != null) {
            JSONObject opponent = new JSONObject();
            opponent.put("playerId", 1001);
            opponent.put("currentNodeId", opponentNodeId);
            opponent.put("verified", false);
            opponent.put("delivered", false);
            opponent.put("freshness", 100.0D);
            opponent.put("goodFruit", 100);
            opponent.put("badFruit", 0);
            opponent.put("teamId", "RED");
            opponent.put("state", "IDLE");
            opponent.put("resources", new JSONObject());
            opponent.put("buffs", new JSONArray());
            players.add(opponent);
        }
        inquire.put("players", players);
        inquire.put("nodes", new JSONArray());
        inquire.put("tasks", new JSONArray());
        inquire.put("contests", contests);
        return inquire;
    }

    private JSONObject inquireWithEvents(JSONObject... events) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match_001");
        inquire.put("round", 7);
        inquire.put("events", eventArray(events));
        return inquire;
    }

    private JSONArray eventArray(JSONObject... events) {
        JSONArray eventArray = new JSONArray();
        for (JSONObject event : events) {
            eventArray.add(event);
        }
        return eventArray;
    }

    private JSONObject processRequiredActionResult() {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match_001");
        inquire.put("round", 8);
        JSONArray results = new JSONArray();
        JSONObject result = new JSONObject();
        result.put("playerId", 2002);
        result.put("result", "ACTION_REJECTED");
        result.put("errorCode", "PROCESS_REQUIRED");
        results.add(result);
        inquire.put("actionResults", results);
        return inquire;
    }

    private JSONObject processRoundConflictActionResult(int round) {
        JSONObject inquire = new JSONObject();
        inquire.put("matchId", "match_001");
        inquire.put("round", round);
        JSONArray results = new JSONArray();
        JSONObject result = new JSONObject();
        result.put("playerId", 2002);
        result.put("result", "ACTION_REJECTED");
        result.put("errorCode", "OBJECT_BUSY");
        result.put("objectKey", "PROCESS:S02:TRANSFER");
        result.put("ownerProcessType", "ROUND_CONFLICT");
        results.add(result);
        inquire.put("actionResults", results);
        return inquire;
    }

    private JSONObject processCompleteEvent(String eventId, int playerId, String targetNodeId, String processType) {
        JSONObject event = new JSONObject();
        event.put("eventId", eventId);
        event.put("type", "PROCESS_COMPLETE");
        JSONObject payload = new JSONObject();
        payload.put("playerId", playerId);
        payload.put("targetNodeId", targetNodeId);
        payload.put("processType", processType);
        event.put("payload", payload);
        return event;
    }

    private JSONObject nodeEnterEvent(String eventId, int playerId, String nodeId) {
        JSONObject event = new JSONObject();
        event.put("eventId", eventId);
        event.put("type", "NODE_ENTER");
        JSONObject payload = new JSONObject();
        payload.put("playerId", playerId);
        payload.put("nodeId", nodeId);
        event.put("payload", payload);
        return event;
    }

    private JSONObject windowDrawEvent(String eventId, String contestType, String targetNodeId,
                                       String taskId, String resourceType) {
        JSONObject event = new JSONObject();
        event.put("eventId", eventId);
        event.put("type", "WINDOW_CONTEST_DRAW");
        JSONObject payload = new JSONObject();
        payload.put("contestType", contestType);
        payload.put("targetNodeId", targetNodeId);
        if (taskId != null) {
            payload.put("taskId", taskId);
        }
        if (resourceType != null) {
            payload.put("resourceType", resourceType);
        }
        event.put("payload", payload);
        return event;
    }

    private JSONObject windowStartEvent(String eventId, String contestId, String contestType, String targetNodeId,
                                        String taskId, String resourceType) {
        JSONObject event = new JSONObject();
        event.put("eventId", eventId);
        event.put("type", "WINDOW_CONTEST_START");
        JSONObject payload = new JSONObject();
        payload.put("contestId", contestId);
        payload.put("contestType", contestType);
        payload.put("targetNodeId", targetNodeId);
        if (taskId != null) {
            payload.put("taskId", taskId);
        }
        if (resourceType != null) {
            payload.put("resourceType", resourceType);
        }
        event.put("payload", payload);
        return event;
    }

    private JSONObject windowEndEvent(String eventId, String contestId) {
        JSONObject event = new JSONObject();
        event.put("eventId", eventId);
        event.put("type", "WINDOW_CONTEST_END");
        JSONObject payload = new JSONObject();
        payload.put("contestId", contestId);
        event.put("payload", payload);
        return event;
    }

    private JSONObject taskContestWinEvent(String eventId, String contestId, int playerId,
                                           String taskId, String targetNodeId) {
        JSONObject event = new JSONObject();
        event.put("eventId", eventId);
        event.put("type", "TASK_CONTEST_WIN");
        JSONObject payload = new JSONObject();
        payload.put("contestId", contestId);
        payload.put("playerId", playerId);
        payload.put("taskId", taskId);
        payload.put("targetNodeId", targetNodeId);
        event.put("payload", payload);
        return event;
    }

    private JSONObject activeContest(String contestId, String contestType, String targetNodeId) {
        JSONObject contest = new JSONObject();
        contest.put("contestId", contestId);
        contest.put("contestType", contestType);
        contest.put("targetNodeId", targetNodeId);
        contest.put("redPlayerId", 1001);
        contest.put("bluePlayerId", 2002);
        contest.put("roundIndex", 1);
        contest.put("totalRounds", 3);
        contest.put("redPoint", 0);
        contest.put("bluePoint", 0);
        contest.put("deadlineRound", 7);
        return contest;
    }

    private String decidedWindowCard(L5Strategy strategy, String teamId) {
        GameSnapshot snapshot = snapshotAt("S07", false, false, null, self -> {
            JSONObject resources = new JSONObject();
            resources.put("PASS_TOKEN", 1);
            self.put("resources", resources);
            self.put("guardActionPoint", 1);
            self.put("freshness", 70.0D);
            self.put("goodFruit", 0);
            self.put("teamId", teamId);
        });
        JSONArray contests = new JSONArray();
        JSONObject contest = activeContest("C_RESOURCE_TEAM_NEUTRAL_" + teamId, "RESOURCE", "S07");
        contest.put("resourceType", "ICE_BOX");
        contests.add(contest);
        snapshot.updateInquire(inquireAt("S07", false, false, null, self -> {
            JSONObject resources = new JSONObject();
            resources.put("PASS_TOKEN", 1);
            self.put("resources", resources);
            self.put("guardActionPoint", 1);
            self.put("freshness", 70.0D);
            self.put("goodFruit", 0);
            self.put("teamId", teamId);
        }, contests, null));

        ActionCommand action = strategy.decide(snapshot);
        JSONArray actions = action.toGameActions(snapshot.getMatchId(), 2002, snapshot.getRound()).getJSONArray("actions");
        return actions.stream()
                .map(JSONObject.class::cast)
                .filter(item -> "WINDOW_CARD".equals(item.getString("action")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing WINDOW_CARD"))
                .getString("card");
    }

    private JSONObject guardedNode(String nodeId, String ownerTeamId, int defense, String nodeType) {
        JSONObject node = new JSONObject();
        node.put("nodeId", nodeId);
        node.put("nodeType", nodeType);
        JSONObject guard = new JSONObject();
        guard.put("ownerTeamId", ownerTeamId);
        guard.put("defense", defense);
        guard.put("maxDefense", 7);
        node.put("guard", guard);
        return node;
    }

    private JSONObject startWithEdges(String... nodes) {
        JSONObject start = new JSONObject();
        start.put("matchId", "match_001");
        JSONArray edges = new JSONArray();
        for (int i = 0; i < nodes.length - 1; i++) {
            JSONObject edge = new JSONObject();
            edge.put("edgeId", nodes[i] + "_" + nodes[i + 1]);
            edge.put("fromNode", nodes[i]);
            edge.put("toNode", nodes[i + 1]);
            edge.put("bidirectional", true);
            edges.add(edge);
        }
        start.put("edges", edges);
        return start;
    }

    private JSONObject startWithWeightedEdges(JSONObject... weightedEdges) {
        JSONObject start = new JSONObject();
        start.put("matchId", "match_001");
        JSONArray edges = new JSONArray();
        for (JSONObject weightedEdge : weightedEdges) {
            edges.add(weightedEdge);
        }
        start.put("edges", edges);
        return start;
    }

    private JSONObject edge(String from, String to, int distance, String routeType) {
        JSONObject edge = new JSONObject();
        edge.put("edgeId", from + "_" + to);
        edge.put("fromNode", from);
        edge.put("toNode", to);
        edge.put("distance", distance);
        edge.put("routeType", routeType);
        edge.put("bidirectional", true);
        return edge;
    }
}
