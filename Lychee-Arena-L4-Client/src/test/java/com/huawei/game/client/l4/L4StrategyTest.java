package com.huawei.game.client.l4;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l4.model.ActionCommand;
import com.huawei.game.client.l4.model.GameSnapshot;
import com.huawei.game.client.l4.strategy.L4Strategy;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

class L4StrategyTest {
    @Test
    void claimsUsefulResourceAtCurrentNodeBeforeMoving() {
        GameSnapshot snapshot = snapshotAt("S07", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S07");
        JSONObject stock = new JSONObject();
        stock.put("FAST_HORSE", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S07", node);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
        assertThat(action.getResourceType()).isEqualTo("FAST_HORSE");
    }

    @Test
    void skipsResourceAtCurrentNodeWhenOpponentIsAlreadyProcessingThere() {
        GameSnapshot snapshot = snapshotWithBusyOpponentAtSameNode("S03");
        JSONObject node = new JSONObject();
        node.put("nodeId", "S03");
        JSONObject stock = new JSONObject();
        stock.put("PASS_TOKEN", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S03", node);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_RESOURCE");
    }

    @Test
    void claimsResourceAtCurrentNodeWhenOpponentIsStandingThereToForceContest() {
        GameSnapshot snapshot = snapshotWithOpponentAtSameNode("S03");
        JSONObject node = new JSONObject();
        node.put("nodeId", "S03");
        JSONObject stock = new JSONObject();
        stock.put("PASS_TOKEN", 1);
        node.put("resourceStock", stock);
        snapshot.getNodes().put("S03", node);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getResourceType()).isEqualTo("PASS_TOKEN");
    }

    @Test
    void usesHorseResourceBeforeRouteMovement() {
        GameSnapshot snapshot = snapshotAt("S01", false, false, null);
        snapshot.getSelf().getResources().put("FAST_HORSE", 1);

        ActionCommand action = new L4Strategy().decide(snapshot);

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

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("TASK_10");
    }

    @Test
    void skipsTaskAtCurrentNodeWhenOpponentIsAlreadyProcessingThere() {
        GameSnapshot snapshot = snapshotWithBusyOpponentAtSameNode("S07");
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_BUSY_NODE");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        snapshot.getTasks().add(task);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_TASK");
    }

    @Test
    void skipsTaskAtCurrentNodeWhenOpponentIsAlreadyStandingThere() {
        GameSnapshot snapshot = snapshotWithOpponentAtSameNode("S07");
        JSONObject task = new JSONObject();
        task.put("taskId", "TASK_CONTEST_PRONE_NODE");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        snapshot.getTasks().add(task);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_TASK");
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

        ActionCommand action = new L4Strategy().decide(snapshot);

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

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_TASK");
    }

    @Test
    void doesNotClaimWindowTriggeredTaskDirectlyAtCurrentNode() {
        GameSnapshot snapshot = snapshotAt("S04", false, false, null);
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

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("dock");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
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

        ActionCommand action = new L4Strategy().decide(snapshot);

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

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_RESOURCE");
        assertThat(action.getAction()).isIn("MOVE", "SET_GUARD");
    }

