package com.huawei.game.demo.official.tier.l5.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import com.huawei.game.demo.official.tier.l5.map.MapGraph;
import com.huawei.game.demo.official.tier.l5.protocol.RoleActionCommand;
import com.huawei.game.demo.official.tier.l5.world.GuardState;
import com.huawei.game.demo.official.tier.l5.world.NodeState;
import com.huawei.game.demo.official.tier.l5.world.PlayerState;
import com.huawei.game.demo.official.tier.l5.world.TaskState;
import com.huawei.game.demo.official.tier.l5.world.WorldState;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LeaderboardChampionStrategyTest {
    @Test
    void setsGuardOnKeyNodeBeforeMovingWhenOpponentHasNotPassedIt() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S10")
                        .goodFruit(3)
                        .badFruit(1)
                        .build())
                .opponents(List.of(PlayerState.builder(2)
                        .camp("BLUE")
                        .state("IDLE")
                        .currentNodeId("S01")
                        .build()))
                .build();

        Decision decision = strategy.decide(world);

        assertThat(decision.primaryAction().getAction()).isEqualTo("SET_GUARD");
        assertThat(decision.primaryAction().getTargetNodeId()).isEqualTo("S10");
        assertThat(decision.primaryAction().getExtraGoodFruit()).isEqualTo(1);
        assertThat(decision.reason()).contains("key guard");
    }

    @Test
    void setsGuardOnDynamicRouteChokePointWhenMapNodeIdsChange() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("START_A", "CROSS_A", 10);
        graph.addBidirectionalEdge("CROSS_A", "GATE_A", 10);
        graph.addBidirectionalEdge("GATE_A", "FINISH_A", 10);
        WorldState world = WorldState.builder()
                .matchId("m-dynamic-guard")
                .round(12)
                .targetGateNodeId("GATE_A")
                .destinationNodeId("FINISH_A")
                .graph(graph)
                .nodes(Map.of())
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("CROSS_A")
                        .goodFruit(3)
                        .badFruit(1)
                        .build())
                .opponents(List.of(PlayerState.builder(2)
                        .camp("BLUE")
                        .state("IDLE")
                        .currentNodeId("START_A")
                        .goodFruit(0)
                        .badFruit(0)
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("SET_GUARD");
        assertThat(action.getTargetNodeId()).isEqualTo("CROSS_A");
    }

    @Test
    void movesInsteadOfGuardingWhenResourcesAreTooLowOrAttemptsAreExhausted() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.builder()
                .maxGuardAttempts(0)
                .build());
        WorldState world = baseWorld()
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S10")
                        .goodFruit(1)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S11");
    }

    @Test
    void skipsLateGuardWhenOpponentCanBreakAndFarmBounty() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S11")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .opponents(List.of(PlayerState.builder(2)
                        .camp("BLUE")
                        .state("MOVING")
                        .currentNodeId("S10")
                        .nextNodeId("S11")
                        .goodFruit(98)
                        .badFruit(2)
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S14");
    }

    @Test
    void doesNotGuardAChokePointAfterOpponentHasAlreadyPassedIt() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S10")
                        .goodFruit(4)
                        .build())
                .opponents(List.of(PlayerState.builder(2)
                        .camp("BLUE")
                        .state("IDLE")
                        .currentNodeId("S14")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S11");
    }

    @Test
    void doesNotSpendGuardFruitWhenOpponentHasAlreadyReachedTheSameNode() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S11")
                        .goodFruit(4)
                        .badFruit(1)
                        .build())
                .opponents(List.of(PlayerState.builder(2)
                        .camp("BLUE")
                        .state("MOVING")
                        .currentNodeId("S11")
                        .nextNodeId("S12")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S14");
    }

    @Test
    void breaksEnemyGuardOnNextHopBeforeMoving() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .nodes(Map.of(
                        "S11", NodeState.builder("S11")
                                .guard(GuardState.enemy("BLUE", 3))
                                .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S10")
                        .goodFruit(1)
                        .badFruit(1)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("BREAK_GUARD");
        assertThat(action.getTargetNodeId()).isEqualTo("S11");
        assertThat(action.getGoodFruit()).isEqualTo(1);
        assertThat(action.getBadFruit()).isEqualTo(1);
    }

    @Test
    void punisherCanForcePassLateWhenGuardCannotBeBroken() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.builder()
                .intensity(Intensity.PUNISHER)
                .forcePassAfterRound(40)
                .build());
        WorldState world = baseWorld()
                .round(45)
                .nodes(Map.of(
                        "S11", NodeState.builder("S11")
                                .guard(GuardState.enemy("BLUE", 4))
                                .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S10")
                        .goodFruit(0)
                        .badFruit(0)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("FORCED_PASS");
        assertThat(action.getTargetNodeId()).isEqualTo("S11");
    }

    @Test
    void completionActionsStillHavePriorityAtGateAndDestination() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());

        RoleActionCommand verify = strategy.decide(baseWorld()
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S14")
                        .verified(false)
                        .goodFruit(5)
                        .build())
                .build()).primaryAction();
        RoleActionCommand deliver = strategy.decide(baseWorld()
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S15")
                        .verified(true)
                        .build())
                .build()).primaryAction();

        assertThat(verify.getAction()).isEqualTo("VERIFY_GATE");
        assertThat(verify.getTargetNodeId()).isEqualTo("S14");
        assertThat(deliver.getAction()).isEqualTo("DELIVER");
    }

    @Test
    void claimsHighValueResourceAtCurrentNodeBeforeSettingGuard() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .nodes(Map.of(
                        "S10", NodeState.builder("S10")
                                .resourceStock(Map.of("FAST_HORSE", 1))
                                .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S10")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .opponents(List.of(PlayerState.builder(2)
                        .camp("BLUE")
                        .state("IDLE")
                        .currentNodeId("S01")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
        assertThat(action.getResourceType()).isEqualTo("FAST_HORSE");
    }

    @Test
    void ignoresLowValueResourceAtCurrentNode() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .nodes(Map.of(
                        "S10", NodeState.builder("S10")
                                .resourceStock(Map.of("INTEL", 1, "BOAT_RIGHT", 1))
                                .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S10")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S11");
    }

    @Test
    void claimsLowRiskTaskBeforeLowValueResourceAtSameNode() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .round(120)
                .nodes(Map.of(
                        "S13", NodeState.builder("S13")
                                .resourceStock(Map.of("PASS_TOKEN", 1, "INTEL", 1))
                                .build()))
                .tasks(List.of(TaskState.builder("task-s13")
                        .nodeId("S13")
                        .score(25)
                        .active(true)
                        .expireRound(180)
                        .processRound(1)
                        .processType("STATION_PROCESS")
                        .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S13")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("task-s13");
    }

    @Test
    void usesHorseResourceBeforeStartingLongMove() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S01")
                        .resources(Map.of("FAST_HORSE", 1))
                        .goodFruit(5)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("USE_RESOURCE");
        assertThat(action.getResourceType()).isEqualTo("FAST_HORSE");
    }

    @Test
    void savesIceBoxWhenFreshnessIsStillHigh() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S01")
                        .freshness(98.0D)
                        .resources(Map.of("ICE_BOX", 1))
                        .goodFruit(5)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S10");
    }

    @Test
    void usesIceBoxWhenFreshnessIsLow() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S01")
                        .freshness(80.0D)
                        .resources(Map.of("ICE_BOX", 1))
                        .goodFruit(5)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("USE_RESOURCE");
        assertThat(action.getResourceType()).isEqualTo("ICE_BOX");
    }

    @Test
    void claimsLowRiskCurrentTaskBeforeLeavingNode() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .tasks(List.of(TaskState.builder("task-1")
                        .nodeId("S10")
                        .score(50)
                        .active(true)
                        .expireRound(80)
                        .processRound(1)
                        .processType("PASS_NODE")
                        .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S10")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("task-1");
    }

    @Test
    void claimsClaimTaskTypeAtCurrentNodeBeforeLeavingNode() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .round(180)
                .tasks(List.of(TaskState.builder("task-claim")
                        .nodeId("S07")
                        .score(30)
                        .active(true)
                        .expireRound(320)
                        .processRound(1)
                        .processType("CLAIM_TASK")
                        .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S07")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("task-claim");
    }

    @Test
    void claimsCurrentHighScoreTaskBeforeCurrentHighValueResource() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .round(170)
                .nodes(Map.of(
                        "S07", NodeState.builder("S07")
                                .resourceStock(Map.of("ICE_BOX", 1, "SHORT_HORSE", 1))
                                .build()))
                .tasks(List.of(TaskState.builder("task-s07")
                        .nodeId("S07")
                        .score(30)
                        .active(true)
                        .expireRound(320)
                        .processRound(1)
                        .processType("CLAIM_TASK")
                        .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S07")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("task-s07");
    }

    @Test
    void claimsFastHorseBeforeCurrentResourceGatedTask() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .round(209)
                .nodes(Map.of(
                        "S09", NodeState.builder("S09")
                                .resourceStock(Map.of("FAST_HORSE", 1))
                                .build()))
                .tasks(List.of(TaskState.builder("task-s09")
                        .nodeId("S09")
                        .score(30)
                        .active(true)
                        .expireRound(320)
                        .processRound(3)
                        .processType("CLAIM_TASK")
                        .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S09")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S09");
        assertThat(action.getResourceType()).isEqualTo("FAST_HORSE");
    }

    @Test
    void skipsFastHorseContestBeforeCurrentResourceGatedTask() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .round(234)
                .nodes(Map.of(
                        "S09", NodeState.builder("S09")
                                .resourceStock(Map.of("FAST_HORSE", 1))
                                .build()))
                .tasks(List.of(TaskState.builder("task-s09")
                        .nodeId("S09")
                        .score(30)
                        .active(true)
                        .expireRound(320)
                        .processRound(3)
                        .processType("CLAIM_TASK")
                        .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S09")
                        .goodFruit(99)
                        .badFruit(1)
                        .build())
                .opponents(List.of(PlayerState.builder(2)
                        .camp("BLUE")
                        .state("IDLE")
                        .currentNodeId("S09")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("task-s09");
    }

    @Test
    void claimsCurrentTaskBeforeUsingHeldHorseResource() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .round(211)
                .tasks(List.of(TaskState.builder("task-s09")
                        .nodeId("S09")
                        .score(30)
                        .active(true)
                        .expireRound(320)
                        .processRound(3)
                        .processType("CLAIM_TASK")
                        .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S09")
                        .goodFruit(5)
                        .badFruit(1)
                        .resources(Map.of("FAST_HORSE", 1))
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(action.getTaskId()).isEqualTo("task-s09");
    }

    @Test
    void defaultProfileCanClaimSecondTaskToBeatD20() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());

        RoleActionCommand first = strategy.decide(baseWorld()
                .tasks(List.of(TaskState.builder("task-1")
                        .nodeId("S10")
                        .score(25)
                        .active(true)
                        .expireRound(80)
                        .processRound(1)
                        .processType("PASS_NODE")
                        .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S10")
                        .goodFruit(5)
                        .build())
                .build()).primaryAction();
        RoleActionCommand second = strategy.decide(baseWorld()
                .tasks(List.of(TaskState.builder("task-2")
                        .nodeId("S13")
                        .score(25)
                        .active(true)
                        .expireRound(180)
                        .processRound(1)
                        .processType("STATION_PROCESS")
                        .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S13")
                        .goodFruit(5)
                        .build())
                .build()).primaryAction();

        assertThat(first.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(second.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(second.getTaskId()).isEqualTo("task-2");
    }

    @Test
    void highProfileCanClaimSecondTask() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.builder()
                .intensity(Intensity.HIGH)
                .build());

        strategy.decide(baseWorld()
                .tasks(List.of(TaskState.builder("task-1")
                        .nodeId("S10")
                        .score(25)
                        .active(true)
                        .expireRound(80)
                        .processRound(1)
                        .processType("PASS_NODE")
                        .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S10")
                        .goodFruit(5)
                        .build())
                .build());
        RoleActionCommand second = strategy.decide(baseWorld()
                .tasks(List.of(TaskState.builder("task-2")
                        .nodeId("S13")
                        .score(25)
                        .active(true)
                        .expireRound(180)
                        .processRound(1)
                        .processType("STATION_PROCESS")
                        .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S13")
                        .goodFruit(5)
                        .build())
                .build()).primaryAction();

        assertThat(second.getAction()).isEqualTo("CLAIM_TASK");
        assertThat(second.getTaskId()).isEqualTo("task-2");
    }

    @Test
    void avoidsObstacleRouteWhenCleanAlternativeExists() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S01", "S06", 1);
        graph.addBidirectionalEdge("S06", "S14", 1);
        graph.addBidirectionalEdge("S01", "S02", 2);
        graph.addBidirectionalEdge("S02", "S14", 2);
        WorldState world = WorldState.builder()
                .matchId("m-obstacle")
                .round(10)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(graph)
                .nodes(Map.of(
                        "S06", NodeState.builder("S06")
                                .hasObstacle(true)
                                .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S01")
                        .goodFruit(5)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S02");
    }

    @Test
    void avoidsIncomingContestPointWhenCleanAlternativeExists() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S02", "S04", 20);
        graph.addBidirectionalEdge("S04", "S09", 48);
        graph.addBidirectionalEdge("S02", "S03", 25);
        graph.addBidirectionalEdge("S03", "S07", 54);
        graph.addBidirectionalEdge("S07", "S08", 20);
        graph.addBidirectionalEdge("S07", "S09", 46);
        graph.addBidirectionalEdge("S09", "S14", 40);
        WorldState world = WorldState.builder()
                .matchId("m-incoming-contest-point")
                .round(52)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(graph)
                .self(PlayerState.builder(10)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S02")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .opponents(List.of(PlayerState.builder(20)
                        .camp("BLUE")
                        .state("MOVING")
                        .currentNodeId("S02")
                        .nextNodeId("S04")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S03");
    }

    @Test
    void avoidsFirstDockContestWhenLowerPlayerIdWouldLoseTieBreak() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S02", "S04", 20);
        graph.addBidirectionalEdge("S04", "S09", 48);
        graph.addBidirectionalEdge("S02", "S03", 25);
        graph.addBidirectionalEdge("S03", "S07", 54);
        graph.addBidirectionalEdge("S07", "S09", 46);
        graph.addBidirectionalEdge("S09", "S14", 40);
        WorldState world = WorldState.builder()
                .matchId("m-lower-id-contest")
                .round(52)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(graph)
                .nodes(Map.of(
                        "S04", NodeState.builder("S04")
                                .processRound(7)
                                .resourceStock(Map.of("SHORT_HORSE", 1))
                                .build()))
                .self(PlayerState.builder(10)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S02")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .opponents(List.of(PlayerState.builder(20)
                        .camp("BLUE")
                        .state("IDLE")
                        .currentNodeId("S02")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S03");
    }

    @Test
    void avoidsTaskNodeThatOpponentIsAlreadyEnteringWhenEquivalentTaskExists() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S02", "S04", 20);
        graph.addBidirectionalEdge("S04", "S09", 48);
        graph.addBidirectionalEdge("S02", "S03", 25);
        graph.addBidirectionalEdge("S03", "S07", 54);
        graph.addBidirectionalEdge("S07", "S09", 46);
        graph.addBidirectionalEdge("S09", "S14", 40);
        WorldState world = WorldState.builder()
                .matchId("m-opponent-entering-task")
                .round(51)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(graph)
                .self(PlayerState.builder(20)
                        .camp("BLUE")
                        .state("IDLE")
                        .currentNodeId("S02")
                        .goodFruit(99)
                        .badFruit(0)
                        .build())
                .opponents(List.of(PlayerState.builder(10)
                        .camp("RED")
                        .state("MOVING")
                        .currentNodeId("S02")
                        .nextNodeId("S03")
                        .build()))
                .tasks(List.of(
                        TaskState.builder("task-road")
                                .nodeId("S03")
                                .score(30)
                                .active(true)
                                .expireRound(221)
                                .processRound(3)
                                .processType("PASS_NODE")
                                .build(),
                        TaskState.builder("task-water")
                                .nodeId("S04")
                                .score(30)
                                .active(true)
                                .expireRound(221)
                                .processRound(4)
                                .processType("CLAIM_TASK")
                                .build(),
                        TaskState.builder("task-mountain")
                                .nodeId("S08")
                                .score(30)
                                .active(true)
                                .expireRound(221)
                                .processRound(6)
                                .processType("CLEAR_OBSTACLE")
                                .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void takesFirstDockTaskBranchWhenSharedCheckpointHasEquivalentRoadTask() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S02", "S04", 20);
        graph.addBidirectionalEdge("S04", "S05", 32);
        graph.addBidirectionalEdge("S05", "S09", 48);
        graph.addBidirectionalEdge("S02", "S03", 25);
        graph.addBidirectionalEdge("S03", "S07", 54);
        graph.addBidirectionalEdge("S07", "S09", 46);
        graph.addBidirectionalEdge("S09", "S14", 40);
        WorldState world = WorldState.builder()
                .matchId("m-shared-checkpoint-branch-task")
                .round(51)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(graph)
                .self(PlayerState.builder(10)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S02")
                        .goodFruit(99)
                        .badFruit(0)
                        .build())
                .opponents(List.of(PlayerState.builder(20)
                        .camp("BLUE")
                        .state("IDLE")
                        .currentNodeId("S02")
                        .build()))
                .tasks(List.of(
                        TaskState.builder("task-road")
                                .nodeId("S03")
                                .score(30)
                                .active(true)
                                .expireRound(221)
                                .processRound(3)
                                .processType("PASS_NODE")
                                .build(),
                        TaskState.builder("task-water")
                                .nodeId("S04")
                                .score(30)
                                .active(true)
                                .expireRound(221)
                                .processRound(4)
                                .processType("CLAIM_TASK")
                                .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void deniesCleanBranchWhenItHasFirstMovePriorityAtSameCheckpoint() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S02", "S04", 20);
        graph.addBidirectionalEdge("S04", "S09", 48);
        graph.addBidirectionalEdge("S02", "S03", 25);
        graph.addBidirectionalEdge("S03", "S07", 54);
        graph.addBidirectionalEdge("S07", "S09", 46);
        graph.addBidirectionalEdge("S09", "S14", 40);
        WorldState world = WorldState.builder()
                .matchId("m-first-move-clean-branch")
                .round(52)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(graph)
                .nodes(Map.of(
                        "S03", NodeState.builder("S03")
                                .resourceStock(Map.of("ICE_BOX", 1))
                                .build(),
                        "S04", NodeState.builder("S04")
                                .processRound(7)
                                .resourceStock(Map.of("SHORT_HORSE", 1))
                                .build()))
                .self(PlayerState.builder(20)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S02")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .opponents(List.of(PlayerState.builder(10)
                        .camp("BLUE")
                        .state("IDLE")
                        .currentNodeId("S02")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S03");
    }

    @Test
    void avoidsBacktrackingFromCleanBranchWhenForwardRouteExists() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S03", "S02", 25);
        graph.addBidirectionalEdge("S02", "S04", 20);
        graph.addBidirectionalEdge("S04", "S09", 48);
        graph.addBidirectionalEdge("S03", "S07", 54);
        graph.addBidirectionalEdge("S07", "S09", 46);
        graph.addBidirectionalEdge("S09", "S14", 40);
        WorldState world = WorldState.builder()
                .matchId("m-clean-branch-forward")
                .round(90)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(graph)
                .self(PlayerState.builder(20)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S03")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
    }

    @Test
    void claimsCurrentHighValueResourceEvenWhenOpponentIsOnSameNode() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S07", "S09", 46);
        graph.addBidirectionalEdge("S09", "S14", 40);
        WorldState world = WorldState.builder()
                .matchId("m-current-resource-contested")
                .round(180)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(graph)
                .nodes(Map.of(
                        "S07", NodeState.builder("S07")
                                .resourceStock(Map.of("ICE_BOX", 1, "SHORT_HORSE", 1))
                                .build()))
                .self(PlayerState.builder(20)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S07")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .opponents(List.of(PlayerState.builder(10)
                        .camp("BLUE")
                        .state("IDLE")
                        .currentNodeId("S07")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
        assertThat(action.getResourceType()).isEqualTo("ICE_BOX");
    }

    @Test
    void claimsContestedCurrentResourceBeforeCurrentTask() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .round(170)
                .nodes(Map.of(
                        "S07", NodeState.builder("S07")
                                .resourceStock(Map.of("ICE_BOX", 1, "SHORT_HORSE", 1))
                                .build()))
                .tasks(List.of(TaskState.builder("task-s07")
                        .nodeId("S07")
                        .score(30)
                        .active(true)
                        .expireRound(320)
                        .processRound(4)
                        .processType("STATION_PROCESS")
                        .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S07")
                        .goodFruit(5)
                        .badFruit(1)
                        .build())
                .opponents(List.of(PlayerState.builder(2)
                        .camp("BLUE")
                        .state("IDLE")
                        .currentNodeId("S07")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
        assertThat(action.getResourceType()).isEqualTo("ICE_BOX");
    }

    @Test
    void movesTowardReachableLowRiskTaskBeforeBlindGateRoute() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S05", "S09", 10);
        graph.addBidirectionalEdge("S09", "S14", 10);
        graph.addBidirectionalEdge("S05", "S07", 8);
        graph.addBidirectionalEdge("S07", "S09", 8);
        WorldState world = WorldState.builder()
                .matchId("m-task-detour")
                .round(100)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(graph)
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S05")
                        .goodFruit(5)
                        .build())
                .tasks(List.of(TaskState.builder("task-s07")
                        .nodeId("S07")
                        .score(25)
                        .active(true)
                        .expireRound(160)
                        .processRound(4)
                        .processType("STATION_PROCESS")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
    }

    @Test
    void movesTowardReachableClaimTaskTypeBeforeBlindGateRoute() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S05", "S09", 10);
        graph.addBidirectionalEdge("S09", "S14", 10);
        graph.addBidirectionalEdge("S05", "S07", 8);
        graph.addBidirectionalEdge("S07", "S09", 8);
        WorldState world = WorldState.builder()
                .matchId("m-claim-task-detour")
                .round(170)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(graph)
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S05")
                        .goodFruit(5)
                        .build())
                .tasks(List.of(TaskState.builder("task-s07")
                        .nodeId("S07")
                        .score(30)
                        .active(true)
                        .expireRound(320)
                        .processRound(1)
                        .processType("CLAIM_TASK")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
    }

    @Test
    void takesScoringBranchDetourWhenTaskValueOutweighsRouteDelay() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S05", "S09", 48);
        graph.addBidirectionalEdge("S09", "S11", 72);
        graph.addBidirectionalEdge("S11", "S14", 63);
        graph.addBidirectionalEdge("S05", "S07", 46);
        graph.addBidirectionalEdge("S07", "S09", 46);
        WorldState world = WorldState.builder()
                .matchId("m-scoring-branch-detour")
                .round(150)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(graph)
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S05")
                        .goodFruit(5)
                        .build())
                .tasks(List.of(TaskState.builder("task-s07")
                        .nodeId("S07")
                        .score(30)
                        .active(true)
                        .expireRound(320)
                        .processRound(1)
                        .processType("CLAIM_TASK")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
    }

    @Test
    void takesAmbitiousTaskDetourWhenExtraScoreProtectsTierLead() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S05", "S09", 30);
        graph.addBidirectionalEdge("S09", "S14", 30);
        graph.addBidirectionalEdge("S05", "S07", 70);
        graph.addBidirectionalEdge("S07", "S09", 55);
        WorldState world = WorldState.builder()
                .matchId("m-ambitious-task-detour")
                .round(150)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(graph)
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S05")
                        .goodFruit(5)
                        .build())
                .tasks(List.of(TaskState.builder("task-s07")
                        .nodeId("S07")
                        .score(30)
                        .active(true)
                        .expireRound(320)
                        .processRound(1)
                        .processType("CLAIM_TASK")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
    }

    @Test
    void skipsEarlierRouteTaskInsteadOfBacktrackingAfterProgress() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S04", "S02", 20);
        graph.addBidirectionalEdge("S02", "S03", 25);
        graph.addBidirectionalEdge("S03", "S07", 54);
        graph.addBidirectionalEdge("S04", "S07", 54);
        graph.addBidirectionalEdge("S07", "S14", 80);
        WorldState world = WorldState.builder()
                .matchId("m-no-backtrack-task")
                .round(90)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(graph)
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S04")
                        .goodFruit(5)
                        .build())
                .tasks(List.of(TaskState.builder("task-s03")
                        .nodeId("S03")
                        .score(30)
                        .active(true)
                        .expireRound(221)
                        .processRound(1)
                        .processType("CLAIM_TASK")
                        .build()))
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S07");
    }

    @Test
    void processesMandatoryStationBeforeTryingToLeaveIt() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .nodes(Map.of(
                        "S11", NodeState.builder("S11")
                                .processRound(5)
                                .build()))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S11")
                        .goodFruit(4)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("PROCESS");
        assertThat(action.getTargetNodeId()).isEqualTo("S11");
    }

    @Test
    void leavesMandatoryStationAfterProcessCompleteHasBeenObserved() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .nodes(Map.of(
                        "S11", NodeState.builder("S11")
                                .processRound(5)
                                .build()))
                .processedProcessNodes(java.util.Set.of("S11"))
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S11")
                        .goodFruit(4)
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S14");
    }

    @Test
    void keepsCurrentMoveWhenServerReportsMovingState() {
        LeaderboardChampionStrategy strategy = new LeaderboardChampionStrategy(L5StrategyConfig.defaultConfig());
        WorldState world = baseWorld()
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("MOVING")
                        .currentNodeId("S10")
                        .nextNodeId("S11")
                        .build())
                .build();

        RoleActionCommand action = strategy.decide(world).primaryAction();

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S11");
    }

    private static WorldState.Builder baseWorld() {
        return WorldState.builder()
                .matchId("m-l1")
                .round(12)
                .targetGateNodeId("S14")
                .destinationNodeId("S15")
                .graph(simpleGraph())
                .nodes(Map.of())
                .self(PlayerState.builder(1)
                        .camp("RED")
                        .state("IDLE")
                        .currentNodeId("S01")
                        .goodFruit(3)
                        .badFruit(1)
                        .build());
    }

    private static MapGraph simpleGraph() {
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S01", "S10", 10);
        graph.addBidirectionalEdge("S10", "S11", 10);
        graph.addBidirectionalEdge("S11", "S12", 10);
        graph.addBidirectionalEdge("S12", "S13", 10);
        graph.addBidirectionalEdge("S13", "S14", 10);
        graph.addBidirectionalEdge("S11", "S14", 10);
        graph.addBidirectionalEdge("S14", "S15", 10);
        return graph;
    }
}