    @Test
    void movesTowardDockWindowTaskToTriggerDockWindow() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S01", "S02", "S14"),
                "S01", false, false, null);
        snapshot.updateStart(startWithEdges("S01", "S04", "S14"));
        JSONObject node = new JSONObject();
        node.put("nodeId", "S04");
        node.put("processType", "BOARD");
        node.put("processRound", 6);
        node.put("canWindow", true);
        snapshot.getNodes().put("S04", node);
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

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void clearsObstacleWhenNextHopIsBlocked() {
        GameSnapshot snapshot = snapshotAt("S01", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S07");
        node.put("hasObstacle", true);
        snapshot.getNodes().put("S07", node);

        ActionCommand action = new L4Strategy().decide(snapshot);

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

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isNotEqualTo("CLAIM_RESOURCE");
        assertThat(action.getAction()).isIn("MOVE", "SET_GUARD");
    }

    @Test
    void bindsBreakOrderWhenVerifyingGateInRushPhase() {
        GameSnapshot snapshot = snapshotAt("S14", false, false, null);
        snapshot.setRound(410);
        snapshot.getSelf().setBreakOrderReady(true);
        snapshot.updateInquire(inquireAt("S14", false, false, null, self -> {
            self.put("breakOrderReady", true);
        }, new JSONArray(), null, "RUSH"));

        ActionCommand action = new L4Strategy().decide(snapshot);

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
    void rotatesWindowCardAfterSameObjectDrawToAvoidRepeatTie() {
        L4Strategy strategy = new L4Strategy();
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
            assertThat(roleAction.getString("card")).isEqualTo("XIAN_GONG");
        });
    }

    @Test
    void avoidsClaimingSameResourceAfterDrawRetryLimitWouldTrigger() {
        L4Strategy strategy = new L4Strategy();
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
        L4Strategy strategy = new L4Strategy();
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
        L4Strategy strategy = new L4Strategy();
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
    void avoidsClaimingSameTaskAfterDrawRetryLimitWouldTrigger() {
        L4Strategy strategy = new L4Strategy();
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
    void avoidsTaskAfterOpponentWinsTaskContest() {
        L4Strategy strategy = new L4Strategy();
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
    void dispatchesSquadClearAlongsideMainMoveBeforeRush() {
        GameSnapshot snapshot = snapshotAt("S01", false, false, null, self -> self.put("squadAvailable", 3));
        JSONObject obstacle = new JSONObject();
        obstacle.put("nodeId", "S08");
        obstacle.put("hasObstacle", true);
        obstacle.put("x", 6);
        obstacle.put("y", 5);
        snapshot.getNodes().put("S08", obstacle);

        ActionCommand action = new L4Strategy().decide(snapshot);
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
        L4Strategy strategy = new L4Strategy();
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
    void breaksEnemyGuardOnNextHopBeforeMoving() {
        GameSnapshot snapshot = snapshotAt("S07", false, false, null, self -> {
            self.put("goodFruit", 3);
            self.put("badFruit", 2);
            self.put("teamId", "BLUE");
        });
        JSONObject guarded = guardedNode("S10", "RED", 5, "KEY_PASS");
        snapshot.getNodes().put("S10", guarded);

        ActionCommand action = new L4Strategy().decide(snapshot);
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

        ActionCommand action = new L4Strategy().decide(snapshot);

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

        ActionCommand action = new L4Strategy().decide(snapshot);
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

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("dock");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void doesNotRepeatTheSameProcessNodeAfterSubmittingItOnce() {
        L4Strategy strategy = new L4Strategy();
        GameSnapshot snapshot = snapshotAt("S02", false, false, null);
        JSONObject node = new JSONObject();
        node.put("nodeId", "S02");
        node.put("processType", "TRANSFER");
        node.put("processRound", 4);
        snapshot.getNodes().put("S02", node);

        ActionCommand first = strategy.decide(snapshot);
        ActionCommand second = strategy.decide(snapshot);

        assertThat(first.getAction()).isEqualTo("PROCESS");
        assertThat(second.getAction()).isNotEqualTo("PROCESS");
    }

    @Test
    void repeatsProcessNodeWhenWindowTaskAppearsThere() {
        L4Strategy strategy = new L4Strategy();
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
        assertThat(second.getAction()).isEqualTo("dock");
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

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("RUSH_PROTECT");
    }

    @Test
    void doesNotUseRushTacticBeforeServerRushPhaseEvenAfterConfiguredRound() {
        GameSnapshot snapshot = snapshotAt("S12", false, false, null, self -> {
            self.put("freshness", 72.0D);
            self.put("goodFruit", 1);
            self.put("rushTacticUsedCount", 0);
        });
        snapshot.setRound(410);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isNotIn("RUSH_PROTECT", "RUSH_SPEED");
    }

    @Test
    void stillDetoursForOpenTaskWhileServerPhaseIsNormalAfterConfiguredRushRound() {
        GameSnapshot snapshot = snapshotAtWithStart(startWithEdges("S01", "S02", "S14"),
                "S01", false, false, null);
        snapshot.updateStart(startWithEdges("S01", "S07", "S14"));
        snapshot.setRound(410);
        JSONObject task = new JSONObject();
        task.put("taskId", "LATE_NORMAL_TASK");
        task.put("nodeId", "S07");
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("score", 20);
        snapshot.getTasks().add(task);

        ActionCommand action = new L4Strategy().decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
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

    private GameSnapshot snapshotWithBusyOpponentAtSameNode(String nodeId) {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(startWithEdges("S01", "S03", "S07", "S10", "S14", "S15"));
        JSONObject inquire = inquireAt(nodeId, false, false, null, self -> {
        }, new JSONArray(), nodeId);
        JSONObject opponent = inquire.getJSONArray("players").getJSONObject(1);
        opponent.put("state", "PROCESSING");
        opponent.put("currentProcess", new JSONObject());
        snapshot.updateInquire(inquire);
        return snapshot;
    }

    private GameSnapshot snapshotWithOpponentAtSameNode(String nodeId) {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(startWithEdges("S01", "S03", "S07", "S10", "S14", "S15"));
        snapshot.updateInquire(inquireAt(nodeId, false, false, null, self -> {
        }, new JSONArray(), nodeId));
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
        JSONArray eventArray = new JSONArray();
        for (JSONObject event : events) {
            eventArray.add(event);
        }
        inquire.put("events", eventArray);
        return inquire;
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
}
