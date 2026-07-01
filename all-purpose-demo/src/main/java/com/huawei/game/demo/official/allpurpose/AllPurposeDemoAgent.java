package com.huawei.game.demo.official.allpurpose;

import static com.huawei.game.demo.official.allpurpose.support.JsonSupport.arrayContains;
import static com.huawei.game.demo.official.allpurpose.support.JsonSupport.firstText;
import static com.huawei.game.demo.official.allpurpose.support.JsonSupport.hasText;
import static com.huawei.game.demo.official.allpurpose.support.JsonSupport.payloadOrSelf;
import static com.huawei.game.demo.official.allpurpose.support.JsonSupport.safeText;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.allpurpose.client.DemoAgent;
import com.huawei.game.demo.official.allpurpose.map.MapGraph;
import com.huawei.game.demo.official.allpurpose.map.WeatherRouteContext;
import com.huawei.game.demo.official.allpurpose.protocol.ProtocolMessages;
import com.huawei.game.demo.official.allpurpose.protocol.RoleActionCommand;
import com.huawei.game.demo.official.allpurpose.strategy.AllPurposeStrategyTables;
import com.huawei.game.demo.official.allpurpose.strategy.OpponentProfile;
import com.huawei.game.demo.official.allpurpose.strategy.StrategyTuning;
import com.huawei.game.demo.official.allpurpose.strategy.StrategyIntent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AllPurposeDemoAgent implements DemoAgent {
    private static final Logger LOG = LoggerFactory.getLogger(AllPurposeDemoAgent.class);
    private static final String FALLBACK_VERIFY_GATE_NODE_ID = "S14";
    private static final String FALLBACK_PALACE_STATION_NODE_ID = "S13";
    private static final String FALLBACK_TERMINAL_NODE_ID = "S15";
    private static final double ICE_BOX_FRESHNESS_THRESHOLD = 80.0D;
    private static final double FINAL_LEG_ICE_BOX_FRESHNESS_THRESHOLD = 95.0D;
    private static final int MIN_RESOURCE_CLAIM_VALUE = 70;
    private static final int TASK_SCORE_DELIVERY_DISCOUNT_DISABLED = 999;
    private static final List<String> FALLBACK_KEY_GUARD_NODES = List.of("S10", "S11");
    private static final Map<String, Set<String>> FALLBACK_DOWNSTREAM_NODES_AFTER_GUARD = Map.of(
            "S10", Set.of("S11", "S12", "S13", "S14", "S15"),
            "S11", Set.of("S12", "S13", "S14", "S15"));
    private static final List<String> FALLBACK_SCOUT_PRIORITY_NODES = List.of("S10", "S11", "S13", "S14");
    private static final Set<String> FALLBACK_PROCESS_STATIONS = Set.of("S02", "S04", "S05", "S11", "S13");
    private static final Set<String> CLAIM_TASK_FUEL_TYPES = Set.of("FAST_HORSE", "SHORT_HORSE", "BOAT_RIGHT");

    private final int playerId;
    private final AllPurposeStrategyTables strategyTables;
    private final StrategyTuning tuning;
    private final Set<String> locallyScoutedNodes = new HashSet<>();
    private final Set<String> processedStations = new HashSet<>();
    private final Set<String> processStations = new HashSet<>(FALLBACK_PROCESS_STATIONS);
    private final Set<String> skippedProcessStations = new HashSet<>();
    private final Set<String> keyGuardNodes = new LinkedHashSet<>(FALLBACK_KEY_GUARD_NODES);
    private final Set<String> scoutPriorityNodes = new LinkedHashSet<>(FALLBACK_SCOUT_PRIORITY_NODES);
    private final Map<String, Set<String>> downstreamNodesAfterGuard = new HashMap<>(
            FALLBACK_DOWNSTREAM_NODES_AFTER_GUARD);
    private final Set<String> gateBreakVerifyArmedMatches = new HashSet<>();
    private final Set<String> gateBreakVerifyUsedMatches = new HashSet<>();
    private final Set<String> abandonedClaims = new HashSet<>();
    private final Set<String> abandonedTasks = new HashSet<>();
    private final Set<String> resourceBlockedTasks = new HashSet<>();
    private final Set<String> moveBlockedGuardNodes = new HashSet<>();
    private final Set<String> dispatchedSquadOrders = new HashSet<>();
    private final Map<String, Integer> processConflictCounts = new HashMap<>();
    private final Map<String, Integer> processPriorityYieldRounds = new HashMap<>();
    private final Map<String, Integer> mirroredGiftDrawCounts = new HashMap<>();
    private final Map<String, String> contestTypesById = new HashMap<>();
    private final Set<String> seenWindowRevealKeys = new HashSet<>();
    private final Set<String> abstainDrawContests = new HashSet<>();
    private final Map<String, Integer> predictedGuardHoldStartRounds = new HashMap<>();
    private boolean windowAbstainDrawSeen;
    private boolean mirroredGiftDockWindowSeen;
    private String lastClaimResourceKey;
    private String lastClaimTaskId;
    private int lastClaimTaskRound;
    private int processBackoffUntilRound;
    private int championWaterTempoLockUntilRound;
    private String championWaterTempoLockNodeId;
    private int earlyWaterCorridorLockUntilRound;
    private String earlyWaterCorridorLockNodeId;
    private String verifyGateNodeId = FALLBACK_VERIFY_GATE_NODE_ID;
    private String palaceStationNodeId = FALLBACK_PALACE_STATION_NODE_ID;
    private String terminalNodeId = FALLBACK_TERMINAL_NODE_ID;
    private MapGraph graph = new MapGraph();

    public AllPurposeDemoAgent(int playerId) {
        this(playerId, AllPurposeStrategyTables.loadDefault());
    }

    AllPurposeDemoAgent(int playerId, AllPurposeStrategyTables strategyTables) {
        this.playerId = playerId;
        this.strategyTables = strategyTables;
        this.tuning = new StrategyTuning(strategyTables);
        if (!fallbackProcessStationsEnabled()) {
            processStations.clear();
        }
    }

    private boolean moduleEnabled(String moduleName, int minimumStrength) {
        return strategyTables.moduleEnabled(moduleName) && strategyTables.strength() >= minimumStrength;
    }

    private boolean idleConnectionProfile() {
        return "l0".equals(strategyTables.profile()) || "idle-connection".equals(strategyTables.profile());
    }

    private boolean fallbackProcessStationsEnabled() {
        return strategyTables.threshold("fallbackProcessStations", 1) > 0;
    }

    private boolean currentResourceBeforeTask() {
        return strategyTables.threshold("currentResourceBeforeTask", 0) > 0;
    }

    private boolean remoteTaskDetourEnabled() {
        return strategyTables.threshold("remoteTaskDetourEnabled", 1) > 0;
    }

    private boolean finishOnlyMode(int round, JSONObject playerState, JSONObject inquireData) {
        return round >= leadProtectAdjustedFinishRound(playerState, inquireData);
    }

    private boolean opportunityStopLossMode(int round, JSONObject playerState, JSONObject inquireData) {
        if (finishOnlyMode(round, playerState, inquireData)) {
            return true;
        }
        OpponentProfile profile = opponentProfile(playerState, inquireData);
        if (!strategyTables.profileBehaviorEnabled("protectTempoInsteadOfCurrentTask", profile)) {
            return false;
        }
        if (playerState.getBooleanValue("delivered")) {
            return true;
        }
        int taskScoreLine = strategyTables.thresholdFor(profile, "mediumOpponentTaskStopScore",
                strategyTables.threshold("mediumOpponentTaskStopScore", 120));
        if (playerState.getIntValue("taskScore") < taskScoreLine) {
            return false;
        }
        int roundLine = strategyTables.thresholdFor(profile, "mediumOpponentTaskStopRound",
                strategyTables.threshold("mediumOpponentTaskStopRound", 300));
        int freshnessLine = strategyTables.thresholdFor(profile, "mediumOpponentTaskStopFreshness",
                strategyTables.threshold("mediumOpponentTaskStopFreshness", 84));
        boolean deliveryPressure = opponentCreatesDeliveryTempoPressure(playerState, inquireData, profile);
        if (round < roundLine && playerState.getDoubleValue("freshness") > freshnessLine && !deliveryPressure) {
            return false;
        }
        // 中阶任务/设卡对手常靠少量任务加稳定交付取胜；安全分之后要收束风险，
        // 高阶全规则和冠军画像不走这个门控，避免把强对抗水路链误关掉。
        LOG.info("全能型 Demo 进入上下文交付止损。round={}, taskScore={}, freshness={}, opponentProfile={}, deliveryPressure={}, reason=安全任务分已达成，停止远程任务/资源绕路并回主线",
                round, playerState.getIntValue("taskScore"), playerState.getDoubleValue("freshness"), profile,
                deliveryPressure);
        return true;
    }

    private int minResourceClaimValue() {
        return strategyTables.threshold("minResourceValue", MIN_RESOURCE_CLAIM_VALUE);
    }

    @Override
    public void onStart(JSONObject startData) {
        graph = MapGraph.fromStart(startData);
        resetMapRoles(startData);
        resetProcessStations(startData);
        resetMatchMemory();
        LOG.info("全能型 Demo 收到 start，已初始化路线图。playerId={}, strategyVersion={}",
                playerId, strategyTables.version());
    }

    private void resetMatchMemory() {
        locallyScoutedNodes.clear();
        processedStations.clear();
        skippedProcessStations.clear();
        gateBreakVerifyArmedMatches.clear();
        gateBreakVerifyUsedMatches.clear();
        abandonedClaims.clear();
        abandonedTasks.clear();
        resourceBlockedTasks.clear();
        moveBlockedGuardNodes.clear();
        dispatchedSquadOrders.clear();
        processConflictCounts.clear();
        processPriorityYieldRounds.clear();
        mirroredGiftDrawCounts.clear();
        contestTypesById.clear();
        seenWindowRevealKeys.clear();
        abstainDrawContests.clear();
        windowAbstainDrawSeen = false;
        mirroredGiftDockWindowSeen = false;
        lastClaimResourceKey = null;
        lastClaimTaskId = null;
        lastClaimTaskRound = 0;
        processBackoffUntilRound = 0;
    }

    @Override
    public String onInquire(JSONObject inquireData) {
        refreshRoundMemory(inquireData);
        String matchId = inquireData.getString("matchId");
        int round = inquireData.getIntValue("round");
        Optional<JSONObject> playerState = playerState(inquireData);
        List<RoleActionCommand> actions = playerState
                .map(player -> chooseActions(player, inquireData, round))
                .orElseGet(() -> {
                    LOG.warn("全能型 Demo 未找到己方玩家状态，保守提交 WAIT。round={}, playerId={}", round, playerId);
                    return List.of(RoleActionCommand.waitAction());
                });
        return ProtocolMessages.action(matchId, playerId, round, actions);
    }

    private void refreshRoundMemory(JSONObject inquireData) {
        graph.addEdges(inquireData.getJSONArray("edges"));
        graph.updateBlockedNodes(inquireData.getJSONArray("nodes"));
        rememberMapRolesFromNodes(inquireData.getJSONArray("nodes"));
        rememberProcessStations(inquireData.getJSONArray("nodes"));
        markCompletedProcessStations(inquireData);
        updateProcessBackoff(inquireData);
        markResolvedGuardBlocks(inquireData);
        rememberRejectedTacticalActions(inquireData);
        rememberWindowRevealPatterns(inquireData);
    }

    private List<RoleActionCommand> chooseActions(JSONObject playerState, JSONObject inquireData, int round) {
        if (idleConnectionProfile()) {
            // L0 只验证连接生命周期：客户端仍注册/ready，但每个 inquire 都只保活 WAIT。
            RoleActionCommand wait = decision(round, playerState, RoleActionCommand.waitAction(),
                    "L0 保活档，不移动、不处理、不领取资源、不参与窗口/小队/Rush");
            return List.of(wait);
        }

        StrategyIntent intent = chooseIntent(playerState, inquireData, round);
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        LOG.info("全能型 Demo StrategyIntent round={}, intent={}, opponentProfile={}, strategyVersion={}, intentBias={}",
                round, intent, opponentProfile, strategyTables.version(),
                strategyTables.intentBiasFor(opponentProfile, intent));

        if (playerState.getBooleanValue("delivered")) {
            RoleActionCommand wait = decision(round, playerState, RoleActionCommand.waitAction(),
                    "已经交付，风险门控：不再提交窗口/小队等附加动作");
            return List.of(wait);
        }

        RoleActionCommand mainAction = chooseMainAction(playerState, inquireData, round);
        List<RoleActionCommand> actions = new ArrayList<>();
        actions.add(mainAction);

        if (moduleEnabled("window", 41)) {
            chooseWindowCard(playerState, inquireData, round).ifPresent(actions::add);
        }
        if (moduleEnabled("squad", 61)) {
            chooseSquadAction(playerState, inquireData, round, mainAction, opponentProfile).ifPresent(actions::add);
        }

        LOG.info("全能型 Demo 回合动作汇总 round={}, main={}, extraActions={}, reason=主车队稳定推进，附加动作用于窗口和小队对抗",
                round, mainAction.getAction(), Math.max(0, actions.size() - 1));
        return actions;
    }

    private RoleActionCommand chooseMainAction(JSONObject playerState, JSONObject inquireData, int round) {
        // 全能型 Demo 仍以完成交付为底线，所有对抗动作都必须能在失败时回退到稳定路线。
        String state = playerState.getString("state");
        String currentNodeId = safeText(playerState.getString("currentNodeId"));
        String nextNodeId = safeText(playerState.getString("nextNodeId"));
        Optional<RoleActionCommand> lifecycleAction = chooseLifecycleAction(playerState, inquireData, round, state,
                currentNodeId, nextNodeId);
        if (lifecycleAction.isPresent()) {
            return lifecycleAction.get();
        }

        if (currentNodeId.isBlank()) {
            return decision(round, playerState, RoleActionCommand.waitAction(), "当前位置缺失，保守等待");
        }

        JSONObject weather = inquireData.getJSONObject("weather");
        WeatherRouteContext routeContext = WeatherRouteContext.from(weather, strategyTables,
                opponentProfile(playerState, inquireData));
        Set<String> weatherPenalties = loggedPenalizedRouteTypes(routeContext);
        graph.updateRouteBiases(routeContext.routeBiases());
        boolean verified = playerState.getBooleanValue("verified");
        boolean championWaterTempoProcessFirst = shouldPrioritizeProcessForChampionWaterTempo(currentNodeId,
                playerState, inquireData, round);

        Optional<RoleActionCommand> resourceFirstOpportunity = chooseResourceFirstCurrentOpportunity(playerState,
                inquireData, currentNodeId, verified, weatherPenalties, round);
        if (resourceFirstOpportunity.isPresent()) {
            return decision(round, playerState, resourceFirstOpportunity.get(),
                    "低阶资源档按原始资源路线策略：脚下资源优先，其次脚下低风险任务，再考虑 PROCESS");
        }

        Optional<RoleActionCommand> stationAction = chooseStationActionBeforeLeaving(playerState, inquireData,
                currentNodeId, weatherPenalties, round, championWaterTempoProcessFirst);
        if (stationAction.isPresent()) {
            return stationAction.get();
        }

        Optional<RoleActionCommand> boundaryAction = chooseDeliveryBoundaryAction(playerState, currentNodeId,
                weatherPenalties, verified, inquireData, round);
        if (boundaryAction.isPresent()) {
            return boundaryAction.get();
        }

        Optional<RoleActionCommand> rushTactic = chooseRushTactic(playerState, inquireData, currentNodeId, round);
        if (rushTactic.isPresent()) {
            return decision(round, playerState, rushTactic.get(), "全能型 Demo Rush规划：交付窗口变窄，优先用急策压缩移动或保鲜成本");
        }

        Optional<RoleActionCommand> guardAction = chooseSetGuard(playerState, inquireData, currentNodeId, round);
        if (guardAction.isPresent()) {
            return decision(round, playerState, guardAction.get(), "位于关键汇合点且资源足够，主动布防拖慢对手");
        }

        Optional<RoleActionCommand> earlyWaterEntryHop = chooseEarlyWaterEntryCorridorHop(currentNodeId,
                verified ? terminalNodeId : verifyGateNodeId, playerState, inquireData, weatherPenalties, round);
        if (earlyWaterEntryHop.isPresent()) {
            return decision(round, playerState, earlyWaterEntryHop.get(),
                    "早期水路入口争夺已得手，短暂锁定下一个水路处理点，避免被陆路任务诱回去");
        }

        Optional<RoleActionCommand> championWaterTempoHop = chooseChampionWaterTempoCorridorHop(currentNodeId,
                verified ? terminalNodeId : verifyGateNodeId, playerState, inquireData, weatherPenalties, round);
        if (championWaterTempoHop.isPresent()) {
            return decision(round, playerState, championWaterTempoHop.get(),
                    "高阶水路节奏锁定：先占下一个水路处理点，避免被支线任务吸走");
        }

        String targetNodeId = verified ? terminalNodeId : verifyGateNodeId;

        // 全能型 Demo 的得分上限来自任务，当前位置任务要先于资源；资源只拿马和冰鉴这类能直接改变胜负的高价值项。
        Optional<RoleActionCommand> currentTask = moduleEnabled("task", 41)
                && !opportunityStopLossMode(round, playerState, inquireData)
                ? claimCurrentTask(currentNodeId, playerState, inquireData)
                : Optional.empty();
        if (currentTask.isPresent()) {
            return decision(round, playerState, currentTask.get(), "当前位置存在低风险活跃任务，优先处理");
        }

        Optional<RoleActionCommand> taskGuardAction = chooseTaskInterceptionGuard(playerState, inquireData,
                currentNodeId, round, weatherPenalties);
        if (taskGuardAction.isPresent()) {
            return decision(round, playerState, taskGuardAction.get(),
                    "当前位置任务点被对手逼近且我方暂不能领取，先设卡阻挡对手读条");
        }

        Optional<RoleActionCommand> antiGuard = chooseAntiGuard(playerState, inquireData, currentNodeId,
                targetNodeId, weatherPenalties, round);
        if (antiGuard.isPresent()) {
            return decision(round, playerState, antiGuard.get(), "下一跳存在敌方关隘，优先破关或强行通过");
        }

        Optional<RoleActionCommand> resourceUse = moduleEnabled("resource", 21)
                ? usefulResourceUse(playerState, inquireData, weatherPenalties, currentNodeId, round)
                : Optional.empty();
        if (resourceUse.isPresent()) {
            return decision(round, playerState, resourceUse.get(), "当前库存存在可直接生效的资源");
        }

        Optional<RoleActionCommand> currentResource = moduleEnabled("resource", 21)
                && !opportunityStopLossMode(round, playerState, inquireData)
                ? claimCurrentResource(currentNodeId, playerState, inquireData)
                : Optional.empty();
        if (currentResource.isPresent()) {
            return decision(round, playerState, currentResource.get(), "当前位置有高价值公开资源，优先领取");
        }

        Optional<String> postProcessedTaskChain = postProcessedTaskChain(currentNodeId, targetNodeId,
                playerState, inquireData, weatherPenalties, round);
        if (postProcessedTaskChain.isPresent()) {
            return moveOrHoldForPredictedGuard(round, playerState, inquireData, currentNodeId,
                    postProcessedTaskChain.get(), targetNodeId, weatherPenalties,
                    opponentProfile(playerState, inquireData),
                    "当前加工点已完成，按地图路线和任务价值继续抢后续任务链");
        }

        Optional<RoleActionCommand> bountyChase = chooseBountyChase(playerState, inquireData, currentNodeId,
                targetNodeId, weatherPenalties, round);
        if (bountyChase.isPresent()) {
            return decision(round, playerState, bountyChase.get(),
                    "发现可追悬赏且绕路收益可接受，切换到破关悬赏路线");
        }

        boolean taskScorePressure = remoteTaskDetourEnabled()
                && moduleEnabled("task", 41)
                && !opportunityStopLossMode(round, playerState, inquireData)
                && shouldPressTaskScore(playerState, inquireData, round);
        if (taskScorePressure) {
            Optional<String> taskDetour = nextHopTowardUsefulTask(currentNodeId, targetNodeId, playerState,
                    inquireData, weatherPenalties);
            if (taskDetour.isPresent()) {
                return moveOrHoldForPredictedGuard(round, playerState, inquireData, currentNodeId,
                        taskDetour.get(), targetNodeId, weatherPenalties, opponentProfile(playerState, inquireData),
                        "任务基础分不足 90，放宽绕路预算优先补皇榜任务");
            }
        }

        Optional<String> resourceDetour = moduleEnabled("resource", 21)
                && !opportunityStopLossMode(round, playerState, inquireData)
                ? nextHopTowardUsefulResource(currentNodeId, targetNodeId, playerState, inquireData, weatherPenalties)
                : Optional.empty();
        if (resourceDetour.isPresent()) {
            return moveOrHoldForPredictedGuard(round, playerState, inquireData, currentNodeId,
                    resourceDetour.get(), targetNodeId, weatherPenalties, opponentProfile(playerState, inquireData),
                    "高价值资源绕路成本可接受，选择资源路线");
        }

        if (remoteTaskDetourEnabled()
                && moduleEnabled("task", 41) && !opportunityStopLossMode(round, playerState, inquireData)
                && !taskScorePressure) {
            Optional<String> taskDetour = nextHopTowardUsefulTask(currentNodeId, targetNodeId, playerState,
                    inquireData, weatherPenalties);
            if (taskDetour.isPresent()) {
                return moveOrHoldForPredictedGuard(round, playerState, inquireData, currentNodeId,
                        taskDetour.get(), targetNodeId, weatherPenalties, opponentProfile(playerState, inquireData),
                        "高价值动态任务绕路成本可接受，选择任务路线");
            }
        }

        Set<String> deliveryRoutePenalties = deliveryRoutePenalties(playerState, inquireData, weatherPenalties);
        return moveOrClearToward(round, playerState, inquireData, currentNodeId, targetNodeId, deliveryRoutePenalties,
                "未发现低风险资源/任务机会，按交付目标移动", "找不到去目标点的可达路径，保守等待",
                opponentProfile(playerState, inquireData));
    }

    private Optional<RoleActionCommand> chooseLifecycleAction(JSONObject playerState, JSONObject inquireData, int round,
                                                             String state, String currentNodeId, String nextNodeId) {
        if (playerState.getBooleanValue("delivered")) {
            return Optional.of(decision(round, playerState, RoleActionCommand.waitAction(), "已经交付，后续回合保持等待"));
        }
        if ("MOVING".equals(state) && hasText(nextNodeId)) {
            Optional<RoleActionCommand> guardEscape = chooseMovingGuardEscape(playerState, inquireData, currentNodeId,
                    nextNodeId, round);
            if (guardEscape.isPresent()) {
                return guardEscape;
            }
            Optional<RoleActionCommand> movingRush = chooseMovingSpeedRush(playerState, inquireData, currentNodeId,
                    nextNodeId, round);
            if (movingRush.isPresent()) {
                return Optional.of(decision(round, playerState, movingRush.get(),
                        "移动中进入急策窗口，服务端允许 RUSH_SPEED 继续推进当前边，提前压缩后段耗时"));
            }
            return Optional.of(decision(round, playerState, RoleActionCommand.moveTo(nextNodeId),
                    "移动中只能延续服务端下发的 nextNodeId；破关/强通等待服务端结算到可操作状态后再提交"));
        }
        if (isBusy(state)) {
            return Optional.of(decision(round, playerState, RoleActionCommand.waitAction(), "正在处理/争夺/休整中，等待服务端结算"));
        }
        return Optional.empty();
    }

    private Optional<RoleActionCommand> chooseMovingSpeedRush(JSONObject playerState, JSONObject inquireData,
                                                             String currentNodeId, String nextNodeId, int round) {
        if (!hasText(currentNodeId) || !hasText(nextNodeId) || !isRushPhase(inquireData, round)
                || !moduleEnabled("rush", 81) || playerState.getIntValue("rushTacticUsedCount") > 0
                || playerState.getIntValue("goodFruit") <= 0 || hasActiveMoveBuff(playerState)) {
            return Optional.empty();
        }
        Set<String> weatherPenalties = penalizedRouteTypes(inquireData.getJSONObject("weather"));
        boolean verified = playerState.getBooleanValue("verified");
        String targetNodeId = verified ? terminalNodeId : verifyGateNodeId;
        if (!hasText(targetNodeId) || targetNodeId.equals(currentNodeId)) {
            return Optional.empty();
        }
        OptionalInt targetDistance = projectedDistanceToNodeAllowingBlocked(playerState, targetNodeId, weatherPenalties);
        if (targetDistance.isEmpty()) {
            return Optional.empty();
        }
        boolean likelyBehind = isLikelyBehind(playerState, inquireData);
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        if (!verified) {
            int preGateRushThreshold = strategyTables.threshold("preGateRushSpeedMinDistance", Integer.MAX_VALUE);
            if (targetDistance.getAsInt() >= preGateRushThreshold) {
                LOG.info("全能型 Demo Rush规划 round={}, tactic=RUSH_SPEED, distanceToGate={}, reason=移动中未验核且宫门距离偏长，提前提速",
                        round, targetDistance.getAsInt());
                return Optional.of(RoleActionCommand.rushSpeed());
            }
            return Optional.empty();
        }
        boolean deliveryClockTight = round >= tuning.rushComebackAdjustedClockRound(likelyBehind, opponentProfile)
                || targetDistance.getAsInt() >= tuning.rushComebackAdjustedDistanceCost(likelyBehind, opponentProfile);
        if (deliveryClockTight) {
            LOG.info("全能型 Demo Rush规划 round={}, tactic=RUSH_SPEED, distanceToEnd={}, reason=移动中已验核且交付窗口偏紧，提前提速",
                    round, targetDistance.getAsInt());
            return Optional.of(RoleActionCommand.rushSpeed());
        }
        return Optional.empty();
    }

    private Optional<RoleActionCommand> chooseMovingGuardEscape(JSONObject playerState, JSONObject inquireData,
                                                               String currentNodeId, String nextNodeId, int round) {
        if (!hasText(currentNodeId) || !hasText(nextNodeId)
                || !isEnemyGuardOrPendingSetGuard(inquireData, nextNodeId, playerState)) {
            return Optional.empty();
        }
        String targetNodeId = playerState.getBooleanValue("verified") ? terminalNodeId : verifyGateNodeId;
        Set<String> weatherPenalties = penalizedRouteTypes(inquireData.getJSONObject("weather"));
        Optional<String> detour = graph.nextHopAvoiding(currentNodeId, targetNodeId, weatherPenalties,
                Set.of(nextNodeId));
        if (detour.isPresent() && !nextNodeId.equals(detour.get())) {
            if (!movingGuardDetourBeatsGuardTax(currentNodeId, nextNodeId, detour.get(), targetNodeId,
                    weatherPenalties, inquireData, playerState, round)) {
                return Optional.empty();
            }
            return Optional.of(decision(round, playerState, RoleActionCommand.moveTo(detour.get()),
                    "移动途中目标点出现敌方设卡，动态改道避开时间税"));
        }
        // 交付止损后，当前边上的主动折返通常比吃一次关隘税更贵；优先把已有任务分兑现成终局分。
        if (opportunityStopLossMode(round, playerState, inquireData)) {
            return Optional.empty();
        }
        Optional<String> stagingNode = bestGuardEscapeStagingNode(currentNodeId, nextNodeId, targetNodeId,
                weatherPenalties, inquireData, playerState);
        return stagingNode.map(nodeId -> decision(round, playerState, RoleActionCommand.moveTo(nodeId),
                "移动途中目标点成为设卡瓶颈，先退到相邻机动点，等待后续攻坚或强通"));
    }

    private boolean movingGuardDetourBeatsGuardTax(String currentNodeId, String guardedNodeId, String detourNodeId,
                                                   String targetNodeId, Set<String> weatherPenalties,
                                                   JSONObject inquireData, JSONObject playerState, int round) {
        OptionalInt guardedRoute = graph.distanceAllowingBlocked(currentNodeId, targetNodeId, weatherPenalties);
        OptionalInt detourEntry = graph.distance(currentNodeId, detourNodeId, weatherPenalties);
        OptionalInt detourRest = graph.distanceAllowingBlocked(detourNodeId, targetNodeId, weatherPenalties);
        if (guardedRoute.isEmpty() || detourEntry.isEmpty() || detourRest.isEmpty()) {
            return true;
        }
        int detourCost = detourEntry.getAsInt() + detourRest.getAsInt();
        int guardTax = estimatedMovingGuardHandlingTax(guardedNodeId, inquireData, playerState);
        int guardedCost = guardedRoute.getAsInt() + guardTax;
        if (detourCost <= guardedCost) {
            return true;
        }
        LOG.info("全能型 Demo 放弃移动中设卡绕路 round={}, guardedNode={}, detourNode={}, detourCost={}, guardedCost={}, guardTax={}, reason=绕路成本高于攻坚/强通时间税，继续当前边等待可操作态处理关隘",
                round, guardedNodeId, detourNodeId, detourCost, guardedCost, guardTax);
        return false;
    }

    private int estimatedMovingGuardHandlingTax(String guardedNodeId, JSONObject inquireData, JSONObject playerState) {
        JSONObject guardedNode = nodeById(inquireData.getJSONArray("nodes"), guardedNodeId).orElse(null);
        int defense = guardDefense(guardedNode);
        int configuredTax = strategyTables.threshold("movingGuardDetourGuardTax", 24);
        if (defense <= 0) {
            return configuredTax;
        }
        int goodSpend = Math.min(2, Math.max(0, playerState.getIntValue("goodFruit")));
        int badSpend = Math.min(2, Math.max(0, playerState.getIntValue("badFruit")));
        // MOVING 态不能立刻攻坚，但若库存足以一次破关，关隘税通常远低于上山/支线长绕路。
        if (attackValue(goodSpend, badSpend) >= defense) {
            return Math.max(8, configuredTax / 2);
        }
        return configuredTax;
    }

    private Optional<String> bestGuardEscapeStagingNode(String currentNodeId, String blockedNodeId,
                                                       String targetNodeId, Set<String> weatherPenalties,
                                                       JSONObject inquireData, JSONObject playerState) {
        String selfTeam = playerTeam(playerState);
        String bestNodeId = "";
        int bestDistance = Integer.MAX_VALUE;
        for (String candidate : graph.neighbors(currentNodeId)) {
            if (!hasText(candidate) || candidate.equals(blockedNodeId) || graph.isBlocked(candidate)
                    || isEnemyGuard(nodeById(inquireData.getJSONArray("nodes"), candidate).orElse(null), selfTeam)) {
                continue;
            }
            OptionalInt distance = graph.distanceAllowingBlocked(candidate, targetNodeId, weatherPenalties);
            if (distance.isPresent() && distance.getAsInt() < bestDistance) {
                bestDistance = distance.getAsInt();
                bestNodeId = candidate;
            }
        }
        return hasText(bestNodeId) ? Optional.of(bestNodeId) : Optional.empty();
    }

    private boolean isEnemyGuardOrPendingSetGuard(JSONObject inquireData, String nodeId, JSONObject playerState) {
        if (!hasText(nodeId)) {
            return false;
        }
        if (moveBlockedGuardNodes.contains(nodeId)) {
            return true;
        }
        if (isEnemyGuard(nodeById(inquireData.getJSONArray("nodes"), nodeId).orElse(null), playerTeam(playerState))) {
            return true;
        }
        return hasEnemyPendingSetGuard(inquireData.getJSONArray("events"), nodeId, playerState)
                || hasEnemyPendingSetGuard(inquireData.getJSONArray("messages"), nodeId, playerState)
                || hasEnemyPendingSetGuard(inquireData.getJSONArray("actionResults"), nodeId, playerState);
    }

    private boolean hasEnemyPendingSetGuard(JSONArray entries, String nodeId, JSONObject playerState) {
        if (entries == null) {
            return false;
        }
        int selfPlayerId = playerState.getIntValue("playerId");
        for (int i = 0; i < entries.size(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            JSONObject payload = payloadOrSelf(entry);
            if (payload == null || payload.getIntValue("playerId") == selfPlayerId
                    || !"SET_GUARD".equals(payload.getString("processType"))) {
                continue;
            }
            if (nodeId.equals(safeText(payload.getString("targetNodeId")))) {
                return true;
            }
        }
        return false;
    }

    private Optional<RoleActionCommand> chooseStationActionBeforeLeaving(JSONObject playerState, JSONObject inquireData,
                                                                        String currentNodeId,
                                                                        Set<String> weatherPenalties, int round,
                                                                        boolean championWaterTempoProcessFirst) {
        // 站点任务通常是分数上限的核心来源；任务领取不要求先 PROCESS，先抢任务可避免被对手读条抢走。
        if (!championWaterTempoProcessFirst
                && moduleEnabled("task", 41) && !opportunityStopLossMode(round, playerState, inquireData)
                && isProcessStation(currentNodeId)) {
            Optional<RoleActionCommand> taskFuel = moduleEnabled("resource", 21)
                    ? claimTaskFuelBeforeSlackStationTask(currentNodeId, playerState, inquireData, weatherPenalties)
                    : Optional.empty();
            if (taskFuel.isPresent()) {
                return Optional.of(decision(round, playerState, taskFuel.get(),
                        "当前站点任务尚宽裕，先抢马/船燃料，防止后续 CLAIM_TASK 链路被资源竞速压制"));
            }
            Optional<RoleActionCommand> stationTask = claimCurrentTask(currentNodeId, playerState, inquireData);
            if (stationTask.isPresent()) {
                return Optional.of(decision(round, playerState, stationTask.get(), "当前强制站点存在活跃任务，先抢任务窗口再处理离站流程"));
            }
        }

        // 新版服务端会在这些驿站要求 PROCESS；先完成站点处理再离站，避免一路撞 PROCESS_REQUIRED。
        if (isProcessStation(currentNodeId) && !processedStations.contains(currentNodeId)
                && !skippedProcessStations.contains(currentNodeId)) {
            if (round < processBackoffUntilRound) {
                return Optional.of(decision(round, playerState, RoleActionCommand.waitAction(),
                        "PROCESS 同节点冲突后按 playerId 优先级让出处理窗口，避免双方锁步重试"));
            }
            if (opponentStationProcessRunning(inquireData, currentNodeId)) {
                return Optional.of(decision(round, playerState, RoleActionCommand.waitAction(),
                        "对手已占用当前处理站读条，等待释放后再提交 PROCESS"));
            }
            if (shouldYieldInitialProcessPriority(inquireData, currentNodeId, round)) {
                return Optional.of(decision(round, playerState, RoleActionCommand.waitAction(),
                        "同站同拍到达处理点，先按稳定优先级错峰一拍，避免直接触发 DOCK 三拍平局"));
            }
            return Optional.of(decision(round, playerState, RoleActionCommand.process(currentNodeId),
                    "到达强制处理站点，先提交 PROCESS，完成后再继续移动"));
        }
        return Optional.empty();
    }

    private Optional<RoleActionCommand> chooseDeliveryBoundaryAction(JSONObject playerState, String currentNodeId,
                                                                    Set<String> weatherPenalties, boolean verified,
                                                                    JSONObject inquireData, int round) {
        if (verified && terminalNodeId.equals(currentNodeId)) {
            return Optional.of(decision(round, playerState, RoleActionCommand.deliver(), "已验核并到达终点，提交交付"));
        }
        if (!verified && verifyGateNodeId.equals(currentNodeId)) {
            Optional<RoleActionCommand> staggeredVerify = chooseStaggeredGateVerify(playerState, inquireData, round);
            if (staggeredVerify.isPresent()) {
                return Optional.of(decision(round, playerState, staggeredVerify.get(), "Rush宫门错峰：避开同步窗口后绑定破令验核"));
            }
            return Optional.of(decision(round, playerState, RoleActionCommand.verifyGate(verifyGateNodeId),
                    "已到朱雀门，提交宫门验核"));
        }
        if (!verified && terminalNodeId.equals(currentNodeId)) {
            return Optional.of(graph.nextHopAllowingBlocked(currentNodeId, verifyGateNodeId, weatherPenalties)
                    .map(next -> decision(round, playerState, RoleActionCommand.moveTo(next),
                            "未验核却位于终点安全区，风险门控：回到朱雀门"))
                    .orElseGet(() -> decision(round, playerState, RoleActionCommand.waitAction(),
                            "未验核却位于终点安全区，找不到回朱雀门路线，保守等待")));
        }
        return Optional.empty();
    }

    private Optional<RoleActionCommand> chooseResourceFirstCurrentOpportunity(JSONObject playerState,
                                                                              JSONObject inquireData,
                                                                              String currentNodeId,
                                                                              boolean verified,
                                                                              Set<String> weatherPenalties,
                                                                              int round) {
        if (!currentResourceBeforeTask() || opportunityStopLossMode(round, playerState, inquireData)
                || (verified && terminalNodeId.equals(currentNodeId))
                || (!verified && verifyGateNodeId.equals(currentNodeId))
                || (!verified && terminalNodeId.equals(currentNodeId))) {
            return Optional.empty();
        }
        Optional<RoleActionCommand> resourceUse = moduleEnabled("resource", 21)
                ? usefulResourceUse(playerState, inquireData, weatherPenalties, currentNodeId, round)
                : Optional.empty();
        if (resourceUse.isPresent()) {
            return resourceUse;
        }
        Optional<RoleActionCommand> currentResource = moduleEnabled("resource", 21)
                ? claimCurrentResource(currentNodeId, playerState, inquireData)
                : Optional.empty();
        if (currentResource.isPresent()) {
            return currentResource;
        }
        return moduleEnabled("task", 41)
                ? claimCurrentTask(currentNodeId, playerState, inquireData)
                : Optional.empty();
    }

    private Set<String> deliveryRoutePenalties(JSONObject playerState, JSONObject inquireData,
                                               Set<String> weatherPenalties) {
        if (strategyTables.threshold("mediumOpponentPenalizeWaterRoute", 1) <= 0) {
            return weatherPenalties;
        }
        OpponentProfile profile = opponentProfile(playerState, inquireData);
        if (!strategyTables.profileBehaviorEnabled("penalizeWaterRoute", profile)) {
            return weatherPenalties;
        }
        Set<String> penalties = new HashSet<>(weatherPenalties);
        penalties.add("WATER");
        return penalties;
    }

    private boolean opponentCreatesDeliveryTempoPressure(JSONObject playerState, JSONObject inquireData,
                                                         OpponentProfile profile) {
        Optional<JSONObject> opponentState = opponentPlayer(playerState, inquireData);
        if (opponentState.isEmpty()) {
            return false;
        }
        JSONObject opponent = opponentState.get();
        if (opponent.getBooleanValue("delivered") || opponent.getBooleanValue("verified")) {
            return true;
        }
        String selfTargetNodeId = playerState.getBooleanValue("verified") ? terminalNodeId : verifyGateNodeId;
        String opponentTargetNodeId = opponent.getBooleanValue("verified") ? terminalNodeId : verifyGateNodeId;
        Set<String> weatherPenalties = penalizedRouteTypes(inquireData.getJSONObject("weather"));
        OptionalInt selfDistance = projectedDistanceToNodeAllowingBlocked(playerState, selfTargetNodeId,
                weatherPenalties);
        OptionalInt opponentDistance = projectedDistanceToNodeAllowingBlocked(opponent, opponentTargetNodeId,
                weatherPenalties);
        if (selfDistance.isEmpty() || opponentDistance.isEmpty()) {
            return false;
        }
        int tolerance = strategyTables.thresholdFor(profile, "mediumOpponentFinishPressureLeadTolerance", 18);
        return opponentDistance.getAsInt() <= selfDistance.getAsInt() + tolerance;
    }

    private Optional<RoleActionCommand> chooseStaggeredGateVerify(JSONObject playerState, JSONObject inquireData,
                                                                 int round) {
        if (strategyTables.threshold("staggerGateVerifyWithBreakOrder", 0) <= 0
                || !moduleEnabled("rush", 81) || !isRushPhase(inquireData, round) || !canBindBreakOrder(playerState)) {
            return Optional.empty();
        }
        String matchId = matchKey(inquireData);
        if (gateBreakVerifyArmedMatches.remove(matchId)) {
            gateBreakVerifyUsedMatches.add(matchId);
            LOG.info("全能型 Demo 宫门错峰验核 round={}, tactic=BREAK_ORDER, reason=上一拍已避开同步争夺，本拍缩短验核读条",
                    round);
            return Optional.of(RoleActionCommand.verifyGate(verifyGateNodeId).withRushTactic("BREAK_ORDER"));
        }
        if (gateBreakVerifyUsedMatches.contains(matchId)) {
            return Optional.empty();
        }
        if (opponentAlsoWaitingAtGate(inquireData)) {
            gateBreakVerifyArmedMatches.add(matchId);
            LOG.info("全能型 Demo 宫门错峰等待 round={}, reason=对手同在朱雀门，等待一拍避免触发 GATE 同步争夺",
                    round);
            return Optional.of(RoleActionCommand.waitAction());
        }
        gateBreakVerifyUsedMatches.add(matchId);
        LOG.info("全能型 Demo 宫门破令验核 round={}, tactic=BREAK_ORDER, reason=Rush阶段单独验核，缩短宫门读条",
                round);
        return Optional.of(RoleActionCommand.verifyGate(verifyGateNodeId).withRushTactic("BREAK_ORDER"));
    }

    private boolean opponentAlsoWaitingAtGate(JSONObject inquireData) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return false;
        }
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == playerId) {
                continue;
            }
            if (!player.getBooleanValue("verified")
                    && verifyGateNodeId.equals(safeText(player.getString("currentNodeId")))
                    && !isBusy(player.getString("state"))) {
                return true;
            }
        }
        return false;
    }

    private StrategyIntent chooseIntent(JSONObject playerState, JSONObject inquireData, int round) {
        if (playerState.getBooleanValue("delivered")) {
            return StrategyIntent.LEAD_PROTECT;
        }
        if (isRushPhase(inquireData, round)) {
            return isLikelyBehind(playerState, inquireData) ? StrategyIntent.RUSH_COMEBACK : StrategyIntent.LEAD_PROTECT;
        }
        if (opportunityStopLossMode(round, playerState, inquireData)) {
            return StrategyIntent.LEAD_PROTECT;
        }
        if (playerState.getDoubleValue("freshness") > 0.0D && playerState.getDoubleValue("freshness") < 78.0D) {
            return StrategyIntent.FRESH_DELIVERY;
        }
        if (moduleEnabled("task", 41) && hasHighValueTaskOpportunity(playerState, inquireData, round)) {
            return StrategyIntent.TASK_CAP_PUSH;
        }
        if (moduleEnabled("resource", 21) && hasHighValueResourceOpportunity(inquireData)) {
            return StrategyIntent.RESOURCE_CONTROL;
        }
        if (moduleEnabled("guard", 61) && hasActiveBountyOpportunity(playerState, inquireData)) {
            return StrategyIntent.BOUNTY_CHASE;
        }
        String currentNodeId = safeText(playerState.getString("currentNodeId"));
        if (moduleEnabled("guard", 61)
                && playerState.getIntValue("guardActionPoint") > 0 && playerState.getIntValue("goodFruit") >= 2
                && keyGuardNodes.contains(currentNodeId)
                && !opponentAlreadyAtGuardNode(playerState, inquireData, currentNodeId)
                && !opponentAlreadyBeyondGuardNode(playerState, inquireData, currentNodeId)
                && !shouldSkipProactiveGuardForTempo(playerState, inquireData, currentNodeId,
                opponentProfile(playerState, inquireData))) {
            return StrategyIntent.GUARD_PRESSURE;
        }
        return StrategyIntent.FAST_DELIVERY;
    }

    private Optional<RoleActionCommand> chooseSetGuard(JSONObject playerState, JSONObject inquireData,
                                                      String currentNodeId, int round) {
        if (!moduleEnabled("guard", 61) || finishOnlyMode(round, playerState, inquireData)) {
            return Optional.empty();
        }
        if (playerState.getBooleanValue("verified") || !keyGuardNodes.contains(currentNodeId)) {
            return Optional.empty();
        }
        if (playerState.getIntValue("guardActionPoint") <= 0 || playerState.getIntValue("goodFruit") < 2) {
            return Optional.empty();
        }
        JSONObject node = nodeById(inquireData.getJSONArray("nodes"), currentNodeId).orElse(null);
        if (hasActiveGuard(node)) {
            return Optional.empty();
        }
        // 设卡只拦“进入该节点”的 MOVE；对手已经站在关点上时，继续设卡会白白冻结好果。
        if (opponentAlreadyAtGuardNode(playerState, inquireData, currentNodeId)) {
            return Optional.empty();
        }
        // 设卡要挡在对手前面才有收益；对手已越过关键点时，保住主车队 tempo 比补一个空关更重要。
        if (opponentAlreadyBeyondGuardNode(playerState, inquireData, currentNodeId)) {
            return Optional.empty();
        }
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        if (shouldSkipProactiveGuardForTempo(playerState, inquireData, currentNodeId, opponentProfile)) {
            LOG.info("全能型 Demo 跳过主动设卡 currentNode={}, taskScore={}, reason=已建立任务分领先且对手还在上游，主车队继续推进比分更高",
                    currentNodeId, playerState.getIntValue("taskScore"));
            return Optional.empty();
        }
        int extraGoodFruit = Math.min(2, Math.max(1, playerState.getIntValue("goodFruit") - 1));
        return Optional.of(RoleActionCommand.setGuard(currentNodeId, extraGoodFruit));
    }

    private boolean shouldSkipProactiveGuardForTempo(JSONObject playerState, JSONObject inquireData,
                                                    String guardNodeId, OpponentProfile opponentProfile) {
        int threshold = tuning.guardPressureTempoSkipThreshold(opponentProfile);
        if (playerState.getIntValue("taskScore") < threshold) {
            return false;
        }
        Optional<JSONObject> opponent = opponentPlayer(playerState, inquireData);
        if (opponent.isEmpty() || opponent.get().getIntValue("taskScore") > 0) {
            return false;
        }
        String opponentCurrentNodeId = safeText(opponent.get().getString("currentNodeId"));
        String opponentNextNodeId = safeText(opponent.get().getString("nextNodeId"));
        // 对手贴近关点时，设卡仍能立刻制造冲突；只有对手还在上游时才把 4 tick 主动作让给主线推进。
        return !guardNodeId.equals(opponentCurrentNodeId) && !guardNodeId.equals(opponentNextNodeId);
    }

    private Optional<RoleActionCommand> chooseTaskInterceptionGuard(JSONObject playerState, JSONObject inquireData,
                                                                    String currentNodeId, int round,
                                                                    Set<String> weatherPenalties) {
        if (!moduleEnabled("guard", 61) || finishOnlyMode(round, playerState, inquireData)
                || playerState.getBooleanValue("verified")
                || playerState.getIntValue("guardActionPoint") <= 0 || playerState.getIntValue("goodFruit") < 2) {
            return Optional.empty();
        }
        JSONObject node = nodeById(inquireData.getJSONArray("nodes"), currentNodeId).orElse(null);
        if (hasActiveGuard(node)) {
            return Optional.empty();
        }
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        Optional<JSONObject> task = activeTaskAtIgnoringResourceCost(inquireData.getJSONArray("tasks"),
                currentNodeId, round, playerState, opponentProfile);
        if (task.isEmpty() || hasRequiredResources(task.get(), playerState)) {
            return Optional.empty();
        }
        if (!opponentThreatensNode(inquireData, playerState, currentNodeId, weatherPenalties,
                tuning.guardPressureAdjustedThreshold(opponentProfile, "taskGuardThreatDistance", 28))) {
            return Optional.empty();
        }
        int extraGoodFruit = Math.min(2, Math.max(1, playerState.getIntValue("goodFruit") - 1));
        LOG.info("全能型 Demo 任务点拦截设卡 round={}, node={}, taskId={}, reason=对手正逼近任务点，我方缺少领取燃料，改用设卡制造时间税",
                round, currentNodeId, task.get().getString("taskId"));
        return Optional.of(RoleActionCommand.setGuard(currentNodeId, extraGoodFruit));
    }

    private Optional<RoleActionCommand> chooseAntiGuard(JSONObject playerState, JSONObject inquireData,
                                                       String currentNodeId, String targetNodeId,
                                                       Set<String> weatherPenalties, int round) {
        Optional<String> nextHop = graph.nextHopAllowingBlocked(currentNodeId, targetNodeId, weatherPenalties);
        if (nextHop.isEmpty()) {
            return Optional.empty();
        }
        return chooseGuardResponse(playerState, inquireData, nextHop.get(), round);
    }

    private Optional<RoleActionCommand> chooseBountyChase(JSONObject playerState, JSONObject inquireData,
                                                         String currentNodeId, String targetNodeId,
                                                         Set<String> weatherPenalties, int round) {
        if (!moduleEnabled("guard", 61) || finishOnlyMode(round, playerState, inquireData)) {
            return Optional.empty();
        }
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        Optional<String> bountyNode = bestBountyNode(currentNodeId, targetNodeId, playerState, inquireData,
                weatherPenalties, opponentProfile);
        if (bountyNode.isEmpty()) {
            return Optional.empty();
        }
        Optional<String> nextHop = graph.nextHopAllowingBlocked(currentNodeId, bountyNode.get(), weatherPenalties);
        if (nextHop.isEmpty()) {
            return Optional.empty();
        }
        Optional<RoleActionCommand> guardResponse = chooseGuardResponse(playerState, inquireData, nextHop.get(), round);
        if (guardResponse.isPresent()) {
            return guardResponse;
        }
        if (isEnemyGuard(nodeById(inquireData.getJSONArray("nodes"), nextHop.get()).orElse(null),
                playerTeam(playerState))) {
            return Optional.empty();
        }
        LOG.info("全能型 Demo 追悬赏 currentNode={}, bountyNode={}, nextHop={}, reason=悬赏分可领且绕路预算可接受",
                currentNodeId, bountyNode.get(), nextHop.get());
        return Optional.of(RoleActionCommand.moveTo(nextHop.get()));
    }

    private Optional<String> bestBountyNode(String currentNodeId, String targetNodeId, JSONObject playerState,
                                            JSONObject inquireData, Set<String> weatherPenalties,
                                            OpponentProfile opponentProfile) {
        JSONArray bounties = inquireData.getJSONArray("bounties");
        if (bounties == null || bounties.isEmpty()) {
            return Optional.empty();
        }
        OptionalInt direct = graph.distanceAllowingBlocked(currentNodeId, targetNodeId, weatherPenalties);
        if (direct.isEmpty()) {
            return Optional.empty();
        }
        String bestNodeId = "";
        int bestValue = Integer.MIN_VALUE;
        int bestTotalCost = Integer.MAX_VALUE;
        for (int i = 0; i < bounties.size(); i++) {
            JSONObject bounty = bounties.getJSONObject(i);
            if (!isViableBounty(bounty, currentNodeId, playerState, inquireData)) {
                continue;
            }
            String nodeId = bounty.getString("nodeId");
            OptionalInt toBounty = graph.distanceAllowingBlocked(currentNodeId, nodeId, weatherPenalties);
            OptionalInt fromBounty = graph.distanceAllowingBlocked(nodeId, targetNodeId, weatherPenalties);
            if (toBounty.isEmpty() || fromBounty.isEmpty()) {
                continue;
            }
            int totalCost = toBounty.getAsInt() + fromBounty.getAsInt();
            int detourCost = Math.max(0, totalCost - direct.getAsInt());
            int rewardScore = Math.max(0, bounty.getIntValue("rewardScore"));
            int adjustedValue = rewardScore + tuning.bountyChaseIntentAdjustment(opponentProfile);
            if (adjustedValue < strategyTables.thresholdFor(opponentProfile, "bountyDetourMinRewardScore", 18)
                    || detourCost > tuning.bountyDetourBudget(opponentProfile)) {
                continue;
            }
            if (adjustedValue > bestValue || adjustedValue == bestValue && totalCost < bestTotalCost) {
                bestNodeId = nodeId;
                bestValue = adjustedValue;
                bestTotalCost = totalCost;
            }
        }
        return hasText(bestNodeId) ? Optional.of(bestNodeId) : Optional.empty();
    }

    private boolean isViableBounty(JSONObject bounty, String currentNodeId, JSONObject playerState,
                                   JSONObject inquireData) {
        if (bounty == null || !bounty.getBooleanValue("active") || bounty.getBooleanValue("completed")) {
            return false;
        }
        String nodeId = bounty.getString("nodeId");
        if (!hasText(nodeId) || nodeId.equals(currentNodeId) || bounty.getIntValue("rewardScore") <= 0) {
            return false;
        }
        String ownerTeamId = safeText(bounty.getString("ownerTeamId"));
        String selfTeam = playerTeam(playerState);
        if (hasText(ownerTeamId) && ownerTeamId.equalsIgnoreCase(selfTeam)) {
            return false;
        }
        JSONObject node = nodeById(inquireData.getJSONArray("nodes"), nodeId).orElse(null);
        return isEnemyGuard(node, selfTeam) && canGainBountyScore(bounty, playerState, inquireData);
    }

    private boolean canGainBountyScore(JSONObject bounty, JSONObject playerState, JSONObject inquireData) {
        String ownerTeamId = safeText(bounty.getString("ownerTeamId"));
        if (!hasText(ownerTeamId)) {
            return true;
        }
        Optional<JSONObject> owner = playerByTeam(inquireData, ownerTeamId, playerState.getIntValue("playerId"));
        return owner.isEmpty() || bountyComparableScore(playerState) < bountyComparableScore(owner.get());
    }

    private Optional<JSONObject> playerByTeam(JSONObject inquireData, String teamId, int selfPlayerId) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null || !hasText(teamId)) {
            return Optional.empty();
        }
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player != null && player.getIntValue("playerId") != selfPlayerId
                    && teamId.equalsIgnoreCase(playerTeam(player))) {
                return Optional.of(player);
            }
        }
        return Optional.empty();
    }

    private Optional<RoleActionCommand> chooseGuardResponse(JSONObject playerState, JSONObject inquireData,
                                                           String guardedNodeId, int round) {
        JSONObject nextNode = nodeById(inquireData.getJSONArray("nodes"), guardedNodeId).orElse(null);
        boolean recentlyBlockedByGuard = moveBlockedGuardNodes.contains(guardedNodeId);
        if (!isEnemyGuard(nextNode, playerTeam(playerState)) && !recentlyBlockedByGuard) {
            return Optional.empty();
        }
        if (recentlyBlockedByGuard && !hasActiveGuard(nextNode)) {
            return Optional.of(RoleActionCommand.forcedPass(guardedNodeId));
        }
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        int defense = guardDefense(nextNode);
        int maxGoodSpend = breakGuardMaxGoodFruit(opponentProfile);
        int goodSpend = maxGoodSpend > 0 && playerState.getIntValue("goodFruit") > 0 ? 1 : 0;
        int badSpend = playerState.getIntValue("badFruit") > 0 && defense > goodSpend * 2 ? 1 : 0;
        while (goodSpend < maxGoodSpend && goodSpend < playerState.getIntValue("goodFruit")
                && attackValue(goodSpend, badSpend) < defense) {
            goodSpend++;
        }
        while (badSpend < 2 && badSpend < playerState.getIntValue("badFruit")
                && attackValue(goodSpend, badSpend) < defense) {
            badSpend++;
        }
        if (attackValue(goodSpend, badSpend) >= defense && (goodSpend > 0 || badSpend > 0)) {
            RoleActionCommand action = RoleActionCommand.breakGuard(guardedNodeId, goodSpend, badSpend);
            if (isRushPhase(inquireData, round) && canBindBreakOrder(playerState)) {
                LOG.info("全能型 Demo Rush破令绑定 round={}, target={}, reason=敌方关隘挡住主路线，绑定 BREAK_ORDER 提高破关确定性",
                        round, guardedNodeId);
                action = action.withRushTactic("BREAK_ORDER");
            }
            return Optional.of(action);
        }
        if (shouldChipGuardBeforeForcedPass(playerState, guardedNodeId, defense, goodSpend, badSpend, round,
                opponentProfile)) {
            LOG.info("全能型 Demo 终点前削防 round={}, target={}, defense={}, goodSpend={}, badSpend={}, reason=一次失败攻坚会触发短休整，但比高防强通税更划算",
                    round, guardedNodeId, defense, goodSpend, badSpend);
            return Optional.of(RoleActionCommand.breakGuard(guardedNodeId, goodSpend, badSpend));
        }
        if (shouldUseForcedPass(playerState, round, opponentProfile)) {
            return Optional.of(RoleActionCommand.forcedPass(guardedNodeId));
        }
        return Optional.empty();
    }

    private boolean shouldUseForcedPass(JSONObject playerState, int round, OpponentProfile opponentProfile) {
        return round >= strategyTables.thresholdFor(opponentProfile, "forcedPassMinRound", 120)
                || playerState.getDoubleValue("freshness")
                >= strategyTables.thresholdFor(opponentProfile, "forcedPassMinFreshness", 78);
    }

    private boolean shouldChipGuardBeforeForcedPass(JSONObject playerState, String guardedNodeId, int defense,
                                                    int goodSpend, int badSpend, int round,
                                                    OpponentProfile opponentProfile) {
        int attackValue = attackValue(goodSpend, badSpend);
        boolean criticalLateGuard = palaceStationNodeId.equals(guardedNodeId)
                || round >= 240 && keyGuardNodes.contains(guardedNodeId);
        if (!criticalLateGuard || attackValue <= 0 || attackValue >= defense) {
            return false;
        }
        int remainingDefense = defense - attackValue;
        // 服务端单次攻坚最多接收 2 个好果和 2 个坏果；一次失败削防 + 短休整通常远低于关键关隘的强通税。
        int followUpAttackBudget = Math.min(breakGuardMaxGoodFruit(opponentProfile),
                Math.max(0, playerState.getIntValue("goodFruit") - goodSpend)) * 2
                + Math.min(2, Math.max(0, playerState.getIntValue("badFruit") - badSpend)) * 3;
        return remainingDefense <= followUpAttackBudget;
    }

    private int breakGuardMaxGoodFruit(OpponentProfile opponentProfile) {
        // 服务端 BREAK_GUARD 单次好果上限是 2；配置再激进也不能生成会被拒绝的动作。
        return Math.max(0, Math.min(2,
                strategyTables.thresholdFor(opponentProfile, "breakGuardMaxGoodFruit", 2)));
    }

    private Optional<RoleActionCommand> chooseRushTactic(JSONObject playerState, JSONObject inquireData,
                                                        String currentNodeId, int round) {
        if (!isRushPhase(inquireData, round) || playerState.getIntValue("rushTacticUsedCount") > 0) {
            return Optional.empty();
        }
        if (!moduleEnabled("rush", 81)) {
            return Optional.empty();
        }
        if (playerState.getIntValue("goodFruit") <= 0) {
            return Optional.empty();
        }
        Set<String> weatherPenalties = penalizedRouteTypes(inquireData.getJSONObject("weather"));
        OptionalInt terminalDistance = graph.distance(currentNodeId, terminalNodeId, weatherPenalties);
        boolean likelyBehind = isLikelyBehind(playerState, inquireData);
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        boolean deliveryClockTight = round >= tuning.rushComebackAdjustedClockRound(likelyBehind, opponentProfile)
                || terminalDistance.orElse(0) >= tuning.rushComebackAdjustedDistanceCost(likelyBehind,
                        opponentProfile);
        OptionalInt gateDistance = graph.distance(currentNodeId, verifyGateNodeId, weatherPenalties);
        int preGateRushThreshold = strategyTables.threshold("preGateRushSpeedMinDistance", Integer.MAX_VALUE);
        if (!playerState.getBooleanValue("verified") && !verifyGateNodeId.equals(currentNodeId)
                && gateDistance.isPresent() && gateDistance.getAsInt() >= preGateRushThreshold
                && !hasActiveMoveBuff(playerState)) {
            LOG.info("全能型 Demo Rush规划 round={}, tactic=RUSH_SPEED, distanceToGate={}, reason=未验核且宫门距离偏长，提前提速抢 S14",
                    round, gateDistance.getAsInt());
            return Optional.of(RoleActionCommand.rushSpeed());
        }
        if (playerState.getBooleanValue("verified") && !terminalNodeId.equals(currentNodeId)
                && deliveryClockTight && !hasActiveMoveBuff(playerState)) {
            LOG.info("全能型 Demo Rush规划 round={}, tactic=RUSH_SPEED, distanceToEnd={}, reason=已验核但交付距离偏长，优先提速",
                    round, terminalDistance.isPresent() ? terminalDistance.getAsInt() : -1);
            return Optional.of(RoleActionCommand.rushSpeed());
        }
        if (playerState.getDoubleValue("freshness") > 0.0D
                && playerState.getDoubleValue("freshness") < strategyTables.threshold("rushProtectFreshness", 70)) {
            LOG.info("全能型 Demo Rush规划 round={}, tactic=RUSH_PROTECT, freshness={}, reason=新鲜度偏低，优先保鲜",
                    round, playerState.getDoubleValue("freshness"));
            return Optional.of(RoleActionCommand.rushProtect());
        }
        return Optional.empty();
    }

    private boolean canBindBreakOrder(JSONObject playerState) {
        if (playerState.getIntValue("rushTacticUsedCount") > 0) {
            return false;
        }
        return playerState.getIntValue("goodFruit") > 0 || playerState.getIntValue("badFruit") > 0;
    }

    private Optional<RoleActionCommand> chooseWindowCard(JSONObject playerState, JSONObject inquireData, int round) {
        JSONArray contests = activeContests(inquireData);
        if (contests == null) {
            return Optional.empty();
        }
        for (int i = 0; i < contests.size(); i++) {
            JSONObject contest = contests.getJSONObject(i);
            if (contest == null || contest.getBooleanValue("resolved") || isSuppressedContest(contest)
                    || !contestBelongsToPlayer(contest)) {
                continue;
            }
            int deadlineRound = contest.getIntValue("deadlineRound");
            if (deadlineRound > 0 && round > deadlineRound + 1) {
                continue;
            }
            String card = policyWindowCard(contest, playerState, inquireData);
            if (!"ABSTAIN".equals(card)) {
                RoleActionCommand action = RoleActionCommand.windowCard(contest.getString("contestId"), card);
                if (shouldBindBreakOrderToWindow(contest, playerState, inquireData, round)) {
                    action = action.withRushTactic("BREAK_ORDER");
                    LOG.info("全能型 Demo 窗口破令 round={}, contestId={}, card={}, reason=Rush宫门争夺绑定 BREAK_ORDER 抢窗口点",
                            round, contest.getString("contestId"), card);
                } else {
                    LOG.info("全能型 Demo 窗口出牌 round={}, contestId={}, card={}, reason=根据资源/鲜度/关隘点选择最高可用卡",
                            round, contest.getString("contestId"), card);
                }
                return Optional.of(action);
            }
        }
        return Optional.empty();
    }

    private boolean isSuppressedContest(JSONObject contest) {
        String contestId = safeText(contest.getString("contestId"));
        String status = safeText(contest.getString("status"));
        return contestId.startsWith("SUPPRESSED:") || "SUPPRESSED".equalsIgnoreCase(status);
    }

    private boolean shouldBindBreakOrderToWindow(JSONObject contest, JSONObject playerState,
                                                JSONObject inquireData, int round) {
        return strategyTables.shouldBindBreakOrderForContest(contest.getString("contestType"))
                && isRushPhase(inquireData, round)
                && canBindBreakOrder(playerState);
    }

    private String policyWindowCard(JSONObject contest, JSONObject playerState, JSONObject inquireData) {
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        String policyCard = strategyTables.contestCardFor(opponentProfile,
                contest.getString("contestType"), contest.getIntValue("roundIndex"));
        if (shouldConserveDockWindowSpend(contest, playerState, inquireData)) {
            LOG.info("全能型 Demo 窗口保果：contestId={}, reason=画像或配置偏保守，DOCK 首拍不付费",
                    contest.getString("contestId"));
            return "ABSTAIN";
        }
        if (abstainDrawContests.contains(contest.getString("contestId"))) {
            LOG.info("全能型 Demo 窗口止损：contestId={}, reason=对手弃权仍判平，停止付费出牌",
                    contest.getString("contestId"));
            return "ABSTAIN";
        }
        if (windowAbstainDrawSeen) {
            LOG.info("全能型 Demo 窗口保果：contestId={}, reason=已识别弃牌平局型对手，后续窗口不再付首拍成本",
                    contest.getString("contestId"));
            return "ABSTAIN";
        }
        if (shouldConserveMirroredGiftDockSpend(contest, playerState, inquireData)) {
            LOG.info("全能型 Demo 窗口止损：contestId={}, reason=DOCK 窗口已出现献贡镜像平局，停止继续烧好果",
                    contest.getString("contestId"));
            return "ABSTAIN";
        }
        Optional<String> antiMirrorCard = antiMirrorWindowCard(contest, playerState, inquireData, policyCard);
        if (antiMirrorCard.isPresent()) {
            return antiMirrorCard.get();
        }
        if (hasText(policyCard)) {
            if ("ABSTAIN".equals(policyCard)) {
                return "ABSTAIN";
            }
            if (canPlayWindowCard(policyCard, playerState)) {
                return policyCard;
            }
        }
        return bestWindowCard(playerState);
    }

    private boolean shouldConserveMirroredGiftDockSpend(JSONObject contest, JSONObject playerState,
                                                       JSONObject inquireData) {
        if (!"DOCK".equals(contest.getString("contestType"))) {
            return false;
        }
        OpponentProfile profile = opponentProfile(playerState, inquireData);
        boolean mirrorSeen = mirroredGiftDockWindowSeen
                || mirroredGiftDrawCounts.getOrDefault(contest.getString("contestId"), 0) > 0;
        // 只有在画像明确偏保守时才把 DOCK 镜像平局当作省果信号；强对抗里 DOCK 通行权比好果更关键。
        return mirrorSeen && strategyTables.profileBehaviorEnabled("conserveDockWindowSpend", profile);
    }

    private Optional<String> antiMirrorWindowCard(JSONObject contest, JSONObject playerState, JSONObject inquireData,
                                                 String policyCard) {
        if (!"BING_ZHENG".equals(policyCard) || contest.getIntValue("roundIndex") < 3
                || !canPlayWindowCard("XIAN_GONG", playerState)) {
            return Optional.empty();
        }
        OpponentProfile profile = opponentProfile(playerState, inquireData);
        if (!strategyTables.profileBehaviorEnabled("counterMirroredWindow", profile)) {
            return Optional.empty();
        }
        String contestId = contest.getString("contestId");
        if (mirroredGiftDrawCounts.getOrDefault(contestId, 0) >= 2) {
            // 开局 PROCESS/DOCK 窗口常见同策略镜像：前两拍献贡平局后，对手很可能按表切兵争。
            // 献贡克兵争，继续献贡可以把纯平局变成 1 点胜，抢回关键站点节奏。
            LOG.info("全能型 Demo 窗口反镜像：contestId={}, policyCard={}, overrideCard=XIAN_GONG",
                    contestId, policyCard);
            return Optional.of("XIAN_GONG");
        }
        return Optional.empty();
    }

    private void rememberWindowRevealPatterns(JSONObject inquireData) {
        rememberActiveContestMetadata(inquireData.getJSONArray("contests"));
        rememberWindowRevealPatterns(inquireData.getJSONArray("events"));
        rememberWindowRevealPatterns(inquireData.getJSONArray("messages"));
    }

    private void rememberActiveContestMetadata(JSONArray contests) {
        if (contests == null) {
            return;
        }
        for (int i = 0; i < contests.size(); i++) {
            JSONObject contest = contests.getJSONObject(i);
            if (contest == null || !hasText(contest.getString("contestId"))) {
                continue;
            }
            contestTypesById.put(contest.getString("contestId"), safeText(contest.getString("contestType")));
        }
    }

    private void rememberWindowRevealPatterns(JSONArray entries) {
        if (entries == null) {
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            JSONObject payload = payloadOrSelf(entry);
            String contestId = payload == null ? "" : payload.getString("contestId");
            int roundIndex = payload == null ? 0 : payload.getIntValue("roundIndex");
            String revealKey = contestId + ":" + roundIndex;
            if (payload == null || !hasText(contestId) || roundIndex <= 0 || !seenWindowRevealKeys.add(revealKey)
                    || !"DRAW".equals(payload.getString("winner"))) {
                continue;
            }
            if ("XIAN_GONG".equals(payload.getString("redCard"))
                    && "XIAN_GONG".equals(payload.getString("blueCard"))) {
                mirroredGiftDrawCounts.merge(contestId, 1, Integer::sum);
                if ("DOCK".equals(contestTypesById.get(contestId))) {
                    mirroredGiftDockWindowSeen = true;
                }
            }
            if (isAbstainDraw(payload.getString("redCard"), payload.getString("blueCard"))) {
                abstainDrawContests.add(contestId);
                windowAbstainDrawSeen = true;
            }
        }
    }

    private boolean isAbstainDraw(String redCard, String blueCard) {
        return "ABSTAIN".equals(redCard) && !"ABSTAIN".equals(blueCard)
                || "ABSTAIN".equals(blueCard) && !"ABSTAIN".equals(redCard);
    }

    private Optional<RoleActionCommand> chooseSquadAction(JSONObject playerState, JSONObject inquireData, int round,
                                                         RoleActionCommand mainAction,
                                                         OpponentProfile opponentProfile) {
        if (isRushPhase(inquireData, round) || playerState.getIntValue("squadAvailable") <= 0) {
            return Optional.empty();
        }
        String currentNodeId = safeText(playerState.getString("currentNodeId"));
        String targetNodeId = playerState.getBooleanValue("verified") ? terminalNodeId : verifyGateNodeId;
        Set<String> weatherPenalties = penalizedRouteTypes(inquireData.getJSONObject("weather"));

        Optional<String> obstacle = firstRouteObstacle(currentNodeId, targetNodeId, inquireData, weatherPenalties);
        if (obstacle.isPresent() && !mainActionAlreadyHandlesObstacle(mainAction, obstacle.get())
                && playerState.getIntValue("squadAvailable") >= squadClearMinAvailable(opponentProfile)) {
            String key = squadOrderKey("SQUAD_CLEAR", obstacle.get());
            if (dispatchedSquadOrders.contains(key)) {
                return Optional.empty();
            }
            dispatchedSquadOrders.add(key);
            LOG.info("全能型 Demo 小队派遣 round={}, action=SQUAD_CLEAR, target={}, reason=主车队继续推进，小队提前清理必经障碍",
                    round, obstacle.get());
            return Optional.of(RoleActionCommand.squadClear(obstacle.get()));
        }

        if (playerState.getIntValue("squadAvailable") >= squadReinforceMinAvailable(opponentProfile)) {
            Optional<String> friendlyGuard = friendlyGuardNeedingReinforceOnRoute(currentNodeId, targetNodeId,
                    inquireData, weatherPenalties, playerState, opponentProfile);
            if (friendlyGuard.isPresent()) {
                String key = squadOrderKey("SQUAD_REINFORCE", friendlyGuard.get());
                if (dispatchedSquadOrders.contains(key)) {
                    return Optional.empty();
                }
                dispatchedSquadOrders.add(key);
                LOG.info("全能型 Demo 小队派遣 round={}, action=SQUAD_REINFORCE, target={}, reason=己方低防关隘被对手逼近，优先补强防线",
                        round, friendlyGuard.get());
                return Optional.of(RoleActionCommand.squadReinforce(friendlyGuard.get()));
            }
        }

        if (playerState.getIntValue("squadAvailable") >= squadWeakenMinAvailable(opponentProfile)) {
            Optional<String> enemyGuard = enemyGuardOnRoute(currentNodeId, targetNodeId, inquireData, weatherPenalties,
                    playerTeam(playerState));
            if (enemyGuard.isPresent() && !enemyGuard.get().equals(mainAction.getTargetNodeId())) {
                String key = squadOrderKey("SQUAD_WEAKEN", enemyGuard.get());
                if (dispatchedSquadOrders.contains(key)) {
                    return Optional.empty();
                }
                dispatchedSquadOrders.add(key);
                LOG.info("全能型 Demo 小队派遣 round={}, action=SQUAD_WEAKEN, target={}, reason=削弱敌方关隘，为后续破关降成本",
                        round, enemyGuard.get());
                return Optional.of(RoleActionCommand.squadWeaken(enemyGuard.get()));
            }
        }

        Optional<String> scoutTarget = nextScoutTarget(currentNodeId, weatherPenalties, playerState);
        if (scoutTarget.isPresent()) {
            locallyScoutedNodes.add(scoutTarget.get());
            LOG.info("全能型 Demo 小队派遣 round={}, action=SQUAD_SCOUT, target={}, reason=侦查关键节点的障碍/资源/关隘信息",
                    round, scoutTarget.get());
            return Optional.of(RoleActionCommand.squadScout(scoutTarget.get()));
        }
        return Optional.empty();
    }

    private boolean mainActionAlreadyHandlesObstacle(RoleActionCommand mainAction, String obstacleNodeId) {
        return obstacleNodeId.equals(mainAction.getTargetNodeId())
                && ("CLEAR".equals(mainAction.getAction()) || "FORCED_PASS".equals(mainAction.getAction()));
    }

    private int squadClearMinAvailable(OpponentProfile opponentProfile) {
        return Math.max(2, strategyTables.thresholdFor(opponentProfile, "squadClearMinAvailable", 2));
    }

    private int squadWeakenMinAvailable(OpponentProfile opponentProfile) {
        return Math.max(1, strategyTables.thresholdFor(opponentProfile, "squadWeakenMinAvailable", 2));
    }

    private int squadReinforceMinAvailable(OpponentProfile opponentProfile) {
        return Math.max(1, strategyTables.thresholdFor(opponentProfile, "squadReinforceMinAvailable", 2));
    }

    private RoleActionCommand moveOrClearToward(int round, JSONObject playerState, JSONObject inquireData,
                                                String currentNodeId, String targetNodeId,
                                                Set<String> weatherPenalties,
                                                String moveReason, String waitReason,
                                                OpponentProfile opponentProfile) {
        Optional<String> nextHop = graph.nextHop(currentNodeId, targetNodeId, weatherPenalties);
        if (nextHop.isPresent()) {
            return moveOrHoldForPredictedGuard(round, playerState, inquireData, currentNodeId, nextHop.get(),
                    targetNodeId, weatherPenalties, opponentProfile, moveReason);
        }

        // 默认地图会把 S11 等必经点设为障碍；没有可达路线时，先推进到障碍前并清障。
        return graph.nextHopAllowingBlocked(currentNodeId, targetNodeId, weatherPenalties)
                .map(next -> {
                    if (graph.isBlocked(next)) {
                        if (shouldUseObstacleForcedPass(playerState, round, opponentProfile)) {
                            return decision(round, playerState, RoleActionCommand.forcedPass(next),
                                    "目标路线被道路障碍阻断，配置允许以强制通行抢节奏");
                        }
                        return decision(round, playerState, RoleActionCommand.clearObstacle(next),
                                "目标路线被障碍阻断，先清理相邻障碍点");
                    }
                    return decision(round, playerState, RoleActionCommand.moveTo(next),
                            moveReason + "，前方有障碍，先推进到清障点");
                })
                .orElseGet(() -> decision(round, playerState, RoleActionCommand.waitAction(), waitReason));
    }

    private RoleActionCommand moveOrHoldForPredictedGuard(int round, JSONObject playerState, JSONObject inquireData,
                                                          String currentNodeId, String nextHop, String targetNodeId,
                                                          Set<String> weatherPenalties,
                                                          OpponentProfile opponentProfile, String moveReason) {
        Optional<RoleActionCommand> predictedGuardHold = choosePredictedGuardHold(playerState, currentNodeId,
                nextHop, targetNodeId, weatherPenalties, round, opponentProfile, inquireData);
        if (predictedGuardHold.isPresent()) {
            return decision(round, playerState, predictedGuardHold.get(),
                    "下一跳大概率即将被对手设卡，留在当前节点等待可攻坚窗口");
        }
        return decision(round, playerState, RoleActionCommand.moveTo(nextHop), moveReason);
    }

    private Optional<RoleActionCommand> choosePredictedGuardHold(JSONObject playerState, String currentNodeId,
                                                                String nextHop, String targetNodeId,
                                                                Set<String> weatherPenalties, int round,
                                                                OpponentProfile opponentProfile,
                                                                JSONObject inquireData) {
        if (!moduleEnabled("guard", 61) || round < strategyTables.threshold("predictedGuardHoldMinRound", 180)
                || !hasText(currentNodeId) || !hasText(nextHop)
                || playerState.getIntValue("goodFruit") + playerState.getIntValue("badFruit") <= 0) {
            return Optional.empty();
        }
        if (isEnemyGuard(nodeById(inquireData.getJSONArray("nodes"), nextHop).orElse(null), playerTeam(playerState))) {
            return Optional.empty();
        }
        String holdKey = currentNodeId + "->" + nextHop;
        int startedRound = predictedGuardHoldStartRounds.getOrDefault(holdKey, round);
        int maxHoldRounds = strategyTables.thresholdFor(opponentProfile, "predictedGuardHoldMaxRound", 70);
        if (round - startedRound > maxHoldRounds) {
            predictedGuardHoldStartRounds.remove(holdKey);
            return Optional.empty();
        }
        if (!isLikelyGuardBottleneck(currentNodeId, nextHop, targetNodeId, weatherPenalties)) {
            return Optional.empty();
        }
        if (!opponentLikelyToSetGuardOnNextHop(playerState, nextHop, weatherPenalties, opponentProfile,
                inquireData)) {
            predictedGuardHoldStartRounds.remove(holdKey);
            return Optional.empty();
        }
        predictedGuardHoldStartRounds.putIfAbsent(holdKey, round);
        // 服务端 MOVING 态禁止 BREAK_GUARD/FORCED_PASS；在边上被设卡会丢失主动作权限，所以宁可在相邻点等 guard 成型。
        return Optional.of(RoleActionCommand.waitAction());
    }

    private boolean isLikelyGuardBottleneck(String currentNodeId, String nextHop, String targetNodeId,
                                            Set<String> weatherPenalties) {
        if (keyGuardNodes.contains(nextHop)) {
            return true;
        }
        Optional<String> detour = graph.nextHopAvoiding(currentNodeId, targetNodeId, weatherPenalties,
                Set.of(nextHop));
        if (detour.isEmpty() || nextHop.equals(detour.get())) {
            return false;
        }
        OptionalInt directAfterNext = graph.distanceAllowingBlocked(nextHop, targetNodeId, weatherPenalties);
        OptionalInt detourAfterNext = graph.distanceAllowingBlocked(detour.get(), targetNodeId, weatherPenalties);
        int bottleneckPenalty = strategyTables.threshold("predictedGuardBottleneckPenalty", 24);
        return directAfterNext.isPresent() && detourAfterNext.isPresent()
                && detourAfterNext.getAsInt() - directAfterNext.getAsInt() >= bottleneckPenalty;
    }

    private boolean opponentLikelyToSetGuardOnNextHop(JSONObject playerState, String nextHop,
                                                      Set<String> weatherPenalties,
                                                      OpponentProfile opponentProfile, JSONObject inquireData) {
        Optional<JSONObject> opponent = opponentPlayer(playerState, inquireData);
        if (opponent.isEmpty() || opponent.get().getBooleanValue("delivered")
                || !opponentHasGuardCapacity(opponent.get(), opponentProfile)) {
            return false;
        }
        String opponentCurrent = safeText(opponent.get().getString("currentNodeId"));
        String opponentNext = safeText(opponent.get().getString("nextNodeId"));
        if (!nextHop.equals(opponentCurrent) && !nextHop.equals(opponentNext)) {
            return false;
        }
        String selfCurrent = safeText(playerState.getString("currentNodeId"));
        if (nextHop.equals(opponentNext) && selfCurrent.equals(opponentCurrent)
                && opponent.get().getDoubleValue("progress") > 0.0D) {
            return true;
        }
        if (nextHop.equals(opponentCurrent) && !"MOVING".equals(opponent.get().getString("state"))) {
            return true;
        }
        OptionalInt selfEdge = graph.distance(playerState.getString("currentNodeId"), nextHop, weatherPenalties);
        OptionalInt opponentEta = projectedDistanceToNode(opponent.get(), nextHop, weatherPenalties);
        int slack = strategyTables.thresholdFor(opponentProfile, "predictedGuardArrivalSlack", 12);
        return selfEdge.isPresent() && opponentEta.isPresent()
                && opponentEta.getAsInt() <= selfEdge.getAsInt() + slack;
    }

    private boolean opponentHasGuardCapacity(JSONObject opponent, OpponentProfile opponentProfile) {
        return opponent.getIntValue("guardActionPoint") > 0
                || opponentProfile == OpponentProfile.COMBAT_CONTROLLER
                || opponentProfile == OpponentProfile.ADVANCED_FULL_RULES
                || opponentProfile == OpponentProfile.CHAMPION
                || opponentProfile == OpponentProfile.WATER_TASK_RACER
                || isHighRuleWaterTaskRunner(opponent, opponentProfile);
    }

    private boolean isHighRuleWaterTaskRunner(JSONObject opponent, OpponentProfile opponentProfile) {
        int taskScore = opponent.getIntValue("taskScore");
        if (taskScore < strategyTables.thresholdFor(opponentProfile, "predictedGuardTaskScore", 90)) {
            return false;
        }
        if (opponent.getIntValue("waterRounds")
                >= strategyTables.thresholdFor(opponentProfile, "predictedGuardWaterRounds", 30)) {
            return true;
        }
        String routeSignal = (firstText(opponent, "mainRoute", "routeType", "currentRouteType")
                + "|" + firstText(opponent, "routeTaskScore")).toUpperCase(Locale.ROOT);
        return routeSignal.contains("WATER");
    }

    private boolean shouldUseObstacleForcedPass(JSONObject playerState, int round, OpponentProfile opponentProfile) {
        return round >= strategyTables.thresholdFor(opponentProfile, "obstacleForcedPassMinRound", 999)
                || playerState.getDoubleValue("freshness")
                >= strategyTables.thresholdFor(opponentProfile, "obstacleForcedPassMinFreshness", 101);
    }

    private Optional<RoleActionCommand> usefulResourceUse(JSONObject playerState, JSONObject inquireData,
                                                         Set<String> weatherPenalties, String currentNodeId,
                                                         int round) {
        JSONObject resources = playerState.getJSONObject("resources");
        double freshness = playerState.getDoubleValue("freshness");
        if (resourceCount(resources, "ICE_BOX") > 0 && shouldUseIceBoxBeforeMoving(playerState, freshness)) {
            return Optional.of(RoleActionCommand.useResource("ICE_BOX"));
        }
        // INTEL 会占用主动作窗口，默认保守关闭；打开后用于给近距离关键读条点提前挂探路标记。
        if (resourceCount(resources, "INTEL") > 0 && round >= strategyTables.threshold("intelUseMinRound", 999)) {
            Optional<String> scoutTarget = nextIntelScoutTarget(currentNodeId, weatherPenalties, playerState);
            if (scoutTarget.isPresent()) {
                locallyScoutedNodes.add(scoutTarget.get());
                return Optional.of(RoleActionCommand.useResource("INTEL", scoutTarget.get()));
            }
        }
        if (resourceCount(resources, "FAST_HORSE") > 0 && !hasActiveMoveBuff(playerState)
                && !shouldReserveClaimTaskFuel("FAST_HORSE", playerState, inquireData, weatherPenalties)) {
            return Optional.of(RoleActionCommand.useResource("FAST_HORSE"));
        }
        if (resourceCount(resources, "SHORT_HORSE") > 0 && !hasActiveMoveBuff(playerState)
                && !shouldReserveClaimTaskFuel("SHORT_HORSE", playerState, inquireData, weatherPenalties)) {
            return Optional.of(RoleActionCommand.useResource("SHORT_HORSE"));
        }
        return Optional.empty();
    }

    private Optional<String> nextIntelScoutTarget(String currentNodeId, Set<String> weatherPenalties,
                                                  JSONObject playerState) {
        int maxDistance = strategyTables.threshold("intelScoutMaxDistance", 15);
        JSONArray scouted = playerState.getJSONArray("scoutedNodeIds");
        for (String nodeId : scoutPriorityNodes) {
            if (nodeId.equals(currentNodeId) || locallyScoutedNodes.contains(nodeId)
                    || arrayContains(scouted, nodeId)) {
                continue;
            }
            OptionalInt distance = graph.distance(currentNodeId, nodeId, weatherPenalties);
            if (distance.isPresent() && distance.getAsInt() <= maxDistance) {
                return Optional.of(nodeId);
            }
        }
        return Optional.empty();
    }

    private boolean shouldUseIceBoxBeforeMoving(JSONObject playerState, double freshness) {
        if (freshness <= 0.0D) {
            return false;
        }
        if (freshness <= tuning.freshDeliveryAdjustedThreshold("iceBoxUseFreshness",
                (int) ICE_BOX_FRESHNESS_THRESHOLD)) {
            return true;
        }
        // ICE_BOX at S15 is ignored by the current server, but S14 after verify is safe.
        // Before the final leg, one extra tick is usually worth far less than 5-10 freshness score.
        return playerState.getBooleanValue("verified")
                && verifyGateNodeId.equals(safeText(playerState.getString("currentNodeId")))
                && freshness <= tuning.freshDeliveryAdjustedThreshold("finalLegIceBoxUseFreshness",
                        (int) FINAL_LEG_ICE_BOX_FRESHNESS_THRESHOLD);
    }

    private boolean shouldReserveClaimTaskFuel(String resourceType, JSONObject playerState, JSONObject inquireData,
                                               Set<String> weatherPenalties) {
        if (!CLAIM_TASK_FUEL_TYPES.contains(resourceType)) {
            return false;
        }
        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null) {
            return false;
        }
        String currentNodeId = safeText(playerState.getString("currentNodeId"));
        if (!hasText(currentNodeId)) {
            return false;
        }
        int round = inquireData.getIntValue("round");
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (!isReachableClaimTaskFuelTarget(resourceType, task, currentNodeId, round, playerState, inquireData,
                    weatherPenalties)) {
                continue;
            }
            // CLAIM_TASK 的真实资源门槛在部分服务端 inquire 里不展开；保留一份马/船燃料，
            // 能把“先拿资源、后换分”的任务从 RESOURCE_NOT_ENOUGH 变成确定得分。
            LOG.info("全能型 Demo 保留任务燃料 round={}, resourceType={}, taskId={}, taskNode={}, reason=可达 CLAIM_TASK 需要燃料换分",
                    round, resourceType, task.getString("taskId"), task.getString("nodeId"));
            return true;
        }
        return false;
    }

    private boolean isReachableClaimTaskFuelTarget(String resourceType, JSONObject task, String currentNodeId, int round,
                                                  JSONObject playerState, JSONObject inquireData,
                                                  Set<String> weatherPenalties) {
        if (task == null || !"CLAIM_TASK".equals(task.getString("processType"))
                || !task.getBooleanValue("active") || task.getBooleanValue("completed")
                || task.getBooleanValue("failed")) {
            return false;
        }
        String taskId = task.getString("taskId");
        if (hasText(taskId) && abandonedTasks.contains(taskId)) {
            return false;
        }
        String taskNodeId = task.getString("nodeId");
        if (!hasText(taskNodeId) || currentNodeId.equals(taskNodeId)) {
            return false;
        }
        if (!hasRequiredFreshness(task, playerState)) {
            return false;
        }
        int score = task.getIntValue("score");
        if (score < 20) {
            return false;
        }
        OptionalInt toTask = graph.distance(currentNodeId, taskNodeId, weatherPenalties);
        if (toTask.isEmpty()) {
            return false;
        }
        if (opponentLikelyCompletesTaskFirst(task, toTask.getAsInt(), round, playerState, inquireData,
                weatherPenalties)) {
            return shouldReserveFuelForClaimTaskCluster(resourceType, task, currentNodeId, round, playerState,
                    inquireData, weatherPenalties);
        }
        int processRound = Math.max(1, task.getIntValue("processRound"));
        int expireRound = task.getIntValue("expireRound");
        return expireRound <= 0 || round + toTask.getAsInt() + processRound <= expireRound;
    }

    private boolean shouldReserveFuelForClaimTaskCluster(String resourceType, JSONObject task, String currentNodeId,
                                                         int round, JSONObject playerState, JSONObject inquireData,
                                                         Set<String> weatherPenalties) {
        OpponentProfile profile = opponentProfile(playerState, inquireData);
        if (!strategyTables.profileBehaviorEnabled("taskRacePressure", profile)
                && !strategyTables.profileBehaviorEnabled("championWaterTaskChain", profile)
                && !strategyTables.profileBehaviorEnabled("claimTaskFuelClusterReserve", profile)) {
            return false;
        }
        if (playerState.getIntValue("taskScore") < strategyTables.thresholdFor(profile,
                "claimTaskFuelClusterMinTaskScore", 90)) {
            return false;
        }
        if (round > strategyTables.thresholdFor(profile, "claimTaskFuelClusterMaxRound", 260)
                || task.getIntValue("score") < strategyTables.thresholdFor(profile,
                "claimTaskFuelClusterMinScore", 30)) {
            return false;
        }
        JSONObject resources = playerState.getJSONObject("resources");
        if (resourceCount(resources, resourceType) != 1 || totalClaimTaskFuelCount(resources) != 1) {
            return false;
        }
        String taskNodeId = task.getString("nodeId");
        OptionalInt toTask = graph.distance(currentNodeId, taskNodeId, weatherPenalties);
        if (toTask.isEmpty() || toTask.getAsInt() > strategyTables.thresholdFor(profile,
                "claimTaskFuelClusterMaxDistance", 70)) {
            return false;
        }
        LOG.info("全能型 Demo 保留最后任务燃料 round={}, resourceType={}, taskId={}, taskNode={}, reason=对手已抢当前领取任务，但中局同类换乘任务可能继续刷新",
                round, resourceType, task.getString("taskId"), taskNodeId);
        return true;
    }

    private Optional<RoleActionCommand> claimCurrentResource(String currentNodeId, JSONObject playerState,
                                                            JSONObject inquireData) {
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        return bestResourceAt(currentNodeId, inquireData.getJSONArray("nodes"), opponentProfile)
                .filter(resource -> resourceValue(resource, opponentProfile) >= minResourceClaimValue())
                .filter(resource -> shouldClaimCurrentResource(currentNodeId, resource, playerState, inquireData))
                .filter(resource -> !abandonedClaims.contains(resourceClaimKey(currentNodeId, resource)))
                .map(resource -> {
                    lastClaimResourceKey = resourceClaimKey(currentNodeId, resource);
                    return RoleActionCommand.claimResource(currentNodeId, resource);
                });
    }

    private Optional<RoleActionCommand> claimTaskFuelBeforeSlackStationTask(String currentNodeId,
                                                                            JSONObject playerState,
                                                                            JSONObject inquireData,
                                                                            Set<String> weatherPenalties) {
        if (hasClaimTaskFuel(playerState) || !hasSlackCurrentTask(currentNodeId, playerState, inquireData)) {
            return Optional.empty();
        }
        Optional<String> fuel = bestClaimTaskFuelAt(currentNodeId, inquireData.getJSONArray("nodes"));
        if (fuel.isEmpty()) {
            return Optional.empty();
        }
        String resourceType = fuel.get();
        String claimKey = resourceClaimKey(currentNodeId, resourceType);
        if (abandonedClaims.contains(claimKey)
                || !shouldClaimCurrentResource(currentNodeId, resourceType, playerState, inquireData)) {
            return Optional.empty();
        }
        // 早期水路/驿站任务经常是“当前 30 分任务 + 下一段马类 CLAIM_TASK”的组合。
        // 当前任务过期还远时，先锁住燃料比立刻读条更抗资源竞速策略。
        lastClaimResourceKey = claimKey;
        LOG.info("全能型 Demo 先抢任务燃料 round={}, node={}, resource={}, reason=当前任务过期宽裕，燃料会放大后续任务链胜率",
                inquireData.getIntValue("round"), currentNodeId, resourceType);
        return Optional.of(RoleActionCommand.claimResource(currentNodeId, resourceType));
    }

    private Optional<String> bestClaimTaskFuelAt(String nodeId, JSONArray nodes) {
        Optional<JSONObject> node = nodeById(nodes, nodeId);
        if (node.isEmpty()) {
            return Optional.empty();
        }
        JSONObject stock = node.get().getJSONObject("resourceStock");
        if (stock == null || stock.isEmpty()) {
            return Optional.empty();
        }
        String bestResource = "";
        int bestValue = Integer.MIN_VALUE;
        for (String resourceType : CLAIM_TASK_FUEL_TYPES) {
            if (stock.getIntValue(resourceType) <= 0) {
                continue;
            }
            int value = resourceValue(resourceType);
            if (value > bestValue) {
                bestResource = resourceType;
                bestValue = value;
            }
        }
        return hasText(bestResource) ? Optional.of(bestResource) : Optional.empty();
    }

    private boolean hasSlackCurrentTask(String currentNodeId, JSONObject playerState, JSONObject inquireData) {
        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null) {
            return false;
        }
        int round = inquireData.getIntValue("round");
        int fuelClaimSlack = strategyTables.threshold("preTaskFuelClaimSlackRound", 8);
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (!isLowRiskCurrentTask(task, currentNodeId, round, playerState, opponentProfile)) {
                continue;
            }
            if (hasOpponentAtNode(inquireData, playerState.getIntValue("playerId"), currentNodeId)) {
                return false;
            }
            int expireRound = task.getIntValue("expireRound");
            int processRound = Math.max(1, task.getIntValue("processRound"));
            if (expireRound <= 0 || expireRound - round >= processRound + fuelClaimSlack) {
                return true;
            }
        }
        return false;
    }

    private boolean hasOpponentAtNode(JSONObject inquireData, int selfPlayerId, String currentNodeId) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return false;
        }
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == selfPlayerId
                    || player.getIntValue("playerId") == playerId || player.getBooleanValue("delivered")
                    || player.getBooleanValue("retired")) {
                continue;
            }
            if (currentNodeId.equals(safeText(player.getString("currentNodeId")))) {
                return true;
            }
        }
        return false;
    }

    private boolean shouldClaimCurrentResource(String currentNodeId, String resourceType, JSONObject playerState,
                                               JSONObject inquireData) {
        int round = inquireData.getIntValue("round");
        if (palaceStationNodeId.equals(currentNodeId)
                && round >= strategyTables.threshold("palaceWindowFuelSkipRound", 360)
                && isWindowFuelResource(resourceType)) {
            return false;
        }
        if (isWindowFuelResource(resourceType)) {
            return hasActionableContest(inquireData)
                    || hasKnownEnemyGuard(inquireData, playerTeam(playerState))
                    || !moveBlockedGuardNodes.isEmpty();
        }
        return true;
    }

    private boolean isWindowFuelResource(String resourceType) {
        return "PASS_TOKEN".equals(resourceType) || "OFFICIAL_PERMIT".equals(resourceType);
    }

    private Optional<RoleActionCommand> claimCurrentTask(String currentNodeId, JSONObject playerState,
                                                        JSONObject inquireData) {
        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null) {
            return Optional.empty();
        }
        int round = inquireData.getIntValue("round");
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (isLowRiskCurrentTask(task, currentNodeId, round, playerState, opponentProfile)) {
                String taskId = task.getString("taskId");
                if (hasText(taskId) && !abandonedTasks.contains(taskId)) {
                    if (shouldSkipCurrentTaskForChampionWaterTempo(task, currentNodeId, round, playerState,
                            inquireData)) {
                        continue;
                    }
                    if (shouldSkipLateContestedPalaceTask(task, currentNodeId, round, playerState, inquireData)) {
                        continue;
                    }
                    if (shouldProtectTempoInsteadOfCurrentTask(task, currentNodeId, round, playerState,
                            inquireData)) {
                        continue;
                    }
                    if (resourceBlockedTasks.contains(taskId) && !hasClaimTaskFuel(playerState)) {
                        continue;
                    }
                    resourceBlockedTasks.remove(taskId);
                    lastClaimTaskId = taskId;
                    lastClaimTaskRound = round;
                    return Optional.of(RoleActionCommand.claimTask(taskId));
                }
            }
        }
        return Optional.empty();
    }

    private boolean shouldPrioritizeProcessForChampionWaterTempo(String currentNodeId, JSONObject playerState,
                                                                 JSONObject inquireData, int round) {
        if (!isProcessStation(currentNodeId) || processedStations.contains(currentNodeId)
                || skippedProcessStations.contains(currentNodeId)) {
            return false;
        }
        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null) {
            return false;
        }
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (isLowRiskCurrentTask(task, currentNodeId, round, playerState, opponentProfile)
                    && shouldSkipCurrentTaskForChampionWaterTempo(task, currentNodeId, round, playerState,
                    inquireData)) {
                championWaterTempoLockNodeId = currentNodeId;
                championWaterTempoLockUntilRound = Math.max(championWaterTempoLockUntilRound,
                        round + strategyTables.threshold("championWaterTempoLockRounds", 90));
                LOG.info("全能型 Demo 高阶水路节奏保护 round={}, node={}, taskId={}, reason=脚下低值水路任务会拖慢出码头，先 PROCESS 抢后续水路任务链",
                        round, currentNodeId, task.getString("taskId"));
                return true;
            }
        }
        return false;
    }

    private Optional<RoleActionCommand> chooseChampionWaterTempoCorridorHop(String currentNodeId,
                                                                             String targetNodeId,
                                                                             JSONObject playerState,
                                                                             JSONObject inquireData,
                                                                             Set<String> weatherPenalties,
                                                                             int round) {
        if (!isChampionWaterTempoLockActive(currentNodeId, round)
                || !processedStations.contains(currentNodeId)
                || playerState.getBooleanValue("verified")) {
            return Optional.empty();
        }
        Optional<String> nextHop = nextWaterCorridorHop(currentNodeId, targetNodeId, inquireData, weatherPenalties);
        if (nextHop.isPresent()) {
            championWaterTempoLockUntilRound = 0;
            championWaterTempoLockNodeId = "";
            return Optional.of(RoleActionCommand.moveTo(nextHop.get()));
        }
        return Optional.empty();
    }

    private boolean isChampionWaterTempoLockActive(String currentNodeId, int round) {
        return hasText(championWaterTempoLockNodeId)
                && round <= championWaterTempoLockUntilRound
                && championWaterTempoLockNodeId.equals(currentNodeId);
    }

    private Optional<String> nextWaterCorridorHop(String currentNodeId, String targetNodeId, JSONObject inquireData,
                                                  Set<String> weatherPenalties) {
        JSONArray nodes = inquireData == null ? null : inquireData.getJSONArray("nodes");
        if (nodes == null || nodes.isEmpty()) {
            return Optional.empty();
        }
        String bestNodeId = "";
        int bestTotalCost = Integer.MAX_VALUE;
        int bestToCost = Integer.MAX_VALUE;
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if (node == null) {
                continue;
            }
            String nodeId = safeText(node.getString("nodeId"));
            if (!hasText(nodeId) || currentNodeId.equals(nodeId)
                    || !isWaterCorridorProcessNode(inquireData, nodeId)) {
                continue;
            }
            OptionalInt toNode = graph.distance(currentNodeId, nodeId, weatherPenalties);
            OptionalInt fromNode = graph.distanceAllowingBlocked(nodeId, targetNodeId, weatherPenalties);
            if (toNode.isEmpty() || fromNode.isEmpty()) {
                continue;
            }
            int totalCost = toNode.getAsInt() + fromNode.getAsInt();
            if (totalCost < bestTotalCost || totalCost == bestTotalCost && toNode.getAsInt() < bestToCost) {
                bestNodeId = nodeId;
                bestTotalCost = totalCost;
                bestToCost = toNode.getAsInt();
            }
        }
        if (!hasText(bestNodeId)) {
            return Optional.empty();
        }
        Optional<String> nextHop = graph.nextHop(currentNodeId, bestNodeId, weatherPenalties);
        if (nextHop.isPresent()) {
            LOG.info("全能型 Demo 高阶水路走廊锁定 currentNode={}, corridorNode={}, nextHop={}, totalCost={}",
                    currentNodeId, bestNodeId, nextHop.get(), bestTotalCost);
        }
        return nextHop;
    }

    private boolean shouldSkipCurrentTaskForChampionWaterTempo(JSONObject task, String currentNodeId, int round,
                                                               JSONObject playerState, JSONObject inquireData) {
        OpponentProfile profile = opponentProfile(playerState, inquireData);
        if (!strategyTables.profileBehaviorEnabled("waterTempoProtection", profile)) {
            return false;
        }
        if (!hasObservedAdvancedTempoPressure(playerState, inquireData)) {
            return false;
        }
        if (playerState.getBooleanValue("verified") || palaceStationNodeId.equals(currentNodeId)) {
            return false;
        }
        if (playerState.getIntValue("taskScore") >= strategyTables.threshold("championWaterTaskChainTargetScore",
                180)) {
            return false;
        }
        if (hasOpponentAtNode(inquireData, playerState.getIntValue("playerId"), currentNodeId)
                && !isChampionWaterTempoLockActive(currentNodeId, round)) {
            return false;
        }
        if (!isDockBoardProcessNode(inquireData, currentNodeId)) {
            return false;
        }
        int maxScore = strategyTables.threshold("championWaterTempoSkipTaskMaxScore", 30);
        if (task == null || task.getIntValue("score") > maxScore) {
            return false;
        }
        String processType = safeText(task.getString("processType")).toUpperCase(Locale.ROOT);
        return "CLAIM_TASK".equals(processType) || isTaskChainRouteContext(task, inquireData, currentNodeId);
    }

    private boolean isWaterCorridorProcessNode(JSONObject inquireData, String nodeId) {
        Optional<JSONObject> node = nodeById(inquireData == null ? null : inquireData.getJSONArray("nodes"), nodeId);
        if (node.isEmpty()) {
            return false;
        }
        String nodeType = firstText(node.get(), "nodeType", "type").toUpperCase(Locale.ROOT);
        String processType = safeText(node.get().getString("processType")).toUpperCase(Locale.ROOT);
        return nodeType.contains("WATER") || nodeType.contains("DOCK")
                || "BOARD".equals(processType) || "WATER_TRANSFER".equals(processType);
    }

    private boolean isDockBoardProcessNode(JSONObject inquireData, String nodeId) {
        Optional<JSONObject> node = nodeById(inquireData == null ? null : inquireData.getJSONArray("nodes"), nodeId);
        if (node.isEmpty()) {
            return false;
        }
        String nodeType = firstText(node.get(), "nodeType", "type").toUpperCase(Locale.ROOT);
        String processType = safeText(node.get().getString("processType")).toUpperCase(Locale.ROOT);
        return nodeType.contains("DOCK") || "BOARD".equals(processType);
    }

    private boolean shouldProtectTempoInsteadOfCurrentTask(JSONObject task, String currentNodeId, int round,
                                                           JSONObject playerState, JSONObject inquireData) {
        OpponentProfile profile = opponentProfile(playerState, inquireData);
        if (!strategyTables.profileBehaviorEnabled("protectTempoInsteadOfCurrentTask", profile)) {
            return false;
        }
        if (palaceStationNodeId.equals(currentNodeId)) {
            return false;
        }
        if (playerState.getBooleanValue("verified")) {
            return false;
        }
        int taskScoreLine = strategyTables.threshold("mediumOpponentTaskStopScore", 120);
        if (playerState.getIntValue("taskScore") < taskScoreLine) {
            return false;
        }
        int roundLine = strategyTables.threshold("mediumOpponentTaskStopRound", 300);
        int freshnessLine = strategyTables.threshold("mediumOpponentTaskStopFreshness", 84);
        if (round < roundLine && playerState.getDoubleValue("freshness") > freshnessLine) {
            return false;
        }
        // 任务竞速或对抗控制型对手通常以稳定交付和少量任务取胜；己方已到任务安全线后，
        // 晚段脚下任务会消耗读条和鲜度，收益常低于尽快完成 PROCESS/验核/交付。
        LOG.info("全能型 Demo 跳过晚段当前任务。round={}, taskId={}, node={}, taskScore={}, freshness={}, opponentProfile={}, reason=任务分已达安全线，对中等任务/设卡对手优先保鲜与交付节奏",
                round, task.getString("taskId"), currentNodeId, playerState.getIntValue("taskScore"),
                playerState.getDoubleValue("freshness"), profile);
        return true;
    }

    private boolean shouldSkipLateContestedPalaceTask(JSONObject task, String currentNodeId, int round,
                                                      JSONObject playerState, JSONObject inquireData) {
        if (!palaceStationNodeId.equals(currentNodeId) || processedStations.contains(currentNodeId)) {
            return false;
        }
        if (task.getIntValue("score") > 15) {
            return false;
        }
        int expireRound = task.getIntValue("expireRound");
        int processRound = Math.max(1, task.getIntValue("processRound"));
        if (expireRound <= 0 || expireRound - round > processRound + 8) {
            return false;
        }
        if (playerState.getIntValue("taskScore") >= strategyTables.threshold("latePalaceSkipTaskScore", 75)) {
            // 宫前站点后面只剩宫门和交付；任务分已进入高档位后，临期 15 分任务的窗口/休整风险通常高于收益。
            LOG.info("全能型 Demo 跳过终点前低收益任务。round={}, taskId={}, score={}, taskScore={}, expireRound={}, reason=已达到任务分安全线，优先处理宫前站点保交付节奏",
                    round, task.getString("taskId"), task.getIntValue("score"),
                    playerState.getIntValue("taskScore"), expireRound);
            return true;
        }
        OptionalInt readyOpponentTaskScore = readyOpponentTaskScoreAtNode(inquireData,
                playerState.getIntValue("playerId"), currentNodeId);
        if (readyOpponentTaskScore.isEmpty()) {
            return false;
        }
        // 宫前站点后面只剩验核和终点。临期 15 分任务一旦触发三拍平局，损失的时间通常高过任务收益。
        LOG.info("全能型 Demo 跳过终点前临期低分任务。round={}, taskId={}, score={}, opponentTaskScore={}, expireRound={}, reason=对手同站可争夺，优先处理宫前站点保交付节奏",
                round, task.getString("taskId"), task.getIntValue("score"),
                readyOpponentTaskScore.getAsInt(), expireRound);
        return true;
    }

    private OptionalInt readyOpponentTaskScoreAtNode(JSONObject inquireData, int selfPlayerId, String currentNodeId) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return OptionalInt.empty();
        }
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == selfPlayerId
                    || player.getIntValue("playerId") == playerId || player.getBooleanValue("delivered")) {
                continue;
            }
            String state = player.getString("state");
            if (isBusy(state) || !currentNodeId.equals(safeText(player.getString("currentNodeId")))) {
                continue;
            }
            if (canPlayWindowCard("BING_ZHENG", player)
                    || canPlayWindowCard("QIANG_XING", player)
                    || canPlayWindowCard("YAN_DIE", player)
                    || canPlayWindowCard("XIAN_GONG", player)) {
                return OptionalInt.of(Math.max(0, player.getIntValue("taskScore")));
            }
        }
        return OptionalInt.empty();
    }

    private Optional<String> nextHopTowardUsefulResource(String currentNodeId, String targetNodeId,
                                                        JSONObject playerState, JSONObject inquireData,
                                                        Set<String> weatherPenalties) {
        JSONArray nodes = inquireData.getJSONArray("nodes");
        if (nodes == null) {
            return Optional.empty();
        }
        OptionalInt direct = graph.distance(currentNodeId, targetNodeId, weatherPenalties);
        if (direct.isEmpty()) {
            direct = graph.distanceAllowingBlocked(currentNodeId, targetNodeId, weatherPenalties);
        }
        if (direct.isEmpty()) {
            return Optional.empty();
        }

        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        String bestNodeId = null;
        int bestValue = 0;
        int bestTotalCost = Integer.MAX_VALUE;
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if (node == null) {
                continue;
            }
            String nodeId = node.getString("nodeId");
            if (!hasText(nodeId) || nodeId.equals(currentNodeId) || nodeId.equals(terminalNodeId)) {
                continue;
            }
            Optional<String> resource = bestResourceAt(nodeId, nodes, opponentProfile);
            if (resource.isEmpty()) {
                continue;
            }
            if (abandonedClaims.contains(resourceClaimKey(nodeId, resource.get()))) {
                continue;
            }
            if (!shouldClaimCurrentResource(nodeId, resource.get(), playerState, inquireData)) {
                continue;
            }
            int value = tuning.resourceControlAdjustedValue(resource.get(), opponentProfile);
            if (value < strategyTables.thresholdFor(opponentProfile, "remoteResourceMinValue", 70)) {
                continue;
            }
            OptionalInt toResource = graph.distance(currentNodeId, nodeId, weatherPenalties);
            OptionalInt fromResource = graph.distance(nodeId, targetNodeId, weatherPenalties);
            if (toResource.isEmpty() || fromResource.isEmpty()) {
                continue;
            }
            int totalCost = toResource.getAsInt() + fromResource.getAsInt();
            int allowedCost = direct.getAsInt() + resourceDetourBudget(value, opponentProfile);
            if (totalCost > allowedCost) {
                continue;
            }
            if (value > bestValue || value == bestValue && totalCost < bestTotalCost) {
                bestNodeId = nodeId;
                bestValue = value;
                bestTotalCost = totalCost;
            }
        }
        if (!hasText(bestNodeId)) {
            return Optional.empty();
        }
        return graph.nextHop(currentNodeId, bestNodeId, weatherPenalties);
    }

    private Optional<String> nextHopTowardUsefulTask(String currentNodeId, String targetNodeId,
                                                    JSONObject playerState, JSONObject inquireData,
                                                    Set<String> weatherPenalties) {
        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null) {
            return Optional.empty();
        }
        OptionalInt direct = graph.distance(currentNodeId, targetNodeId, weatherPenalties);
        if (direct.isEmpty()) {
            direct = graph.distanceAllowingBlocked(currentNodeId, targetNodeId, weatherPenalties);
        }
        if (direct.isEmpty()) {
            return Optional.empty();
        }

        int round = inquireData.getIntValue("round");
        boolean taskScorePressure = shouldPressTaskScore(playerState, inquireData, round);
        boolean taskRaceOpponentVisible = hasTaskRacePressure(playerState, inquireData)
                || hasOpponentThreateningActiveTask(playerState, inquireData, weatherPenalties, round);
        boolean aggressiveTaskMode = taskScorePressure || taskRaceOpponentVisible;
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        String bestTaskNodeId = null;
        int bestScore = 0;
        int bestTotalCost = Integer.MAX_VALUE;
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (!isViableRemoteTask(task, currentNodeId, round, playerState, opponentProfile)) {
                continue;
            }
            String taskId = task.getString("taskId");
            if (hasText(taskId) && abandonedTasks.contains(taskId)) {
                continue;
            }
            String taskNodeId = task.getString("nodeId");
            OptionalInt toTask = graph.distance(currentNodeId, taskNodeId, weatherPenalties);
            OptionalInt fromTask = graph.distanceAllowingBlocked(taskNodeId, targetNodeId, weatherPenalties);
            if (toTask.isEmpty() || fromTask.isEmpty()) {
                continue;
            }
            if (shouldAvoidRemoteWaterTaskForMediumOpponent(task, taskNodeId, toTask.getAsInt(),
                    playerState, inquireData, weatherPenalties)) {
                continue;
            }
            if (opponentLikelyCompletesTaskFirst(task, toTask.getAsInt(), round, playerState, inquireData,
                    weatherPenalties)) {
                continue;
            }

            int processRound = Math.max(1, task.getIntValue("processRound"));
            int totalCost = toTask.getAsInt() + processRound + fromTask.getAsInt();
            int expireRound = task.getIntValue("expireRound");
            if (expireRound > 0 && round + toTask.getAsInt() + processRound > expireRound) {
                continue;
            }
            int detourCost = Math.max(0, totalCost - direct.getAsInt());
            int taskCompletionCost = toTask.getAsInt() + processRound;
            int rawTaskValue = remoteTaskValue(task, round, taskCompletionCost, detourCost,
                    playerState, opponentProfile);
            int leadPenalty = opponentTaskLeadPenalty(taskNodeId, toTask.getAsInt(), playerState, inquireData,
                    weatherPenalties);
            int routeBonus = taskRouteAffinityBonus(task, inquireData, taskNodeId, opponentProfile);
            int interceptionBonus = taskInterceptionBonus(taskNodeId, toTask.getAsInt(), playerState, inquireData,
                    weatherPenalties);
            int earlyWaterEntryBonus = earlyWaterCorridorContestBonus(task, taskNodeId, toTask.getAsInt(),
                    playerState, inquireData, weatherPenalties);
            int intentAdjustedTaskValue = rawTaskValue + tuning.taskCapPushIntentAdjustment(opponentProfile);
            int taskValue = intentAdjustedTaskValue + routeBonus + interceptionBonus + earlyWaterEntryBonus
                    - leadPenalty;
            // 地图会变化，所以不押固定任务点；遇到任务竞速型对手时，放宽绕路预算并给对手已占优的点降权。
            // 但水路/任务链和可抢到的对手目标会得到额外预算，形成“水路+抢任务+卡任务”的打法。
            int allowedCost = direct.getAsInt()
                    + taskDetourBudget(intentAdjustedTaskValue, aggressiveTaskMode, taskRaceOpponentVisible,
                    opponentProfile);
            int minTaskValue = taskDetourMinValue(aggressiveTaskMode, opponentProfile);
            if (totalCost > allowedCost || taskValue < minTaskValue) {
                continue;
            }
            if (taskValue > bestScore || taskValue == bestScore && totalCost < bestTotalCost) {
                bestTaskNodeId = taskNodeId;
                bestScore = taskValue;
                bestTotalCost = totalCost;
            }
        }
        if (!hasText(bestTaskNodeId)) {
            return Optional.empty();
        }
        return graph.nextHop(currentNodeId, bestTaskNodeId, weatherPenalties);
    }

    private Optional<String> postProcessedTaskChain(String currentNodeId, String targetNodeId,
                                                   JSONObject playerState, JSONObject inquireData,
                                                   Set<String> weatherPenalties, int round) {
        if (!remoteTaskDetourEnabled() || !moduleEnabled("task", 41)
                || opportunityStopLossMode(round, playerState, inquireData)
                || !processedStations.contains(currentNodeId)) {
            return Optional.empty();
        }
        int taskScoreCap = strategyTables.threshold("postProcessTaskScoreCap",
                60);
        if (playerState.getIntValue("taskScore") >= taskScoreCap) {
            return Optional.empty();
        }

        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null || tasks.isEmpty()) {
            return Optional.empty();
        }
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        OptionalInt direct = graph.distanceAllowingBlocked(currentNodeId, targetNodeId, weatherPenalties);
        if (direct.isEmpty()) {
            return Optional.empty();
        }

        Optional<String> championWaterChain = championWaterTaskChainHop(currentNodeId, targetNodeId, playerState,
                inquireData, weatherPenalties, round, direct.getAsInt());
        if (championWaterChain.isPresent()) {
            return championWaterChain;
        }

        String bestTaskNodeId = null;
        String bestTaskId = null;
        int bestValue = Integer.MIN_VALUE;
        int bestTotalCost = Integer.MAX_VALUE;
        boolean bestEarlyWaterEntryContest = false;
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (!isViableRemoteTask(task, currentNodeId, round, playerState, opponentProfile)) {
                continue;
            }
            String taskId = task.getString("taskId");
            if (hasText(taskId) && abandonedTasks.contains(taskId)) {
                continue;
            }
            String taskNodeId = task.getString("nodeId");
            OptionalInt toTask = graph.distance(currentNodeId, taskNodeId, weatherPenalties);
            OptionalInt fromTask = graph.distanceAllowingBlocked(taskNodeId, targetNodeId, weatherPenalties);
            if (toTask.isEmpty() || fromTask.isEmpty()) {
                continue;
            }
            if (shouldAvoidRemoteWaterTaskForMediumOpponent(task, taskNodeId, toTask.getAsInt(),
                    playerState, inquireData, weatherPenalties)) {
                continue;
            }
            boolean contestDespiteOpponentLead = shouldContestTaskChainDespiteOpponentLead(task, taskNodeId,
                    toTask.getAsInt(), playerState, inquireData, weatherPenalties);
            if (opponentLikelyCompletesTaskFirst(task, toTask.getAsInt(), round, playerState, inquireData,
                    weatherPenalties, contestDespiteOpponentLead) && !contestDespiteOpponentLead) {
                continue;
            }

            int processRound = Math.max(1, task.getIntValue("processRound"));
            int expireRound = task.getIntValue("expireRound");
            if (expireRound > 0 && round + toTask.getAsInt() + processRound > expireRound) {
                continue;
            }
            int totalCost = toTask.getAsInt() + processRound + fromTask.getAsInt();
            int detourCost = Math.max(0, totalCost - direct.getAsInt());
            int rawValue = remoteTaskValue(task, round, toTask.getAsInt() + processRound, detourCost,
                    playerState, opponentProfile);
            int routeBonus = taskRouteAffinityBonus(task, inquireData, taskNodeId, opponentProfile);
            int interceptionBonus = taskInterceptionBonus(taskNodeId, toTask.getAsInt(), playerState, inquireData,
                    weatherPenalties);
            int chainContestBonus = contestDespiteOpponentLead
                    ? strategyTables.threshold("taskChainContestBonus", 36)
                    : 0;
            int earlyWaterEntryBonus = earlyWaterCorridorContestBonus(task, taskNodeId, toTask.getAsInt(),
                    playerState, inquireData, weatherPenalties);
            int value = rawValue + routeBonus + interceptionBonus + chainContestBonus + earlyWaterEntryBonus;
            int detourBudget = strategyTables.threshold("postProcessTaskDetourBudget",
                    42);
            // 加工后的连续任务通常发生在中段换乘点；用动态 route/task 信息扩一点预算，
            // 但仍然要求能回到宫门路径，避免因为地图变化误入超远支线。
            int allowedDetour = detourBudget + Math.max(0, routeBonus / 2)
                    + (contestDespiteOpponentLead
                    ? strategyTables.threshold("taskChainContestDetourBonus", 20)
                    : 0)
                    - tuning.fastDeliveryIntentAdjustment() / 2;
            if (task.getIntValue("score") < strategyTables.threshold("postProcessMinTaskScore", 25)
                    || detourCost > allowedDetour) {
                continue;
            }
            if (value > bestValue || value == bestValue && totalCost < bestTotalCost) {
                bestTaskNodeId = taskNodeId;
                bestTaskId = taskId;
                bestValue = value;
                bestTotalCost = totalCost;
                bestEarlyWaterEntryContest = earlyWaterEntryBonus > 0;
            }
        }
        if (!hasText(bestTaskNodeId)) {
            return Optional.empty();
        }
        LOG.info("全能型 Demo 启用加工后任务链 round={}, currentNode={}, taskNode={}, taskId={}, value={}, totalCost={}, taskScore={}",
                round, currentNodeId, bestTaskNodeId, bestTaskId, bestValue, bestTotalCost,
                playerState.getIntValue("taskScore"));
        if (bestEarlyWaterEntryContest) {
            earlyWaterCorridorLockNodeId = bestTaskNodeId;
            earlyWaterCorridorLockUntilRound = Math.max(earlyWaterCorridorLockUntilRound,
                    round + strategyTables.threshold("earlyWaterCorridorLockRounds", 80));
        }
        String selectedTaskNodeId = bestTaskNodeId;
        return nextHopTowardTaskAvoidingOpponentRoute(currentNodeId, selectedTaskNodeId, playerState, inquireData,
                weatherPenalties).or(() -> graph.nextHop(currentNodeId, selectedTaskNodeId, weatherPenalties));
    }

    private Optional<String> championWaterTaskChainHop(String currentNodeId, String targetNodeId,
                                                       JSONObject playerState, JSONObject inquireData,
                                                       Set<String> weatherPenalties, int round, int directCost) {
        OpponentProfile profile = opponentProfile(playerState, inquireData);
        if (!strategyTables.profileBehaviorEnabled("championWaterTaskChain", profile)
                || strategyTables.profileBehaviorEnabled("avoidRemoteWaterTaskChain", profile)) {
            return Optional.empty();
        }
        if (playerState.getIntValue("taskScore") >= strategyTables.thresholdFor(profile,
                "championWaterTaskChainTargetScore", 180)) {
            return Optional.empty();
        }
        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null) {
            return Optional.empty();
        }
        String bestTaskNodeId = "";
        String bestTaskId = "";
        int bestTotalCost = Integer.MAX_VALUE;
        int bestScore = Integer.MIN_VALUE;
        int detourBudget = strategyTables.thresholdFor(profile, "championWaterTaskChainDetourBudget", 120);
        int minScore = strategyTables.thresholdFor(profile, "championWaterTaskChainMinScore", 25);
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (!isViableRemoteTask(task, currentNodeId, round, playerState, profile)) {
                continue;
            }
            String taskId = task.getString("taskId");
            if (hasText(taskId) && abandonedTasks.contains(taskId)) {
                continue;
            }
            String taskNodeId = task.getString("nodeId");
            if (!isTaskChainRouteContext(task, inquireData, taskNodeId) || task.getIntValue("score") < minScore) {
                continue;
            }
            OptionalInt toTask = graph.distance(currentNodeId, taskNodeId, weatherPenalties);
            OptionalInt fromTask = graph.distanceAllowingBlocked(taskNodeId, targetNodeId, weatherPenalties);
            if (toTask.isEmpty() || fromTask.isEmpty()) {
                continue;
            }
            int processRound = Math.max(1, task.getIntValue("processRound"));
            int expireRound = task.getIntValue("expireRound");
            int finishRound = round + toTask.getAsInt() + processRound;
            int expireSlack = strategyTables.thresholdFor(profile, "championWaterTaskChainExpireSlack", 24);
            // 冠军型对手会沿水路滚动吃后续任务；远端水路任务即使刚好赶不上，
            // 也可以作为“占走廊”的信号，但只允许小窗口容忍，避免追明显失效的任务。
            if (expireRound > 0 && finishRound > expireRound + expireSlack) {
                continue;
            }
            int totalCost = toTask.getAsInt() + processRound + fromTask.getAsInt();
            int detourCost = Math.max(0, totalCost - directCost);
            if (detourCost > detourBudget) {
                continue;
            }
            int score = remoteTaskValue(task, round, toTask.getAsInt() + processRound, detourCost,
                    playerState, profile)
                    + taskRouteAffinityBonus(task, inquireData, taskNodeId, profile);
            if (expireRound > 0 && finishRound > expireRound) {
                score -= (finishRound - expireRound) * 2;
            }
            if (score > bestScore || score == bestScore && totalCost < bestTotalCost) {
                bestTaskNodeId = taskNodeId;
                bestTaskId = taskId;
                bestTotalCost = totalCost;
                bestScore = score;
            }
        }
        if (!hasText(bestTaskNodeId)) {
            return Optional.empty();
        }
        LOG.info("全能型 Demo 高阶水路链抢位 round={}, currentNode={}, taskNode={}, taskId={}, score={}, totalCost={}, taskScore={}, reason=高阶对手会滚水路任务分，先占水路走廊",
                round, currentNodeId, bestTaskNodeId, bestTaskId, bestScore, bestTotalCost,
                playerState.getIntValue("taskScore"));
        String selectedTaskNodeId = bestTaskNodeId;
        return nextHopTowardTaskAvoidingOpponentRoute(currentNodeId, selectedTaskNodeId, playerState, inquireData,
                weatherPenalties).or(() -> graph.nextHop(currentNodeId, selectedTaskNodeId, weatherPenalties));
    }

    private Optional<RoleActionCommand> chooseEarlyWaterEntryCorridorHop(String currentNodeId, String targetNodeId,
                                                                         JSONObject playerState,
                                                                         JSONObject inquireData,
                                                                         Set<String> weatherPenalties, int round) {
        if (!isEarlyWaterCorridorLockActive(currentNodeId, round)
                || !processedStations.contains(currentNodeId)
                || playerState.getBooleanValue("verified")) {
            return Optional.empty();
        }
        Optional<String> nextHop = nextWaterCorridorHop(currentNodeId, targetNodeId, inquireData, weatherPenalties);
        if (nextHop.isEmpty()) {
            return Optional.empty();
        }
        earlyWaterCorridorLockUntilRound = 0;
        earlyWaterCorridorLockNodeId = "";
        return Optional.of(RoleActionCommand.moveTo(nextHop.get()));
    }

    private boolean isEarlyWaterCorridorLockActive(String currentNodeId, int round) {
        return hasText(earlyWaterCorridorLockNodeId)
                && round <= earlyWaterCorridorLockUntilRound
                && earlyWaterCorridorLockNodeId.equals(currentNodeId);
    }

    private Optional<String> nextHopTowardTaskAvoidingOpponentRoute(String currentNodeId, String taskNodeId,
                                                                    JSONObject playerState, JSONObject inquireData,
                                                                    Set<String> weatherPenalties) {
        OptionalInt selfDistance = graph.distance(currentNodeId, taskNodeId, weatherPenalties);
        if (selfDistance.isEmpty()) {
            return Optional.empty();
        }
        Set<String> occupiedRouteNodes = opponentOccupiedRouteNodesNearTask(taskNodeId, selfDistance.getAsInt(),
                playerState, inquireData, weatherPenalties);
        if (occupiedRouteNodes.isEmpty()) {
            return Optional.empty();
        }
        Optional<String> nextHop = graph.nextHopAvoiding(currentNodeId, taskNodeId, weatherPenalties,
                occupiedRouteNodes);
        nextHop.ifPresent(hop -> LOG.info("全能型 Demo 任务抢位侧路切入 currentNode={}, taskNode={}, nextHop={}, avoidedNodes={}, reason=对手已占住正面路线，改走可达侧路减少锁步/拥堵",
                currentNodeId, taskNodeId, hop, occupiedRouteNodes));
        return nextHop;
    }

    private Set<String> opponentOccupiedRouteNodesNearTask(String taskNodeId, int selfDistance,
                                                           JSONObject playerState, JSONObject inquireData,
                                                           Set<String> weatherPenalties) {
        JSONArray players = inquireData == null ? null : inquireData.getJSONArray("players");
        if (players == null || !hasText(taskNodeId)) {
            return Set.of();
        }
        int selfPlayerId = playerState.getIntValue("playerId");
        String selfTeam = playerTeam(playerState);
        Set<String> occupied = new HashSet<>();
        int tolerance = strategyTables.threshold("taskInterceptionLeadTolerance", 10);
        for (int i = 0; i < players.size(); i++) {
            JSONObject opponent = players.getJSONObject(i);
            if (opponent == null || opponent.getIntValue("playerId") == selfPlayerId
                    || opponent.getIntValue("playerId") == playerId || opponent.getBooleanValue("delivered")) {
                continue;
            }
            String candidateTeam = playerTeam(opponent);
            if (hasText(selfTeam) && selfTeam.equals(candidateTeam)) {
                continue;
            }
            if (!hasObservedOpponentTaskPressure(opponent)) {
                continue;
            }
            OptionalInt opponentDistance = projectedDistanceToNode(opponent, taskNodeId, weatherPenalties);
            if (opponentDistance.isEmpty() || opponentDistance.getAsInt() > selfDistance + tolerance) {
                continue;
            }
            String current = safeText(opponent.getString("currentNodeId"));
            String next = safeText(opponent.getString("nextNodeId"));
            if (hasText(current) && !currentNodeIdEqualsTask(current, taskNodeId)) {
                occupied.add(current);
            }
            if (hasText(next) && !currentNodeIdEqualsTask(next, taskNodeId)) {
                occupied.add(next);
            }
        }
        return occupied;
    }

    private boolean hasObservedAdvancedTempoPressure(JSONObject playerState, JSONObject inquireData) {
        Optional<JSONObject> opponent = opponentPlayer(playerState, inquireData);
        if (opponent.isEmpty()) {
            return false;
        }
        JSONObject value = opponent.get();
        return hasObservedOpponentTaskPressure(value)
                || value.getIntValue("guardActionPoint") >= strategyTables.threshold("opponentAdvancedGuardPoint", 3)
                && visibleResourceCount(value) >= strategyTables.threshold("opponentResourceInventoryCount", 1)
                || value.getIntValue("squadInFlight") > 0
                || usedSquadCount(value) >= strategyTables.threshold("opponentSquadUsedCount", 1)
                || value.getIntValue("rushTacticUsedCount") >= strategyTables.threshold("opponentRushTacticUsedCount", 1);
    }

    private boolean hasObservedOpponentTaskPressure(JSONObject opponent) {
        if (opponent == null) {
            return false;
        }
        if (opponent.getIntValue("taskScore") >= strategyTables.threshold("opponentTaskRacerTaskScore", 30)) {
            return true;
        }
        String routeTaskScore = firstText(opponent, "routeTaskScore", "routeResourceCount")
                .toUpperCase(Locale.ROOT);
        return routeTaskScore.contains("TASK") || routeTaskScore.matches(".*[A-Z]+:[1-9][0-9]*.*");
    }

    private int visibleResourceCount(JSONObject player) {
        JSONObject resources = player == null ? null : player.getJSONObject("resources");
        if (resources == null || resources.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (String key : resources.keySet()) {
            total += Math.max(0, resources.getIntValue(key));
        }
        return total;
    }

    private int usedSquadCount(JSONObject player) {
        if (player == null) {
            return 0;
        }
        if (player.containsKey("squadUsed")) {
            return player.getIntValue("squadUsed");
        }
        if (!player.containsKey("squadAvailable")) {
            return 0;
        }
        int available = player.getIntValue("squadAvailable");
        int baseline = strategyTables.threshold("opponentSquadAvailableBaseline", 8);
        if (available <= 0 || available >= baseline) {
            return 0;
        }
        return baseline - available;
    }

    private boolean currentNodeIdEqualsTask(String nodeId, String taskNodeId) {
        return hasText(taskNodeId) && taskNodeId.equals(nodeId);
    }

    private Optional<JSONObject> activeTaskAt(JSONArray tasks, String nodeId, int round, JSONObject playerState) {
        if (tasks == null || !hasText(nodeId)) {
            return Optional.empty();
        }
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (isLowRiskCurrentTask(task, nodeId, round, playerState)) {
                String taskId = task.getString("taskId");
                if (!hasText(taskId) || !abandonedTasks.contains(taskId)) {
                    return Optional.of(task);
                }
            }
        }
        return Optional.empty();
    }

    private Optional<JSONObject> activeTaskAtIgnoringResourceCost(JSONArray tasks, String nodeId, int round,
                                                                  JSONObject playerState) {
        return activeTaskAtIgnoringResourceCost(tasks, nodeId, round, playerState, null);
    }

    private Optional<JSONObject> activeTaskAtIgnoringResourceCost(JSONArray tasks, String nodeId, int round,
                                                                  JSONObject playerState,
                                                                  OpponentProfile opponentProfile) {
        if (tasks == null || !hasText(nodeId)) {
            return Optional.empty();
        }
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (task == null || !nodeId.equals(task.getString("nodeId"))
                    || !task.getBooleanValue("active") || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")) {
                continue;
            }
            int expireRound = task.getIntValue("expireRound");
            int processRound = Math.max(1, task.getIntValue("processRound"));
            if (expireRound > 0 && round + processRound > expireRound) {
                continue;
            }
            if (taskProcessTypeBonus(task, opponentProfile) <= 0
                    || !hasRequiredFreshness(task, playerState)) {
                continue;
            }
            String taskId = task.getString("taskId");
            if (!hasText(taskId) || !abandonedTasks.contains(taskId)) {
                return Optional.of(task);
            }
        }
        return Optional.empty();
    }

    private boolean opponentThreatensNode(JSONObject inquireData, JSONObject playerState, String nodeId,
                                         Set<String> weatherPenalties, int maxDistance) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null || !hasText(nodeId)) {
            return false;
        }
        int selfPlayerId = playerState.getIntValue("playerId");
        String selfTeam = playerTeam(playerState);
        for (int i = 0; i < players.size(); i++) {
            JSONObject opponent = players.getJSONObject(i);
            if (opponent == null || opponent.getIntValue("playerId") == selfPlayerId
                    || opponent.getIntValue("playerId") == playerId || opponent.getBooleanValue("delivered")) {
                continue;
            }
            String candidateTeam = playerTeam(opponent);
            if (hasText(selfTeam) && selfTeam.equals(candidateTeam)) {
                continue;
            }
            String current = safeText(opponent.getString("currentNodeId"));
            String next = safeText(opponent.getString("nextNodeId"));
            if (nodeId.equals(current) || nodeId.equals(next)) {
                return true;
            }
            OptionalInt distance = projectedDistanceToNode(opponent, nodeId, weatherPenalties);
            if (distance.isPresent() && distance.getAsInt() <= maxDistance) {
                return true;
            }
        }
        return false;
    }

    private boolean opponentClearlyRacingNode(JSONObject inquireData, JSONObject playerState, String nodeId) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null || !hasText(nodeId)) {
            return false;
        }
        int selfPlayerId = playerState.getIntValue("playerId");
        String selfTeam = playerTeam(playerState);
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == selfPlayerId
                    || player.getIntValue("playerId") == playerId || player.getBooleanValue("delivered")) {
                continue;
            }
            String candidateTeam = playerTeam(player);
            if (hasText(selfTeam) && selfTeam.equals(candidateTeam)) {
                continue;
            }
            if (nodeId.equals(safeText(player.getString("currentNodeId")))
                    || nodeId.equals(safeText(player.getString("nextNodeId")))) {
                return true;
            }
        }
        return false;
    }

    private int opponentTaskLeadPenalty(String taskNodeId, int selfDistance, JSONObject playerState,
                                        JSONObject inquireData, Set<String> weatherPenalties) {
        if (!hasText(taskNodeId) || selfDistance <= 0 || !hasTaskRacePressure(playerState, inquireData)) {
            return 0;
        }
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return 0;
        }
        int selfPlayerId = playerState.getIntValue("playerId");
        String selfTeam = playerTeam(playerState);
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == selfPlayerId
                    || player.getIntValue("playerId") == playerId || player.getBooleanValue("delivered")) {
                continue;
            }
            String candidateTeam = playerTeam(player);
            if (hasText(selfTeam) && selfTeam.equals(candidateTeam)) {
                continue;
            }
            if (!appliesTaskRacePressure(player)) {
                continue;
            }
            String opponentCurrent = safeText(player.getString("currentNodeId"));
            String opponentNext = safeText(player.getString("nextNodeId"));
            OptionalInt opponentDistance = projectedDistanceToNode(player, taskNodeId, weatherPenalties);
            if (taskNodeId.equals(opponentCurrent) || taskNodeId.equals(opponentNext)) {
                return isCloseTaskRaceLead(opponentDistance, selfDistance) ? 8 : 28;
            }
            if (opponentDistance.isPresent() && opponentDistance.getAsInt() + 2 < selfDistance) {
                return isCloseTaskRaceLead(opponentDistance, selfDistance) ? 8 : 24;
            }
        }
        return 0;
    }

    private boolean isCloseTaskRaceLead(OptionalInt opponentDistance, int selfDistance) {
        int contestLeadTolerance = strategyTables.threshold("taskRaceContestLeadTolerance", 8);
        return opponentDistance.isPresent()
                && opponentDistance.getAsInt() < selfDistance
                && opponentDistance.getAsInt() + contestLeadTolerance >= selfDistance;
    }

    private boolean shouldContestTaskChainDespiteOpponentLead(JSONObject task, String taskNodeId, int selfDistance,
                                                              JSONObject playerState, JSONObject inquireData,
                                                              Set<String> weatherPenalties) {
        if (task == null || !hasText(taskNodeId) || selfDistance <= 0
                || !hasTaskRacePressure(playerState, inquireData)) {
            return false;
        }
        if (!isTaskChainRouteContext(task, inquireData, taskNodeId)) {
            return false;
        }
        OpponentProfile profile = opponentProfile(playerState, inquireData);
        int leadTolerance = strategyTables.thresholdFor(profile, "taskChainContestLeadTolerance", 56);
        return taskRaceOpponentLeadWithin(task, taskNodeId, selfDistance, playerState, inquireData,
                weatherPenalties, leadTolerance);
    }

    private boolean shouldAvoidRemoteWaterTaskForMediumOpponent(JSONObject task, String taskNodeId, int selfDistance,
                                                                JSONObject playerState, JSONObject inquireData,
                                                                Set<String> weatherPenalties) {
        if (strategyTables.threshold("mediumOpponentAvoidWaterTaskChain", 1) <= 0) {
            return false;
        }
        OpponentProfile profile = opponentProfile(playerState, inquireData);
        if (!isTaskChainRouteContext(task, inquireData, taskNodeId)) {
            return false;
        }
        if (isLowPressureOpponentAlreadyOccupyingWaterTask(profile, taskNodeId, selfDistance, playerState,
                inquireData, weatherPenalties)) {
            LOG.info("全能型 Demo 普通对手水路诱饵降权 taskId={}, taskNode={}, opponentProfile={}, reason=对手缺少水路历史，仅贴近单个水路任务，避免锁步拥堵并保持陆路节奏",
                    task.getString("taskId"), taskNodeId, profile);
            return true;
        }
        if (!strategyTables.profileBehaviorEnabled("avoidRemoteWaterTaskChain", profile)) {
            return false;
        }
        if (opponentCanStillBeContestedAtTask(taskNodeId, selfDistance, playerState, inquireData,
                weatherPenalties, strategyTables.threshold("taskInterceptionLeadTolerance", 10))) {
            return false;
        }
        // 中等任务/设卡对手常靠路路高鲜度取胜；远端水路链会引入长距离换乘和天气鲜度税。
        // 高阶全规则与冠军画像都保留水路链争夺，但高覆盖能力不等同 100 强度冠军档。
        LOG.info("全能型 Demo 中等对手水路降权 taskId={}, taskNode={}, opponentProfile={}, reason=优先路路节奏和鲜度，不抢远端水路任务链",
                task.getString("taskId"), taskNodeId, profile);
        return true;
    }

    private boolean isLowPressureOpponentAlreadyOccupyingWaterTask(OpponentProfile profile, String taskNodeId,
                                                                   int selfDistance, JSONObject playerState,
                                                                   JSONObject inquireData,
                                                                   Set<String> weatherPenalties) {
        if (profile != OpponentProfile.UNKNOWN && profile != OpponentProfile.PASSIVE_FINISHER
                && profile != OpponentProfile.RESOURCE_ROUTE) {
            return false;
        }
        Optional<JSONObject> opponent = opponentPlayer(playerState, inquireData);
        if (opponent.isEmpty() || hasObservedWaterRouteSignal(opponent.get(), inquireData)) {
            return false;
        }
        String opponentCurrent = safeText(opponent.get().getString("currentNodeId"));
        String opponentNext = safeText(opponent.get().getString("nextNodeId"));
        if (taskNodeId.equals(opponentNext)) {
            int progressRound = movingProgressRound(opponent.get());
            if (progressRound <= strategyTables.threshold("lowPressureWaterCorridorEntryMaxProgressRound", 1)
                    && canContestFreshWaterCorridorEntry(opponent.get(), taskNodeId, selfDistance,
                    weatherPenalties)) {
                LOG.info("全能型 Demo 早期水路入口可争 roundSignal=true, taskNode={}, selfDistance={}, reason=对手刚切入水路入口且我方仍可抢位，不按普通诱饵降权",
                        taskNodeId, selfDistance);
                return false;
            }
            return true;
        }
        if (!taskNodeId.equals(opponentCurrent)) {
            return false;
        }
        OptionalInt opponentDistance = projectedDistanceToNode(opponent.get(), taskNodeId, weatherPenalties);
        return opponentDistance.isEmpty() || opponentDistance.getAsInt()
                <= strategyTables.threshold("taskInterceptionLeadTolerance", 10);
    }

    private boolean canContestFreshWaterCorridorEntry(JSONObject opponent, String taskNodeId, int selfDistance,
                                                      Set<String> weatherPenalties) {
        if (opponent == null || !"MOVING".equals(opponent.getString("state"))
                || !taskNodeId.equals(safeText(opponent.getString("nextNodeId")))) {
            return false;
        }
        int maxSelfDistance = strategyTables.threshold("earlyWaterCorridorEntryMaxSelfDistance", 30);
        if (selfDistance <= 0 || selfDistance > maxSelfDistance) {
            return false;
        }
        int progressRound = movingProgressRound(opponent);
        if (progressRound > strategyTables.threshold("earlyWaterCorridorEntryMaxProgressRound", 4)) {
            return false;
        }
        OptionalInt opponentDistance = projectedDistanceToNode(opponent, taskNodeId, weatherPenalties);
        if (opponentDistance.isEmpty()) {
            return false;
        }
        int leadTolerance = strategyTables.threshold("earlyWaterCorridorEntryLeadTolerance", 4);
        return selfDistance <= opponentDistance.getAsInt() + leadTolerance;
    }

    private int movingProgressRound(JSONObject player) {
        int progressRound = player.getIntValue("moveProgressRound");
        if (progressRound > 0) {
            return progressRound;
        }
        int edgeProgressMs = player.getIntValue("edgeProgressMs");
        if (edgeProgressMs > 0) {
            return Math.max(1, (edgeProgressMs + 999) / 1000);
        }
        return 0;
    }

    private boolean isTaskChainRouteContext(JSONObject task, JSONObject inquireData, String taskNodeId) {
        return "WATER".equalsIgnoreCase(task.getString("routeBucket"))
                || isWaterTaskNodeContext(inquireData, taskNodeId);
    }

    private boolean isWaterTaskNodeContext(JSONObject inquireData, String taskNodeId) {
        Optional<JSONObject> taskNode = nodeById(inquireData == null ? null : inquireData.getJSONArray("nodes"),
                taskNodeId);
        if (taskNode.isEmpty()) {
            return false;
        }
        String nodeType = firstText(taskNode.get(), "nodeType", "type").toUpperCase(Locale.ROOT);
        String processType = safeText(taskNode.get().getString("processType")).toUpperCase(Locale.ROOT);
        return nodeType.contains("WATER") || "WATER_TRANSFER".equals(processType);
    }

    private boolean taskRaceOpponentLeadWithin(JSONObject task, String taskNodeId, int selfDistance,
                                               JSONObject playerState, JSONObject inquireData,
                                               Set<String> weatherPenalties, int leadTolerance) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return false;
        }
        int selfPlayerId = playerState.getIntValue("playerId");
        String selfTeam = playerTeam(playerState);
        for (int i = 0; i < players.size(); i++) {
            JSONObject opponent = players.getJSONObject(i);
            if (opponent == null || opponent.getIntValue("playerId") == selfPlayerId
                    || opponent.getIntValue("playerId") == playerId || opponent.getBooleanValue("delivered")) {
                continue;
            }
            String candidateTeam = playerTeam(opponent);
            if (hasText(selfTeam) && selfTeam.equals(candidateTeam)) {
                continue;
            }
            if (!appliesTaskRacePressure(opponent, inquireData)
                    || !hasRequiredFreshness(task, opponent)
                    || !hasRequiredResources(task, opponent)) {
                continue;
            }
            OptionalInt opponentDistance = projectedDistanceToNode(opponent, taskNodeId, weatherPenalties);
            if (opponentDistance.isPresent()
                    && opponentDistance.getAsInt() <= selfDistance
                    && selfDistance - opponentDistance.getAsInt() <= leadTolerance) {
                // 强任务型对手领先但未拉开时，进入同一任务链能抢窗口、逼资源消耗，避免把水路链整段让出。
                return true;
            }
        }
        return false;
    }

    private boolean opponentLikelyCompletesTaskFirst(JSONObject task, int selfDistance, int round,
                                                     JSONObject playerState, JSONObject inquireData,
                                                     Set<String> weatherPenalties) {
        return opponentLikelyCompletesTaskFirst(task, selfDistance, round, playerState, inquireData,
                weatherPenalties, false);
    }

    private boolean opponentLikelyCompletesTaskFirst(JSONObject task, int selfDistance, int round,
                                                     JSONObject playerState, JSONObject inquireData,
                                                     Set<String> weatherPenalties, boolean suppressSkipLog) {
        String taskNodeId = task == null ? "" : task.getString("nodeId");
        if (!hasText(taskNodeId) || selfDistance <= 0) {
            return false;
        }
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return false;
        }
        int selfPlayerId = playerState.getIntValue("playerId");
        String selfTeam = playerTeam(playerState);
        int processRound = Math.max(1, task.getIntValue("processRound"));
        int selfCompleteRound = round + selfDistance + processRound;
        for (int i = 0; i < players.size(); i++) {
            JSONObject opponent = players.getJSONObject(i);
            if (opponent == null || opponent.getIntValue("playerId") == selfPlayerId
                    || opponent.getIntValue("playerId") == playerId || opponent.getBooleanValue("delivered")) {
                continue;
            }
            String candidateTeam = playerTeam(opponent);
            if (hasText(selfTeam) && selfTeam.equals(candidateTeam)) {
                continue;
            }
            if (!hasRequiredFreshness(task, opponent) || !hasRequiredResources(task, opponent)) {
                continue;
            }
            OptionalInt opponentDistance = projectedDistanceToNode(opponent, taskNodeId, weatherPenalties);
            if (opponentDistance.isEmpty()) {
                continue;
            }
            // CLAIM_TASK 是先到先读条的独占对象；同回合完成仍可能触发竞争，只有对手严格早于我方抵达读完才放弃。
            if ("CLAIM_TASK".equals(task.getString("processType"))
                    && opponentDistance.getAsInt() + processRound < selfDistance) {
                OpponentProfile profile = classifyOpponentWithMapContext(opponent, inquireData);
                if (shouldContestDelayedWaterCorridorEntry(opponent, profile)
                        && isTaskChainRouteContext(task, inquireData, taskNodeId)
                        && canContestFreshWaterCorridorEntry(opponent, taskNodeId, selfDistance,
                        weatherPenalties)) {
                    LOG.info("全能型 Demo 保留早期水路入口任务 round={}, taskId={}, taskNode={}, selfArrival={}, opponentFinish={}, reason=任务可能被抢但入口本身仍是水路走廊抢位点",
                            round, task.getString("taskId"), taskNodeId, round + selfDistance,
                            round + opponentDistance.getAsInt() + processRound);
                    continue;
                }
                if (!suppressSkipLog) {
                    LOG.info("全能型 Demo 跳过会被对手读条抢完的领取任务 round={}, taskId={}, taskNode={}, selfArrival={}, opponentFinish={}",
                            round, task.getString("taskId"), taskNodeId, round + selfDistance,
                            round + opponentDistance.getAsInt() + processRound);
                }
                return true;
            }
            int opponentCompleteRound = round + opponentDistance.getAsInt() + processRound;
            // 差距过小时仍然值得进三拍窗口；明显追不上时释放燃料并转回主线/其他任务。
            int contestLeadTolerance = strategyTables.threshold("taskRaceContestLeadTolerance", 8);
            if (opponentCompleteRound + contestLeadTolerance < selfCompleteRound) {
                if (!suppressSkipLog) {
                    LOG.info("全能型 Demo 跳过会被抢先完成的任务 round={}, taskId={}, taskNode={}, selfComplete={}, opponentId={}, opponentComplete={}",
                            round, task.getString("taskId"), taskNodeId, selfCompleteRound,
                            opponent.getIntValue("playerId"), opponentCompleteRound);
                }
                return true;
            }
        }
        return false;
    }

    private boolean shouldContestDelayedWaterCorridorEntry(JSONObject opponent, OpponentProfile profile) {
        if (strategyTables.profileBehaviorEnabled("taskRacePressure", profile)) {
            return true;
        }
        // 只把有明确设卡/攻防余力的控制型对手视作必须争入口；避免普通对手因轻微小队消耗被误判。
        return profile == OpponentProfile.COMBAT_CONTROLLER
                && opponent != null
                && opponent.getIntValue("guardActionPoint")
                >= strategyTables.threshold("opponentCombatGuardPoint", 3);
    }

    private OptionalInt projectedDistanceToNode(JSONObject player, String targetNodeId,
                                                Set<String> weatherPenalties) {
        if (player == null || !hasText(targetNodeId)) {
            return OptionalInt.empty();
        }
        String currentNodeId = safeText(player.getString("currentNodeId"));
        if (!hasText(currentNodeId)) {
            return OptionalInt.empty();
        }
        if (currentNodeId.equals(targetNodeId)) {
            return OptionalInt.of(0);
        }
        String nextNodeId = safeText(player.getString("nextNodeId"));
        if ("MOVING".equals(player.getString("state")) && hasText(nextNodeId)) {
            OptionalInt fromNext = graph.distance(nextNodeId, targetNodeId, weatherPenalties);
            OptionalInt edgeRemaining = movingEdgeRemaining(player, currentNodeId, nextNodeId, weatherPenalties);
            if (fromNext.isPresent() && edgeRemaining.isPresent()) {
                return OptionalInt.of(edgeRemaining.getAsInt() + fromNext.getAsInt());
            }
        }
        return graph.distance(currentNodeId, targetNodeId, weatherPenalties);
    }

    private OptionalInt projectedDistanceToNodeAllowingBlocked(JSONObject player, String targetNodeId,
                                                               Set<String> weatherPenalties) {
        if (player == null || !hasText(targetNodeId)) {
            return OptionalInt.empty();
        }
        String currentNodeId = safeText(player.getString("currentNodeId"));
        if (!hasText(currentNodeId)) {
            return OptionalInt.empty();
        }
        if (currentNodeId.equals(targetNodeId)) {
            return OptionalInt.of(0);
        }
        String nextNodeId = safeText(player.getString("nextNodeId"));
        if ("MOVING".equals(player.getString("state")) && hasText(nextNodeId)) {
            OptionalInt fromNext = graph.distanceAllowingBlocked(nextNodeId, targetNodeId, weatherPenalties);
            OptionalInt edgeRemaining = movingEdgeRemaining(player, currentNodeId, nextNodeId, weatherPenalties);
            if (fromNext.isPresent() && edgeRemaining.isPresent()) {
                return OptionalInt.of(edgeRemaining.getAsInt() + fromNext.getAsInt());
            }
        }
        return graph.distanceAllowingBlocked(currentNodeId, targetNodeId, weatherPenalties);
    }

    private OptionalInt movingEdgeRemaining(JSONObject player, String currentNodeId, String nextNodeId,
                                            Set<String> weatherPenalties) {
        int currentEdgeCost = player.getIntValue("currentEdgeCost");
        int moveProgressRound = player.getIntValue("moveProgressRound");
        if (currentEdgeCost > 0) {
            return OptionalInt.of(Math.max(0, currentEdgeCost - Math.max(0, moveProgressRound)));
        }
        int edgeTotalMs = player.getIntValue("edgeTotalMs");
        if (edgeTotalMs > 0) {
            int remainingMs = Math.max(0, edgeTotalMs - Math.max(0, player.getIntValue("edgeProgressMs")));
            return OptionalInt.of(Math.max(0, (remainingMs + 999) / 1000));
        }
        return graph.distance(currentNodeId, nextNodeId, weatherPenalties);
    }

    private boolean hasTaskRacePressure(JSONObject playerState, JSONObject inquireData) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return false;
        }
        int selfPlayerId = playerState.getIntValue("playerId");
        String selfTeam = playerTeam(playerState);
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == selfPlayerId
                    || player.getIntValue("playerId") == playerId || player.getBooleanValue("delivered")) {
                continue;
            }
            String candidateTeam = playerTeam(player);
            if (hasText(selfTeam) && selfTeam.equals(candidateTeam)) {
                continue;
            }
            if (appliesTaskRacePressure(player, inquireData)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasOpponentThreateningActiveTask(JSONObject playerState, JSONObject inquireData,
                                                    Set<String> weatherPenalties, int round) {
        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null) {
            return false;
        }
        String currentNodeId = safeText(playerState.getString("currentNodeId"));
        int tolerance = strategyTables.threshold("taskInterceptionLeadTolerance", 10);
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (!isViableRemoteTask(task, currentNodeId, round, playerState, opponentProfile)) {
                continue;
            }
            String taskNodeId = task.getString("nodeId");
            OptionalInt selfDistance = graph.distance(currentNodeId, taskNodeId, weatherPenalties);
            if (selfDistance.isPresent() && opponentCanStillBeContestedAtTask(taskNodeId, selfDistance.getAsInt(),
                    playerState, inquireData, weatherPenalties, tolerance)) {
                return true;
            }
        }
        return false;
    }

    private boolean opponentCanStillBeContestedAtTask(String taskNodeId, int selfDistance, JSONObject playerState,
                                                      JSONObject inquireData, Set<String> weatherPenalties,
                                                      int tolerance) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null || !hasText(taskNodeId)) {
            return false;
        }
        int selfPlayerId = playerState.getIntValue("playerId");
        String selfTeam = playerTeam(playerState);
        for (int i = 0; i < players.size(); i++) {
            JSONObject opponent = players.getJSONObject(i);
            if (opponent == null || opponent.getIntValue("playerId") == selfPlayerId
                    || opponent.getIntValue("playerId") == playerId || opponent.getBooleanValue("delivered")) {
                continue;
            }
            String candidateTeam = playerTeam(opponent);
            if (hasText(selfTeam) && selfTeam.equals(candidateTeam)) {
                continue;
            }
            String opponentCurrent = safeText(opponent.getString("currentNodeId"));
            String opponentNext = safeText(opponent.getString("nextNodeId"));
            OptionalInt opponentDistance = projectedDistanceToNode(opponent, taskNodeId, weatherPenalties);
            if (taskNodeId.equals(opponentCurrent) || taskNodeId.equals(opponentNext)) {
                return opponentDistance.isEmpty() || opponentDistance.getAsInt() <= selfDistance + tolerance;
            }
            if (opponentDistance.isPresent() && opponentDistance.getAsInt() <= selfDistance + tolerance) {
                return true;
            }
        }
        return false;
    }

    private boolean appliesTaskRacePressure(JSONObject player) {
        return appliesTaskRacePressure(player, null);
    }

    private boolean appliesTaskRacePressure(JSONObject player, JSONObject inquireData) {
        OpponentProfile profile = classifyOpponentWithMapContext(player, inquireData);
        return strategyTables.profileBehaviorEnabled("taskRacePressure", profile);
    }

    private boolean shouldConserveDockWindowSpend(JSONObject contest, JSONObject playerState, JSONObject inquireData) {
        if (!"DOCK".equals(contest.getString("contestType"))) {
            return false;
        }
        Optional<JSONObject> opponent = opponentPlayer(playerState, inquireData);
        OpponentProfile profile = opponent.map(strategyTables::classifyOpponent).orElse(null);
        int contestDominanceAdjustment = tuning.contestDominanceIntentAdjustment(profile);
        if (contestDominanceAdjustment > 0) {
            return false;
        }
        if (contestDominanceAdjustment < 0 && contest.getIntValue("roundIndex") <= 1) {
            return true;
        }
        if (opponent.isEmpty()) {
            return false;
        }
        int selfSquadAvailable = playerState.getIntValue("squadAvailable");
        int opponentSquadAvailable = opponent.get().getIntValue("squadAvailable");
        if (strategyTables.profileBehaviorEnabled("conserveDockWindowSpend", profile) && selfSquadAvailable > 0
                && contest.getIntValue("roundIndex") <= 1) {
            return true;
        }
        return selfSquadAvailable > 0 && opponentSquadAvailable > selfSquadAvailable;
    }

    private OpponentProfile opponentProfile(JSONObject playerState, JSONObject inquireData) {
        return opponentPlayer(playerState, inquireData)
                .map(opponent -> classifyOpponentWithMapContext(opponent, inquireData))
                .orElse(OpponentProfile.UNKNOWN);
    }

    private OpponentProfile classifyOpponentWithMapContext(JSONObject opponent, JSONObject inquireData) {
        OpponentProfile profile = strategyTables.classifyOpponent(opponent);
        if (isObservedWaterTaskRacer(opponent, inquireData, profile)) {
            return OpponentProfile.WATER_TASK_RACER;
        }
        return profile;
    }

    private boolean isObservedWaterTaskRacer(JSONObject opponent, JSONObject inquireData, OpponentProfile baseProfile) {
        if (opponent == null || opponent.getBooleanValue("delivered")) {
            return false;
        }
        if (baseProfile == OpponentProfile.ADVANCED_FULL_RULES || baseProfile == OpponentProfile.CHAMPION
                || baseProfile == OpponentProfile.COMBAT_CONTROLLER) {
            // 水路只是高阶/控制型对手可能使用的手段，不能反过来把画像降级成中阶水路任务型。
            return false;
        }
        if (!hasObservedWaterRouteSignal(opponent, inquireData)) {
            return false;
        }
        int taskScore = opponent.getIntValue("taskScore");
        if (taskScore >= strategyTables.threshold("opponentWaterTaskRacerTaskScore", 25)) {
            return true;
        }
        return opponentTargetsActiveWaterTask(opponent, inquireData);
    }

    private boolean hasObservedWaterRouteSignal(JSONObject opponent, JSONObject inquireData) {
        if (opponent.getIntValue("waterRounds")
                >= strategyTables.threshold("opponentWaterTaskRacerWaterRounds", 1)) {
            return true;
        }
        String routeType = firstText(opponent, "routeType", "currentRouteType", "mainRoute")
                .toUpperCase(Locale.ROOT);
        if (routeType.contains("WATER")) {
            return true;
        }
        String routeScores = firstText(opponent, "routeTaskScore", "routeResourceCount")
                .toUpperCase(Locale.ROOT);
        if (routeScores.contains("WATER:")) {
            return true;
        }
        // 只把已经暴露出的路线/得分历史作为画像证据；单次朝码头或水路任务移动，
        // 仍可能是普通任务竞速，不能过早切换到水路反制而牺牲陆路节奏。
        return false;
    }

    private boolean opponentTargetsActiveWaterTask(JSONObject opponent, JSONObject inquireData) {
        if (opponent == null || inquireData == null) {
            return false;
        }
        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null || tasks.isEmpty()) {
            return false;
        }
        String currentNodeId = safeText(opponent.getString("currentNodeId"));
        String nextNodeId = safeText(opponent.getString("nextNodeId"));
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (task == null || !task.getBooleanValue("active") || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")) {
                continue;
            }
            String taskNodeId = safeText(task.getString("nodeId"));
            if ((taskNodeId.equals(currentNodeId) || taskNodeId.equals(nextNodeId))
                    && isTaskChainRouteContext(task, inquireData, taskNodeId)) {
                return true;
            }
        }
        return false;
    }

    private Optional<String> bestResourceAt(String nodeId, JSONArray nodes) {
        return bestResourceAt(nodeId, nodes, null);
    }

    private Optional<String> bestResourceAt(String nodeId, JSONArray nodes, OpponentProfile opponentProfile) {
        if (nodes == null) {
            return Optional.empty();
        }
        String bestResource = null;
        int bestValue = 0;
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if (node == null || !nodeId.equals(node.getString("nodeId"))) {
                continue;
            }
            JSONObject stock = node.getJSONObject("resourceStock");
            if (stock == null || stock.isEmpty()) {
                return Optional.empty();
            }
            for (String resourceType : stock.keySet()) {
                if (stock.getIntValue(resourceType) <= 0) {
                    continue;
                }
                int value = resourceValue(resourceType, opponentProfile);
                if (value > bestValue) {
                    bestResource = resourceType;
                    bestValue = value;
                }
            }
        }
        return hasText(bestResource) ? Optional.of(bestResource) : Optional.empty();
    }

    private boolean isViableRemoteTask(JSONObject task, String currentNodeId, int round, JSONObject playerState) {
        return isViableRemoteTask(task, currentNodeId, round, playerState, null);
    }

    private boolean isViableRemoteTask(JSONObject task, String currentNodeId, int round, JSONObject playerState,
                                       OpponentProfile opponentProfile) {
        if (task == null || !hasText(task.getString("nodeId")) || currentNodeId.equals(task.getString("nodeId"))) {
            return false;
        }
        if (!task.getBooleanValue("active") || task.getBooleanValue("completed") || task.getBooleanValue("failed")) {
            return false;
        }
        if (taskProcessTypeBonus(task, opponentProfile) <= 0) {
            return false;
        }
        if (!hasRequiredFreshness(task, playerState)) {
            return false;
        }
        if (!hasRequiredResources(task, playerState)) {
            return false;
        }
        int expireRound = task.getIntValue("expireRound");
        return expireRound <= 0 || round + Math.max(1, task.getIntValue("processRound")) <= expireRound;
    }

    private boolean isLowRiskCurrentTask(JSONObject task, String currentNodeId, int round, JSONObject playerState) {
        return isLowRiskCurrentTask(task, currentNodeId, round, playerState, null);
    }

    private boolean isLowRiskCurrentTask(JSONObject task, String currentNodeId, int round, JSONObject playerState,
                                         OpponentProfile opponentProfile) {
        if (task == null || !currentNodeId.equals(task.getString("nodeId"))) {
            return false;
        }
        if (!task.getBooleanValue("active") || task.getBooleanValue("completed") || task.getBooleanValue("failed")) {
            return false;
        }
        int expireRound = task.getIntValue("expireRound");
        int processRound = task.getIntValue("processRound");
        if (expireRound > 0 && round + Math.max(1, processRound) > expireRound) {
            return false;
        }
        String processType = task.getString("processType");
        if (taskProcessTypeBonus(processType, opponentProfile) <= 0) {
            return false;
        }
        if (!hasRequiredFreshness(task, playerState)) {
            return false;
        }
        return hasRequiredResources(task, playerState);
    }

    private boolean hasRequiredFreshness(JSONObject task, JSONObject playerState) {
        double requiredFreshness = task == null ? 0.0D : task.getDoubleValue("requiredFreshness");
        return requiredFreshness <= 0.0D || playerState.getDoubleValue("freshness") >= requiredFreshness;
    }

    private boolean hasRequiredResources(JSONObject task, JSONObject playerState) {
        JSONArray requiredResourceTypes = task == null ? null : task.getJSONArray("requiredResourceTypes");
        if (requiredResourceTypes == null || requiredResourceTypes.isEmpty()) {
            return true;
        }
        JSONObject resources = playerState.getJSONObject("resources");
        for (int i = 0; i < requiredResourceTypes.size(); i++) {
            String resourceType = requiredResourceTypes.getString(i);
            if (resourceCount(resources, resourceType) > 0) {
                return true;
            }
        }
        return false;
    }

    private int taskProcessTypeBonus(JSONObject task, OpponentProfile opponentProfile) {
        return taskProcessTypeBonus(task == null ? null : task.getString("processType"), opponentProfile);
    }

    private int taskProcessTypeBonus(String processType, OpponentProfile opponentProfile) {
        // 任务价值是任务竞速、全规则和冠军档差异的核心旋钮；统一从这里取，避免过滤和估值读到两套配置。
        return strategyTables.taskProcessTypeBonusFor(opponentProfile, processType);
    }

    private int taskValue(JSONObject task, int round, int taskCompletionCost, int detourCost) {
        return taskValue(task, round, taskCompletionCost, detourCost, null);
    }

    private int taskValue(JSONObject task, int round, int taskCompletionCost, int detourCost,
                          OpponentProfile opponentProfile) {
        int score = Math.max(0, task.getIntValue("score"));
        int processRound = Math.max(1, task.getIntValue("processRound"));
        int expireRound = task.getIntValue("expireRound");
        int expireRisk = expireRound <= 0 ? 0 : Math.max(0, 18 - (expireRound - round - taskCompletionCost));
        return score
                + taskProcessTypeBonus(task, opponentProfile)
                - processRound * 2
                - Math.max(0, detourCost - 6) / 2
                - expireRisk;
    }

    private int remoteTaskValue(JSONObject task, int round, int taskCompletionCost, int detourCost,
                                JSONObject playerState) {
        return remoteTaskValue(task, round, taskCompletionCost, detourCost, playerState, null);
    }

    private int remoteTaskValue(JSONObject task, int round, int taskCompletionCost, int detourCost,
                                JSONObject playerState, OpponentProfile opponentProfile) {
        int value = taskValue(task, round, taskCompletionCost, detourCost, opponentProfile);
        if (detourCost <= 0) {
            return value;
        }
        int threshold = strategyTables.threshold("taskScoreDeliveryDiscountThreshold",
                TASK_SCORE_DELIVERY_DISCOUNT_DISABLED);
        int taskScore = playerState == null ? 0 : playerState.getIntValue("taskScore");
        if (taskScore < threshold) {
            return value;
        }
        int discount = Math.min(45, 30 + Math.max(0, taskScore - threshold) / 5);
        return value - discount;
    }

    private int taskRouteAffinityBonus(JSONObject task, JSONObject inquireData, String taskNodeId,
                                       OpponentProfile opponentProfile) {
        // 任务路线桶使用画像级阈值，调参时能在同一张动态地图上切换“水路链”或“路/山节奏”。
        int bonus = taskRouteBucketBonus(task, opponentProfile);
        if (isWaterOrDockTaskContext(inquireData, taskNodeId)) {
            bonus += strategyTables.thresholdFor(opponentProfile, "waterTaskNodeBonus", 10);
        }
        return bonus;
    }

    private int taskRouteBucketBonus(JSONObject task, OpponentProfile opponentProfile) {
        String routeBucket = safeText(task == null ? null : task.getString("routeBucket"))
                .toUpperCase(Locale.ROOT);
        return switch (routeBucket) {
            case "ROAD" -> strategyTables.thresholdFor(opponentProfile, "roadTaskRouteBonus", 0);
            case "WATER" -> strategyTables.thresholdFor(opponentProfile, "waterTaskRouteBonus", 18);
            case "MOUNTAIN" -> strategyTables.thresholdFor(opponentProfile, "mountainTaskRouteBonus", 0);
            case "BRANCH" -> strategyTables.thresholdFor(opponentProfile, "branchTaskRouteBonus", 0);
            default -> 0;
        };
    }

    private boolean isWaterOrDockTaskContext(JSONObject inquireData, String taskNodeId) {
        Optional<JSONObject> taskNode = nodeById(inquireData == null ? null : inquireData.getJSONArray("nodes"),
                taskNodeId);
        if (taskNode.isEmpty()) {
            return false;
        }
        String nodeType = firstText(taskNode.get(), "nodeType", "type").toUpperCase(Locale.ROOT);
        String processType = safeText(taskNode.get().getString("processType")).toUpperCase(Locale.ROOT);
        return nodeType.contains("WATER")
                || "DOCK".equals(nodeType)
                || "BOARD".equals(processType)
                || "WATER_TRANSFER".equals(processType);
    }

    private int taskInterceptionBonus(String taskNodeId, int selfDistance, JSONObject playerState,
                                      JSONObject inquireData, Set<String> weatherPenalties) {
        if (!hasText(taskNodeId) || selfDistance <= 0) {
            return 0;
        }
        int tolerance = strategyTables.threshold("taskInterceptionLeadTolerance", 10);
        return opponentCanStillBeContestedAtTask(taskNodeId, selfDistance, playerState, inquireData,
                weatherPenalties, tolerance)
                ? strategyTables.threshold("taskInterceptionBonus", 32)
                : 0;
    }

    private int earlyWaterCorridorContestBonus(JSONObject task, String taskNodeId, int selfDistance,
                                               JSONObject playerState, JSONObject inquireData,
                                               Set<String> weatherPenalties) {
        if (task == null || !"CLAIM_TASK".equals(task.getString("processType"))
                || !isTaskChainRouteContext(task, inquireData, taskNodeId)) {
            return 0;
        }
        Optional<JSONObject> opponent = opponentPlayer(playerState, inquireData);
        if (opponent.isEmpty()) {
            return 0;
        }
        OpponentProfile profile = classifyOpponentWithMapContext(opponent.get(), inquireData);
        if (!shouldContestDelayedWaterCorridorEntry(opponent.get(), profile)
                || !canContestFreshWaterCorridorEntry(opponent.get(), taskNodeId, selfDistance,
                weatherPenalties)) {
            return 0;
        }
        // 这是抢“水路入口控制权”的短时战术分，只在对手刚压进码头/水驿且我方还能争时生效。
        return strategyTables.threshold("earlyWaterCorridorContestBonus", 80);
    }

    private int taskDetourBudget(int taskValue, boolean taskScorePressure, boolean taskRaceOpponentVisible,
                                 OpponentProfile opponentProfile) {
        int contestedTaskAdjustment = taskScorePressure && taskRaceOpponentVisible
                ? strategyTables.thresholdFor(opponentProfile, "taskDetourContestedAdjustment", 30)
                : 0;
        int fastDeliveryAdjustment = tuning.fastDeliveryIntentAdjustment() / 2;
        int budget;
        if (taskScorePressure && taskValue >= 18) {
            budget = strategyTables.thresholdFor(opponentProfile, "taskDetourPressureHighBudget", 14)
                    + contestedTaskAdjustment;
        } else if (taskScorePressure && taskValue >= 12) {
            budget = strategyTables.thresholdFor(opponentProfile, "taskDetourPressureLowBudget", 12)
                    + contestedTaskAdjustment;
        } else if (taskValue >= 42) {
            budget = strategyTables.thresholdFor(opponentProfile, "taskDetourHighBudget", 10)
                    + contestedTaskAdjustment;
        } else if (taskValue >= 32) {
            budget = strategyTables.thresholdFor(opponentProfile, "taskDetourMediumBudget", 6)
                    + contestedTaskAdjustment;
        } else if (taskValue >= 24) {
            budget = strategyTables.thresholdFor(opponentProfile, "taskDetourLowBudget", 3)
                    + contestedTaskAdjustment;
        } else {
            budget = contestedTaskAdjustment;
        }
        return Math.max(0, budget - fastDeliveryAdjustment);
    }

    private int taskDetourMinValue(boolean aggressiveTaskMode, OpponentProfile opponentProfile) {
        if (aggressiveTaskMode) {
            return strategyTables.thresholdFor(opponentProfile, "taskDetourAggressiveMinValue", 12);
        }
        return strategyTables.thresholdFor(opponentProfile, "taskDetourNormalMinValue", 24);
    }

    private int leadProtectAdjustedFinishRound(JSONObject playerState, JSONObject inquireData) {
        int base = strategyTables.threshold("forceFinishAfterRound", 430);
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        return isLikelyAhead(playerState, inquireData)
                ? Math.max(0, base - tuning.leadProtectIntentAdjustment(opponentProfile)) : base;
    }

    private boolean hasHighValueTaskOpportunity(JSONObject playerState, JSONObject inquireData, int round) {
        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null) {
            return false;
        }
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (task == null || !task.getBooleanValue("active") || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")) {
                continue;
            }
            if (taskProcessTypeBonus(task, opponentProfile) <= 0) {
                continue;
            }
            if (!hasRequiredFreshness(task, playerState) || !hasRequiredResources(task, playerState)) {
                continue;
            }
            if (isTaskOpportunityValuable(task, round, Math.max(1, task.getIntValue("processRound")),
                    opponentProfile)) {
                return true;
            }
        }
        return false;
    }

    private int taskOpportunityMinValue() {
        return strategyTables.threshold("taskOpportunityMinValue", 24);
    }

    private boolean isTaskOpportunityValuable(JSONObject task, int round, int processRound) {
        return isTaskOpportunityValuable(task, round, processRound, null);
    }

    private boolean isTaskOpportunityValuable(JSONObject task, int round, int processRound,
                                              OpponentProfile opponentProfile) {
        return taskValue(task, round, processRound, 0, opponentProfile)
                + tuning.taskCapPushIntentAdjustment(opponentProfile) >= taskOpportunityMinValue();
    }

    private boolean shouldPressTaskScore(JSONObject playerState, JSONObject inquireData, int round) {
        int pressureUntilRound = strategyTables.threshold("taskPressureUntilRound", 430);
        int targetTaskScore = strategyTables.threshold("aggressiveTaskScoreTarget", 150);
        return round < pressureUntilRound
                && !playerState.getBooleanValue("verified")
                && playerState.getIntValue("taskScore") < targetTaskScore
                && hasViableTaskOpportunity(playerState, inquireData, round);
    }

    private boolean hasViableTaskOpportunity(JSONObject playerState, JSONObject inquireData, int round) {
        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null) {
            return false;
        }
        String currentNodeId = safeText(playerState.getString("currentNodeId"));
        OpponentProfile opponentProfile = opponentProfile(playerState, inquireData);
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (task == null || !task.getBooleanValue("active") || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")) {
                continue;
            }
            String taskId = task.getString("taskId");
            if (hasText(taskId) && abandonedTasks.contains(taskId)) {
                continue;
            }
            if (taskProcessTypeBonus(task, opponentProfile) <= 0) {
                continue;
            }
            if (!hasRequiredFreshness(task, playerState) || !hasRequiredResources(task, playerState)) {
                continue;
            }
            String taskNodeId = task.getString("nodeId");
            int processRound = Math.max(1, task.getIntValue("processRound"));
            if (!isTaskOpportunityValuable(task, round, processRound, opponentProfile)) {
                continue;
            }
            if (!hasText(taskNodeId) || currentNodeId.equals(taskNodeId)) {
                return true;
            }
            int expireRound = task.getIntValue("expireRound");
            if (expireRound <= 0 || round + processRound <= expireRound) {
                return true;
            }
        }
        return false;
    }

    private boolean hasHighValueResourceOpportunity(JSONObject inquireData) {
        JSONArray nodes = inquireData.getJSONArray("nodes");
        if (nodes == null) {
            return false;
        }
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if (node == null) {
                continue;
            }
            JSONObject stock = node.getJSONObject("resourceStock");
            if (stock == null) {
                continue;
            }
            for (String resourceType : stock.keySet()) {
                if (stock.getIntValue(resourceType) > 0 && resourceValue(resourceType) >= 80) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasActiveBountyOpportunity(JSONObject playerState, JSONObject inquireData) {
        JSONArray bounties = inquireData.getJSONArray("bounties");
        if (bounties == null) {
            return false;
        }
        String selfTeam = playerTeam(playerState);
        for (int i = 0; i < bounties.size(); i++) {
            JSONObject bounty = bounties.getJSONObject(i);
            if (bounty == null || !bounty.getBooleanValue("active") || bounty.getBooleanValue("completed")
                    || bounty.getIntValue("rewardScore") <= 0) {
                continue;
            }
            String ownerTeamId = safeText(bounty.getString("ownerTeamId"));
            if (hasText(ownerTeamId) && ownerTeamId.equalsIgnoreCase(selfTeam)) {
                continue;
            }
            if (canGainBountyScore(bounty, playerState, inquireData)) {
                return true;
            }
        }
        return false;
    }

    private boolean isLikelyBehind(JSONObject playerState, JSONObject inquireData) {
        int ownScore = scoreOf(playerState);
        if (ownScore <= 0) {
            return false;
        }
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return false;
        }
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == playerId) {
                continue;
            }
            if (scoreOf(player) >= ownScore + strategyTables.threshold("rushComebackScoreMargin", 30)) {
                return true;
            }
        }
        return false;
    }

    private boolean isLikelyAhead(JSONObject playerState, JSONObject inquireData) {
        int ownScore = scoreOf(playerState);
        if (ownScore <= 0) {
            return false;
        }
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return false;
        }
        boolean hasOpponent = false;
        int bestOpponentScore = 0;
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == playerId) {
                continue;
            }
            hasOpponent = true;
            bestOpponentScore = Math.max(bestOpponentScore, scoreOf(player));
        }
        return hasOpponent && ownScore >= bestOpponentScore + strategyTables.threshold("leadProtectScoreMargin", 30);
    }

    private int scoreOf(JSONObject playerState) {
        return Math.max(playerState.getIntValue("score"),
                Math.max(playerState.getIntValue("totalScore"), playerState.getIntValue("finalScore")));
    }

    private int bountyComparableScore(JSONObject playerState) {
        if (playerState == null) {
            return 0;
        }
        if (playerState.getBooleanValue("delivered")) {
            return Math.max(0, scoreOf(playerState));
        }
        return Math.max(0, playerState.getIntValue("taskScore")
                + playerState.getIntValue("bountyScore")
                - playerState.getIntValue("penaltyScore"));
    }

    private Optional<String> firstRouteObstacle(String currentNodeId, String targetNodeId, JSONObject inquireData,
                                               Set<String> weatherPenalties) {
        JSONArray nodes = inquireData.getJSONArray("nodes");
        if (nodes == null) {
            return Optional.empty();
        }
        String bestNodeId = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if (node == null || !node.getBooleanValue("hasObstacle")) {
                continue;
            }
            String nodeId = node.getString("nodeId");
            if (!hasText(nodeId) || nodeId.equals(currentNodeId)) {
                continue;
            }
            OptionalInt toObstacle = graph.distance(currentNodeId, nodeId, weatherPenalties);
            OptionalInt fromObstacle = graph.distance(nodeId, targetNodeId, weatherPenalties);
            if (toObstacle.isEmpty() || fromObstacle.isEmpty()) {
                continue;
            }
            if (toObstacle.getAsInt() < bestDistance) {
                bestDistance = toObstacle.getAsInt();
                bestNodeId = nodeId;
            }
        }
        return hasText(bestNodeId) ? Optional.of(bestNodeId) : Optional.empty();
    }

    private Optional<String> enemyGuardOnRoute(String currentNodeId, String targetNodeId, JSONObject inquireData,
                                             Set<String> weatherPenalties, String playerTeam) {
        JSONArray nodes = inquireData.getJSONArray("nodes");
        if (nodes == null) {
            return Optional.empty();
        }
        String bestNodeId = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if (node == null || !isEnemyGuard(node, playerTeam)) {
                continue;
            }
            String nodeId = node.getString("nodeId");
            OptionalInt toGuard = graph.distance(currentNodeId, nodeId, weatherPenalties);
            OptionalInt fromGuard = graph.distance(nodeId, targetNodeId, weatherPenalties);
            if (toGuard.isEmpty() || fromGuard.isEmpty()) {
                continue;
            }
            if (toGuard.getAsInt() < bestDistance) {
                bestDistance = toGuard.getAsInt();
                bestNodeId = nodeId;
            }
        }
        return hasText(bestNodeId) ? Optional.of(bestNodeId) : Optional.empty();
    }

    private Optional<String> friendlyGuardNeedingReinforceOnRoute(String currentNodeId, String targetNodeId,
                                                                  JSONObject inquireData,
                                                                  Set<String> weatherPenalties,
                                                                  JSONObject playerState,
                                                                  OpponentProfile opponentProfile) {
        JSONArray nodes = inquireData.getJSONArray("nodes");
        if (nodes == null) {
            return Optional.empty();
        }
        String selfTeam = playerTeam(playerState);
        String bestNodeId = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if (node == null || !isFriendlyGuard(node, selfTeam)
                    || guardDefense(node) > squadReinforceMaxDefense(opponentProfile)) {
                continue;
            }
            String nodeId = node.getString("nodeId");
            OptionalInt toGuard = graph.distance(currentNodeId, nodeId, weatherPenalties);
            OptionalInt fromGuard = graph.distance(nodeId, targetNodeId, weatherPenalties);
            if (toGuard.isEmpty() || fromGuard.isEmpty()
                    || !opponentThreatensNode(nodeId, playerState, inquireData, weatherPenalties, opponentProfile)) {
                continue;
            }
            if (toGuard.getAsInt() < bestDistance) {
                bestDistance = toGuard.getAsInt();
                bestNodeId = nodeId;
            }
        }
        return hasText(bestNodeId) ? Optional.of(bestNodeId) : Optional.empty();
    }

    private int squadReinforceMaxDefense(OpponentProfile opponentProfile) {
        return Math.max(0, strategyTables.thresholdFor(opponentProfile, "squadReinforceMaxDefense", 4));
    }

    private boolean opponentThreatensNode(String nodeId, JSONObject playerState, JSONObject inquireData,
                                          Set<String> weatherPenalties, OpponentProfile opponentProfile) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null || !hasText(nodeId)) {
            return false;
        }
        int selfPlayerId = playerState.getIntValue("playerId");
        String selfTeam = playerTeam(playerState);
        int threatDistance = Math.max(0,
                strategyTables.thresholdFor(opponentProfile, "squadReinforceThreatDistance", 8));
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == selfPlayerId
                    || player.getIntValue("playerId") == playerId || player.getBooleanValue("delivered")) {
                continue;
            }
            String candidateTeam = playerTeam(player);
            if (hasText(selfTeam) && selfTeam.equals(candidateTeam)) {
                continue;
            }
            OptionalInt distance = projectedDistanceToNode(player, nodeId, weatherPenalties);
            if (distance.isEmpty() || distance.getAsInt() <= threatDistance) {
                return true;
            }
        }
        return false;
    }

    private Optional<String> nextScoutTarget(String currentNodeId, Set<String> weatherPenalties,
                                             JSONObject playerState) {
        JSONArray scouted = playerState.getJSONArray("scoutedNodeIds");
        for (String nodeId : scoutPriorityNodes) {
            if (nodeId.equals(currentNodeId) || locallyScoutedNodes.contains(nodeId)
                    || arrayContains(scouted, nodeId)) {
                continue;
            }
            if (graph.distance(currentNodeId, nodeId, weatherPenalties).isPresent()) {
                return Optional.of(nodeId);
            }
        }
        return Optional.empty();
    }

    private Set<String> penalizedRouteTypes(JSONObject weather) {
        return loggedPenalizedRouteTypes(WeatherRouteContext.from(weather, strategyTables, OpponentProfile.UNKNOWN));
    }

    private Set<String> loggedPenalizedRouteTypes(WeatherRouteContext routeContext) {
        Set<String> penalties = routeContext.penalizedRouteTypes();
        if (!penalties.isEmpty()) {
            LOG.info("全能型 Demo 天气路线惩罚生效，penalizedRouteTypes={}", penalties);
        }
        return penalties;
    }

    private String bestWindowCard(JSONObject playerState) {
        if (canPlayWindowCard("YAN_DIE", playerState)) {
            return "YAN_DIE";
        }
        if (canPlayWindowCard("QIANG_XING", playerState)) {
            return "QIANG_XING";
        }
        if (canPlayWindowCard("XIAN_GONG", playerState)) {
            return "XIAN_GONG";
        }
        if (canPlayWindowCard("BING_ZHENG", playerState)) {
            return "BING_ZHENG";
        }
        return "ABSTAIN";
    }

    private boolean canPlayWindowCard(String card, JSONObject playerState) {
        JSONObject resources = playerState.getJSONObject("resources");
        if ("BING_ZHENG".equals(card)) {
            return playerState.getIntValue("guardActionPoint") > 0;
        }
        if ("QIANG_XING".equals(card)) {
            return resourceCount(resources, "FAST_HORSE") > 0 || resourceCount(resources, "SHORT_HORSE") > 0
                    || hasActiveMoveBuff(playerState);
        }
        if ("YAN_DIE".equals(card)) {
            return resourceCount(resources, "PASS_TOKEN") > 0 || resourceCount(resources, "OFFICIAL_PERMIT") > 0;
        }
        if ("XIAN_GONG".equals(card)) {
            return playerState.getDoubleValue("freshness") >= strategyTables.threshold("xianGongFreshness", 80)
                    && playerState.getIntValue("goodFruit") > 0;
        }
        return false;
    }

    private JSONArray activeContests(JSONObject inquireData) {
        JSONArray contests = inquireData.getJSONArray("activeContests");
        if (contests != null) {
            return contests;
        }
        return inquireData.getJSONArray("contests");
    }

    private boolean contestBelongsToPlayer(JSONObject contest) {
        return contest.getIntValue("redPlayerId") == playerId
                || contest.getIntValue("bluePlayerId") == playerId
                || contest.getIntValue("playerId") == playerId;
    }

    private Optional<JSONObject> nodeById(JSONArray nodes, String nodeId) {
        if (nodes == null || !hasText(nodeId)) {
            return Optional.empty();
        }
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if (node != null && nodeId.equals(node.getString("nodeId"))) {
                return Optional.of(node);
            }
        }
        return Optional.empty();
    }

    private void resetMapRoles(JSONObject startData) {
        verifyGateNodeId = FALLBACK_VERIFY_GATE_NODE_ID;
        palaceStationNodeId = FALLBACK_PALACE_STATION_NODE_ID;
        terminalNodeId = FALLBACK_TERMINAL_NODE_ID;
        keyGuardNodes.clear();
        keyGuardNodes.addAll(FALLBACK_KEY_GUARD_NODES);
        scoutPriorityNodes.clear();
        scoutPriorityNodes.addAll(FALLBACK_SCOUT_PRIORITY_NODES);
        downstreamNodesAfterGuard.clear();
        downstreamNodesAfterGuard.putAll(FALLBACK_DOWNSTREAM_NODES_AFTER_GUARD);

        JSONObject gameplay = gameplayFromStart(startData);
        JSONObject roles = gameplay == null ? null : gameplay.getJSONObject("roles");
        String configuredGate = firstText(roles, "gateNodeId", "reverifyNodeId");
        if (hasText(configuredGate)) {
            verifyGateNodeId = configuredGate;
        }
        // 起点和终点是规则固定核心点。这里只读取中途角色，避免地图变体把交付目标悄悄改掉。
        rememberMapRolesFromNodes(nodesFromStart(startData));
        refreshScoutPriorityNodes();
    }

    private void rememberMapRolesFromNodes(JSONArray nodes) {
        if (nodes == null) {
            return;
        }
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if (node == null) {
                continue;
            }
            String nodeId = node.getString("nodeId");
            if (!hasText(nodeId)) {
                continue;
            }
            String nodeType = firstText(node, "nodeType", "type");
            String processType = node.getString("processType");
            if ("GATE".equals(nodeType)) {
                verifyGateNodeId = nodeId;
            }
            if ("PALACE_STATION".equals(nodeType)) {
                palaceStationNodeId = nodeId;
            }
            if ("KEY_PASS".equals(nodeType) || "PASS_TRANSFER".equals(processType)) {
                keyGuardNodes.add(nodeId);
            }
        }
        refreshScoutPriorityNodes();
    }

    private JSONObject gameplayFromStart(JSONObject startData) {
        if (startData == null) {
            return null;
        }
        JSONObject gameplay = startData.getJSONObject("gameplay");
        JSONObject map = startData.getJSONObject("map");
        if (gameplay == null && map != null) {
            gameplay = map.getJSONObject("gameplay");
        }
        return gameplay;
    }

    private JSONArray nodesFromStart(JSONObject startData) {
        if (startData == null) {
            return null;
        }
        JSONObject map = startData.getJSONObject("map");
        JSONArray nodes = map == null ? null : map.getJSONArray("nodes");
        return nodes == null ? startData.getJSONArray("nodes") : nodes;
    }

    private void refreshScoutPriorityNodes() {
        scoutPriorityNodes.clear();
        scoutPriorityNodes.addAll(keyGuardNodes);
        if (hasText(palaceStationNodeId)) {
            scoutPriorityNodes.add(palaceStationNodeId);
        }
        if (hasText(verifyGateNodeId)) {
            scoutPriorityNodes.add(verifyGateNodeId);
        }
    }

    private void resetProcessStations(JSONObject startData) {
        processStations.clear();
        rememberProcessStations(processNodesFromStart(startData));
        if (processStations.isEmpty() && fallbackProcessStationsEnabled()) {
            processStations.addAll(FALLBACK_PROCESS_STATIONS);
        }
    }

    private JSONArray processNodesFromStart(JSONObject startData) {
        JSONObject gameplay = gameplayFromStart(startData);
        return gameplay == null ? null : gameplay.getJSONArray("processNodes");
    }

    private void rememberProcessStations(JSONArray nodes) {
        if (nodes == null) {
            return;
        }
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if (node == null) {
                continue;
            }
            String nodeId = node.getString("nodeId");
            String processType = node.getString("processType");
            if (hasText(nodeId) && isStationProcessType(processType)) {
                processStations.add(nodeId);
            }
        }
    }

    private boolean isProcessStation(String nodeId) {
        return hasText(nodeId) && processStations.contains(nodeId);
    }

    private boolean hasActiveGuard(JSONObject node) {
        JSONObject guard = node == null ? null : node.getJSONObject("guard");
        return guard != null && (guard.getBooleanValue("active") || guard.getIntValue("defense") > 0);
    }

    private boolean isEnemyGuard(JSONObject node, String playerTeam) {
        if (!hasActiveGuard(node)) {
            return false;
        }
        JSONObject guard = node.getJSONObject("guard");
        String owner = firstText(guard, "ownerTeamId", "teamId", "camp", "ownerCamp");
        return hasText(owner) && hasText(playerTeam) && !owner.equalsIgnoreCase(playerTeam);
    }

    private boolean isFriendlyGuard(JSONObject node, String playerTeam) {
        if (!hasActiveGuard(node)) {
            return false;
        }
        JSONObject guard = node.getJSONObject("guard");
        String owner = firstText(guard, "ownerTeamId", "teamId", "camp", "ownerCamp");
        return hasText(owner) && hasText(playerTeam) && owner.equalsIgnoreCase(playerTeam);
    }

    private boolean hasActionableContest(JSONObject inquireData) {
        JSONArray contests = activeContests(inquireData);
        if (contests == null) {
            return false;
        }
        for (int i = 0; i < contests.size(); i++) {
            JSONObject contest = contests.getJSONObject(i);
            if (contest != null && !contest.getBooleanValue("resolved") && contestBelongsToPlayer(contest)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasKnownEnemyGuard(JSONObject inquireData, String playerTeam) {
        JSONArray nodes = inquireData.getJSONArray("nodes");
        if (nodes == null) {
            return false;
        }
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if (isEnemyGuard(node, playerTeam)) {
                return true;
            }
        }
        return false;
    }

    private boolean opponentAlreadyBeyondGuardNode(JSONObject playerState, JSONObject inquireData,
                                                   String guardNodeId) {
        Set<String> downstreamNodes = downstreamNodesAfterGuard.get(guardNodeId);
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return false;
        }
        boolean hasConfiguredDownstream = downstreamNodes != null && !downstreamNodes.isEmpty();
        Set<String> weatherPenalties = penalizedRouteTypes(inquireData.getJSONObject("weather"));
        String targetNodeId = playerState.getBooleanValue("verified") ? terminalNodeId : verifyGateNodeId;
        int selfPlayerId = playerState.getIntValue("playerId");
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == selfPlayerId
                    || player.getIntValue("playerId") == playerId) {
                continue;
            }
            if (player.getBooleanValue("delivered") || player.getBooleanValue("verified")) {
                return true;
            }
            String currentNodeId = safeText(player.getString("currentNodeId"));
            String nextNodeId = safeText(player.getString("nextNodeId"));
            if (hasConfiguredDownstream
                    && (downstreamNodes.contains(currentNodeId) || downstreamNodes.contains(nextNodeId))) {
                return true;
            }
            // Dynamic maps do not always provide a hand-written downstream list for KEY_PASS nodes.
            // Falling back to graph progress avoids setting an empty guard behind an opponent that has already passed.
            if (!hasConfiguredDownstream
                    && (isBeyondGuardByRouteProgress(guardNodeId, currentNodeId, targetNodeId, weatherPenalties)
                    || isBeyondGuardByRouteProgress(guardNodeId, nextNodeId, targetNodeId, weatherPenalties))) {
                return true;
            }
        }
        return false;
    }

    private boolean isBeyondGuardByRouteProgress(String guardNodeId, String candidateNodeId, String targetNodeId,
                                                 Set<String> weatherPenalties) {
        if (!hasText(candidateNodeId) || guardNodeId.equals(candidateNodeId)) {
            return false;
        }
        OptionalInt guardDistance = graph.distance(guardNodeId, targetNodeId, weatherPenalties);
        OptionalInt candidateDistance = graph.distance(candidateNodeId, targetNodeId, weatherPenalties);
        return guardDistance.isPresent() && candidateDistance.isPresent()
                && candidateDistance.getAsInt() < guardDistance.getAsInt();
    }

    private boolean opponentAlreadyAtGuardNode(JSONObject playerState, JSONObject inquireData,
                                               String guardNodeId) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return false;
        }
        int selfPlayerId = playerState.getIntValue("playerId");
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == selfPlayerId
                    || player.getIntValue("playerId") == playerId) {
                continue;
            }
            if (guardNodeId.equals(safeText(player.getString("currentNodeId")))) {
                return true;
            }
        }
        return false;
    }

    private Optional<JSONObject> opponentPlayer(JSONObject playerState, JSONObject inquireData) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return Optional.empty();
        }
        int selfPlayerId = playerState.getIntValue("playerId");
        String selfTeam = playerTeam(playerState);
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == selfPlayerId
                    || player.getIntValue("playerId") == playerId) {
                continue;
            }
            String candidateTeam = playerTeam(player);
            if (hasText(selfTeam) && selfTeam.equals(candidateTeam)) {
                continue;
            }
            return Optional.of(player);
        }
        return Optional.empty();
    }

    private int guardDefense(JSONObject node) {
        JSONObject guard = node == null ? null : node.getJSONObject("guard");
        return guard == null ? 0 : Math.max(0, guard.getIntValue("defense"));
    }

    private int attackValue(int goodFruit, int badFruit) {
        return goodFruit * 2 + badFruit * 3;
    }

    private int detourBudget(int resourceValue, OpponentProfile opponentProfile) {
        if (resourceValue >= strategyTables.thresholdFor(opponentProfile, "resourceDetourHighValue", 90)) {
            return strategyTables.thresholdFor(opponentProfile, "resourceDetourHighBudget", 6);
        }
        if (resourceValue >= strategyTables.thresholdFor(opponentProfile, "resourceDetourMediumValue", 70)) {
            return strategyTables.thresholdFor(opponentProfile, "resourceDetourMediumBudget", 4);
        }
        return 0;
    }

    private int resourceDetourBudget(int resourceValue, OpponentProfile opponentProfile) {
        return Math.max(0, detourBudget(resourceValue, opponentProfile)
                + tuning.resourceControlIntentAdjustment(opponentProfile) / 4
                - tuning.fastDeliveryIntentAdjustment() / 5);
    }

    private int resourceValue(String resourceType) {
        return strategyTables.resourceValue(resourceType);
    }

    private int resourceValue(String resourceType, OpponentProfile opponentProfile) {
        return strategyTables.resourceValueFor(opponentProfile, resourceType);
    }

    private int resourceCount(JSONObject resources, String resourceType) {
        return resources == null ? 0 : resources.getIntValue(resourceType);
    }

    private boolean hasActiveMoveBuff(JSONObject playerState) {
        JSONArray buffs = playerState.getJSONArray("buffs");
        if (buffs == null) {
            return false;
        }
        for (int i = 0; i < buffs.size(); i++) {
            JSONObject buff = buffs.getJSONObject(i);
            String type = buff == null ? "" : firstText(buff, "resourceType", "type");
            String effect = buff == null ? "" : buff.getString("effectType");
            if ("FAST_HORSE".equals(type) || "SHORT_HORSE".equals(type) || "MOVE_MULTIPLIER".equals(effect)
                    || "RUSH_SPEED".equals(type)) {
                return true;
            }
        }
        return false;
    }

    private Optional<JSONObject> playerState(JSONObject inquireData) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return Optional.empty();
        }
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player != null && player.getIntValue("playerId") == playerId) {
                return Optional.of(player);
            }
        }
        return Optional.empty();
    }

    private void markCompletedProcessStations(JSONObject inquireData) {
        markCompletedProcessStations(inquireData.getJSONArray("events"));
        markCompletedProcessStations(inquireData.getJSONArray("messages"));
    }

    private void updateProcessBackoff(JSONObject inquireData) {
        int round = inquireData.getIntValue("round");
        updateProcessBackoff(inquireData.getJSONArray("actionResults"), round, inquireData);
        updateProcessBackoff(inquireData.getJSONArray("events"), round, inquireData);
        updateProcessBackoff(inquireData.getJSONArray("messages"), round, inquireData);
    }

    private void updateProcessBackoff(JSONArray entries, int round, JSONObject inquireData) {
        if (entries == null) {
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            JSONObject payload = payloadOrSelf(entry);
            if (payload == null || payload.getIntValue("playerId") != playerId
                    || !"OBJECT_BUSY".equals(payload.getString("errorCode"))) {
                continue;
            }
            String targetNodeId = payload.getString("targetNodeId");
            if (isProcessBusyPayload(payload)) {
                String processNodeId = processNodeId(inquireData, targetNodeId);
                OptionalInt ownerRemainingRound = ownerProcessRemainingRound(inquireData, payload, processNodeId);
                if (ownerRemainingRound.isPresent() && ownerRemainingRound.getAsInt() > 0) {
                    // 对象已经被对手读条占用时，按服务端剩余读条等到释放，避免每拍刷 OBJECT_BUSY。
                    processBackoffUntilRound = Math.max(processBackoffUntilRound,
                            round + ownerRemainingRound.getAsInt() + 1);
                    continue;
                }
                // PROCESS 是单对象读条；同节点同拍冲突时用 playerId 做稳定优先级，避免双方永远同拍申请。
                if (shouldYieldProcessPriority(inquireData, processNodeId)) {
                    boolean roundConflict = "ROUND_CONFLICT".equals(payload.getString("ownerProcessType"));
                    int conflictCount = roundConflict
                            ? processConflictCounts.merge(processNodeId, 1, Integer::sum)
                            : 1;
                    int waitRounds = processYieldRounds(inquireData, payload, processNodeId,
                            conflictCount, roundConflict);
                    processBackoffUntilRound = Math.max(processBackoffUntilRound, round + waitRounds);
                } else {
                    processBackoffUntilRound = 0;
                    if (hasText(processNodeId)) {
                        processConflictCounts.remove(processNodeId);
                    }
                }
            }
        }
    }

    private boolean isProcessBusyPayload(JSONObject payload) {
        String action = payload.getString("action");
        String objectKey = payload.getString("objectKey");
        if ("PROCESS".equals(action) || (objectKey != null && objectKey.startsWith("PROCESS:"))) {
            return true;
        }
        // 任务、资源、宫门等对象也可能落在流程站点上；只看 targetNodeId 会把 TASK:T_007
        // 这类拒绝误判成站点读条冲突，导致主车队无意义等待。
        return isStationProcessType(payload.getString("ownerProcessType"));
    }

    private boolean isStationProcessType(String processType) {
        return "TRANSFER".equals(processType)
                || "BOARD".equals(processType)
                || "WATER_TRANSFER".equals(processType)
                || "PASS_TRANSFER".equals(processType)
                || "PALACE_TRANSFER".equals(processType);
    }

    private void markResolvedGuardBlocks(JSONObject inquireData) {
        markResolvedGuardBlocks(inquireData.getJSONArray("events"));
        markResolvedGuardBlocks(inquireData.getJSONArray("messages"));
        markResolvedGuardBlocks(inquireData.getJSONArray("actionResults"));
    }

    private void markResolvedGuardBlocks(JSONArray entries) {
        if (entries == null) {
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            if (entry == null || !"GUARD_BREAK".equals(entry.getString("type"))) {
                continue;
            }
            JSONObject payload = payloadOrSelf(entry);
            if (payload == null || payload.getIntValue("playerId") != playerId
                    || !"SUCCESS".equals(payload.getString("result"))) {
                continue;
            }
            String targetNodeId = payload.getString("targetNodeId");
            if (hasText(targetNodeId) && moveBlockedGuardNodes.remove(targetNodeId)) {
                LOG.info("全能型 Demo 清除敌方设卡阻挡记忆。blockedNode={}, reason=GUARD_BREAK_SUCCESS", targetNodeId);
            }
        }
    }

    private void rememberRejectedTacticalActions(JSONObject inquireData) {
        rememberRejectedTacticalActions(inquireData.getJSONArray("actionResults"), inquireData);
        rememberRejectedTacticalActions(inquireData.getJSONArray("events"), inquireData);
        rememberRejectedTacticalActions(inquireData.getJSONArray("messages"), inquireData);
    }

    private void rememberRejectedTacticalActions(JSONArray entries, JSONObject inquireData) {
        if (entries == null) {
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            JSONObject payload = payloadOrSelf(entry);
            if (payload == null || payload.getIntValue("playerId") != playerId
                    || payload.getBooleanValue("accepted")) {
                continue;
            }
            String errorCode = payload.getString("errorCode");
            if (!hasText(errorCode)) {
                continue;
            }
            String action = payload.getString("action");
            String targetNodeId = payload.getString("targetNodeId");
            if (isRejectedGateVerifyBusy(errorCode, action, payload)) {
                String matchId = matchKey(inquireData);
                // OBJECT_BUSY 只说明宫门读条没抢到，服务端不会消耗急策；本地也要释放，下一拍继续绑破令。
                if (gateBreakVerifyUsedMatches.remove(matchId)) {
                    LOG.info("全能型 Demo 宫门破令验核被占用拒绝，释放本地急策标记。matchId={}, target={}",
                            matchId, targetNodeId);
                }
            }
            if ("MOVE_BLOCKED_BY_GUARD".equals(errorCode)) {
                String blockedNodeId = hasText(targetNodeId) ? targetNodeId : currentNextNodeId(inquireData);
                if (hasText(blockedNodeId)) {
                    moveBlockedGuardNodes.add(blockedNodeId);
                    LOG.info("全能型 Demo 记忆敌方设卡阻挡。blockedNode={}, sourceTarget={}",
                            blockedNodeId, hasText(targetNodeId) ? "event" : "player.nextNodeId");
                }
            }
            if ("PROCESS_REQUIRED".equals(errorCode)) {
                String processNodeId = processRequiredNodeId(inquireData, action, targetNodeId);
                if (hasText(processNodeId)) {
                    processStations.add(processNodeId);
                }
                if (hasText(processNodeId)) {
                    // PROCESS_REQUIRED 是服务端对“当前站点尚未完成处理”的最终裁决；本地缓存必须让位。
                    boolean wasProcessed = processedStations.remove(processNodeId);
                    boolean wasSkipped = skippedProcessStations.remove(processNodeId);
                    if (wasProcessed || wasSkipped) {
                        processBackoffUntilRound = 0;
                        processConflictCounts.remove(processNodeId);
                        LOG.info("全能型 Demo 恢复强制处理站点。nodeId={}, reason=PROCESS_REQUIRED, wasProcessed={}, wasSkipped={}",
                                processNodeId, wasProcessed, wasSkipped);
                    }
                }
            }
            if ("PROCESS".equals(action) && "WINDOW_DRAW_RETRY_LIMIT".equals(errorCode)) {
                backoffProcessRetryLimit(inquireData, targetNodeId);
            }
            if ("CLAIM_RESOURCE".equals(action)) {
                String key = resourceClaimKey(targetNodeId, payload.getString("resourceType"));
                if (!hasText(key)) {
                    key = lastClaimResourceKey;
                }
                if (hasText(key)) {
                    abandonedClaims.add(key);
                    LOG.info("全能型 Demo 放弃被拒资源领取。key={}, errorCode={}", key, errorCode);
                }
            }
            boolean taskClaimRejected = isTaskClaimRejection(action, payload)
                    || isAmbiguousRecentTaskResourceRejection(action, payload, errorCode,
                    inquireData.getIntValue("round"));
            if (taskClaimRejected) {
                String taskId = payload.getString("taskId");
                if (!hasText(taskId)) {
                    taskId = taskIdFromObjectKey(payload.getString("objectKey"));
                }
                if (!hasText(taskId)) {
                    taskId = lastClaimTaskId;
                }
                if (hasText(taskId)) {
                    if ("RESOURCE_NOT_ENOUGH".equals(errorCode)
                            && isRecoverableClaimTaskResourceShortage(taskId, inquireData)) {
                        // CLAIM_TASK 的资源要求在部分服务端事件里不会带具体字段；本地能补燃料时不要把任务永久拉黑。
                        resourceBlockedTasks.add(taskId);
                        lastClaimTaskId = null;
                        lastClaimTaskRound = 0;
                        LOG.info("全能型 Demo 暂缓资源门槛皇榜任务，先补本地燃料。taskId={}, errorCode={}",
                                taskId, errorCode);
                        continue;
                    }
                    abandonedTasks.add(taskId);
                    resourceBlockedTasks.remove(taskId);
                    lastClaimTaskId = null;
                    lastClaimTaskRound = 0;
                    LOG.info("全能型 Demo 放弃被拒皇榜任务。taskId={}, errorCode={}", taskId, errorCode);
                }
            }
        }
    }

    private String processRequiredNodeId(JSONObject inquireData, String action, String targetNodeId) {
        String currentNodeId = currentNodeId(inquireData);
        if ("MOVE".equals(action) && hasText(currentNodeId)) {
            return currentNodeId;
        }
        return hasText(targetNodeId) ? targetNodeId : currentNodeId;
    }

    private void backoffProcessRetryLimit(JSONObject inquireData, String targetNodeId) {
        String processNodeId = hasText(targetNodeId) ? targetNodeId : currentNodeId(inquireData);
        if (!hasText(processNodeId)) {
            return;
        }
        int round = inquireData.getIntValue("round");
        int waitRounds = 2 + Math.floorMod(playerId, 2);
        processBackoffUntilRound = Math.max(processBackoffUntilRound, round + waitRounds);
        processConflictCounts.merge(processNodeId, 1, Integer::sum);
        LOG.info("全能型 Demo PROCESS 三拍窗口达到重试上限，只退 1-2 拍打破锁步。nodeId={}, waitRounds={}",
                processNodeId, waitRounds);
    }

    private void skipProcessStation(String nodeId, String reason) {
        if (hasText(nodeId) && skippedProcessStations.add(nodeId)) {
            LOG.info("全能型 Demo 跳过重复平局处理点。nodeId={}, reason={}", nodeId, reason);
        }
    }

    private boolean isRejectedGateVerifyBusy(String errorCode, String action, JSONObject payload) {
        if (!"OBJECT_BUSY".equals(errorCode)) {
            return false;
        }
        String objectKey = payload.getString("objectKey");
        String targetNodeId = payload.getString("targetNodeId");
        return "VERIFY_GATE".equals(action)
                || (objectKey != null && objectKey.startsWith("GATE:"))
                || verifyGateNodeId.equals(safeText(targetNodeId));
    }

    private boolean isAmbiguousRecentTaskResourceRejection(String action, JSONObject payload, String errorCode,
                                                          int round) {
        if (!"RESOURCE_NOT_ENOUGH".equals(errorCode) || !hasText(lastClaimTaskId)) {
            return false;
        }
        if (hasText(action) || hasText(payload.getString("taskId")) || hasText(payload.getString("objectKey"))) {
            return false;
        }
        // 服务端部分拒绝事件只给 RESOURCE_NOT_ENOUGH，不带 taskId/action；只把紧邻 CLAIM_TASK 的拒绝归因到任务。
        return lastClaimTaskRound > 0 && round >= lastClaimTaskRound && round - lastClaimTaskRound <= 3;
    }

    private boolean isRecoverableClaimTaskResourceShortage(String taskId, JSONObject inquireData) {
        Optional<JSONObject> maybePlayer = playerState(inquireData);
        Optional<JSONObject> maybeTask = taskById(inquireData.getJSONArray("tasks"), taskId);
        if (maybePlayer.isEmpty() || maybeTask.isEmpty()) {
            return false;
        }
        JSONObject player = maybePlayer.get();
        JSONObject task = maybeTask.get();
        if (!"CLAIM_TASK".equals(task.getString("processType"))) {
            return false;
        }
        String currentNodeId = safeText(player.getString("currentNodeId"));
        if (!currentNodeId.equals(task.getString("nodeId"))) {
            return false;
        }
        return hasClaimTaskFuel(player)
                || nodeById(inquireData.getJSONArray("nodes"), currentNodeId).map(this::hasClaimTaskFuelStock)
                .orElse(false);
    }

    private Optional<JSONObject> taskById(JSONArray tasks, String taskId) {
        if (tasks == null || !hasText(taskId)) {
            return Optional.empty();
        }
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (task != null && taskId.equals(task.getString("taskId"))) {
                return Optional.of(task);
            }
        }
        return Optional.empty();
    }

    private boolean hasClaimTaskFuel(JSONObject playerState) {
        JSONObject resources = playerState == null ? null : playerState.getJSONObject("resources");
        return totalClaimTaskFuelCount(resources) > 0;
    }

    private int totalClaimTaskFuelCount(JSONObject resources) {
        int total = 0;
        for (String resourceType : CLAIM_TASK_FUEL_TYPES) {
            total += Math.max(0, resourceCount(resources, resourceType));
        }
        return total;
    }

    private boolean hasClaimTaskFuelStock(JSONObject node) {
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        if (stock == null) {
            return false;
        }
        for (String resourceType : CLAIM_TASK_FUEL_TYPES) {
            if (stock.getIntValue(resourceType) > 0) {
                return true;
            }
        }
        return false;
    }

    private boolean isTaskClaimRejection(String action, JSONObject payload) {
        if ("CLAIM_TASK".equals(action)) {
            return true;
        }
        String objectKey = payload.getString("objectKey");
        return hasText(payload.getString("taskId")) || hasText(objectKey) && objectKey.startsWith("TASK:");
    }

    private String taskIdFromObjectKey(String objectKey) {
        if (!hasText(objectKey) || !objectKey.startsWith("TASK:")) {
            return "";
        }
        return objectKey.substring("TASK:".length());
    }

    private String currentNextNodeId(JSONObject inquireData) {
        return playerState(inquireData).map(player -> safeText(player.getString("nextNodeId"))).orElse("");
    }

    private String currentNodeId(JSONObject inquireData) {
        return playerState(inquireData).map(player -> safeText(player.getString("currentNodeId"))).orElse("");
    }

    private boolean opponentStationProcessRunning(JSONObject inquireData, String nodeId) {
        OptionalInt remainingRound = opponentStationProcessRemainingRound(inquireData.getJSONArray("messages"),
                nodeId);
        if (remainingRound.isEmpty()) {
            remainingRound = opponentStationProcessRemainingRound(inquireData.getJSONArray("events"), nodeId);
        }
        if (remainingRound.isPresent() && remainingRound.getAsInt() > 0) {
            return true;
        }
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null || !hasText(nodeId)) {
            return false;
        }
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == playerId) {
                continue;
            }
            if (nodeId.equals(player.getString("currentNodeId")) && "PROCESSING".equals(player.getString("state"))
                    && !player.getBooleanValue("delivered") && !player.getBooleanValue("retired")) {
                // 部分服务端帧只在玩家状态里标记 PROCESSING，不带 PROCESS_PROGRESS；这里保守避开对象占用。
                return true;
            }
        }
        return false;
    }

    private OptionalInt opponentStationProcessRemainingRound(JSONArray entries, String nodeId) {
        if (entries == null || !hasText(nodeId)) {
            return OptionalInt.empty();
        }
        for (int i = 0; i < entries.size(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            JSONObject payload = payloadOrSelf(entry);
            if (payload == null || payload.getIntValue("playerId") == playerId
                    || !payload.containsKey("remainingRound")) {
                continue;
            }
            String targetNodeId = firstText(payload, "targetNodeId", "nodeId");
            if (!nodeId.equals(targetNodeId) || !isStationProcessType(payload.getString("processType"))) {
                continue;
            }
            return OptionalInt.of(Math.max(0, payload.getIntValue("remainingRound")));
        }
        return OptionalInt.empty();
    }

    private boolean shouldYieldInitialProcessPriority(JSONObject inquireData, String nodeId, int round) {
        if (!shouldYieldProcessPriority(inquireData, nodeId)) {
            return false;
        }
        int retryWindow = Math.max(2, processRoundAt(inquireData, nodeId) + 1);
        Integer lastYieldRound = processPriorityYieldRounds.get(nodeId);
        if (lastYieldRound != null && round - lastYieldRound <= retryWindow) {
            // 如果对手只是停在同一节点但没有发起 PROCESS，只让一拍，避免被静止对手永久拖住。
            return false;
        }
        processPriorityYieldRounds.put(nodeId, round);
        return true;
    }

    private boolean shouldYieldProcessPriority(JSONObject inquireData, String targetNodeId) {
        String nodeId = hasText(targetNodeId)
                ? targetNodeId
                : playerState(inquireData).map(player -> player.getString("currentNodeId")).orElse("");
        if (!hasText(nodeId)) {
            return false;
        }
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return false;
        }
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == playerId) {
                continue;
            }
            if (nodeId.equals(player.getString("currentNodeId")) && !player.getBooleanValue("delivered")
                    && !player.getBooleanValue("retired") && player.getIntValue("playerId") < playerId) {
                return true;
            }
        }
        return false;
    }

    private String processNodeId(JSONObject inquireData, String targetNodeId) {
        return hasText(targetNodeId)
                ? targetNodeId
                : playerState(inquireData).map(player -> player.getString("currentNodeId")).orElse("");
    }

    private int processYieldRounds(JSONObject inquireData, JSONObject busyPayload, String targetNodeId,
                                   int conflictCount, boolean roundConflict) {
        String nodeId = processNodeId(inquireData, targetNodeId);
        OptionalInt ownerRemainingRound = ownerProcessRemainingRound(inquireData, busyPayload, nodeId);
        if (!roundConflict && ownerRemainingRound.isPresent()) {
            // OBJECT_BUSY 同帧通常带 owner 的 PROCESS_PROGRESS；按剩余读条退避，避免固定退避多罚站。
            return Math.max(1, ownerRemainingRound.getAsInt());
        }
        int processRound = 4;
        processRound = processRoundAt(inquireData, nodeId);
        // 第一次 ROUND_CONFLICT 只错开一个完整读条后多 1 拍；D07/D06 常见 7 拍重试，继续等到同拍会再次撞车。
        int shortYield = Math.max(3, processRound + 1);
        if (!roundConflict || conflictCount <= 1) {
            return shortYield;
        }
        // 第二次及之后的 ROUND_CONFLICT 改用非 7 拍周期，专门打破双方“同时等、同时再试”的镜像锁死。
        return Math.max(shortYield + 4, processRound + 7 + Math.floorMod(playerId, 3));
    }

    private int processRoundAt(JSONObject inquireData, String nodeId) {
        int processRound = 4;
        JSONArray nodes = inquireData.getJSONArray("nodes");
        if (nodes != null && hasText(nodeId)) {
            for (int i = 0; i < nodes.size(); i++) {
                JSONObject node = nodes.getJSONObject(i);
                if (node != null && nodeId.equals(node.getString("nodeId")) && node.getIntValue("processRound") > 0) {
                    processRound = node.getIntValue("processRound");
                    break;
                }
            }
        }
        return processRound;
    }

    private OptionalInt ownerProcessRemainingRound(JSONObject inquireData, JSONObject busyPayload, String targetNodeId) {
        OptionalInt fromBusyPayload = processRemainingFromEntry(busyPayload, busyPayload, targetNodeId);
        if (fromBusyPayload.isPresent()) {
            return fromBusyPayload;
        }
        OptionalInt fromEvents = ownerProcessRemainingRound(inquireData.getJSONArray("events"), busyPayload,
                targetNodeId);
        if (fromEvents.isPresent()) {
            return fromEvents;
        }
        return ownerProcessRemainingRound(inquireData.getJSONArray("messages"), busyPayload, targetNodeId);
    }

    private OptionalInt ownerProcessRemainingRound(JSONArray entries, JSONObject busyPayload, String targetNodeId) {
        if (entries == null) {
            return OptionalInt.empty();
        }
        for (int i = 0; i < entries.size(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            OptionalInt remainingRound = processRemainingFromEntry(entry, busyPayload, targetNodeId);
            if (remainingRound.isPresent()) {
                return remainingRound;
            }
        }
        return OptionalInt.empty();
    }

    private OptionalInt processRemainingFromEntry(JSONObject entry, JSONObject busyPayload, String targetNodeId) {
        JSONObject payload = payloadOrSelf(entry);
        if (payload == null || !payload.containsKey("remainingRound")) {
            return OptionalInt.empty();
        }
        int ownerPlayerId = busyPayload == null ? 0 : busyPayload.getIntValue("ownerPlayerId");
        if (ownerPlayerId > 0 && payload.getIntValue("playerId") != ownerPlayerId) {
            return OptionalInt.empty();
        }
        String ownerProcessType = busyPayload == null ? "" : busyPayload.getString("ownerProcessType");
        String processType = payload.getString("processType");
        if (hasText(ownerProcessType) && hasText(processType) && !ownerProcessType.equals(processType)) {
            return OptionalInt.empty();
        }
        String payloadTargetNodeId = firstText(payload, "targetNodeId", "nodeId");
        if (hasText(targetNodeId) && hasText(payloadTargetNodeId) && !targetNodeId.equals(payloadTargetNodeId)) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(Math.max(0, payload.getIntValue("remainingRound")));
    }

    private void markCompletedProcessStations(JSONArray events) {
        if (events == null) {
            return;
        }
        for (int i = 0; i < events.size(); i++) {
            JSONObject event = events.getJSONObject(i);
            if (event == null || !"PROCESS_COMPLETE".equals(event.getString("type"))) {
                continue;
            }
            JSONObject payload = event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != playerId) {
                continue;
            }
            String nodeId = firstText(payload, "targetNodeId", "nodeId");
            if (hasText(nodeId)) {
                processedStations.add(nodeId);
                processConflictCounts.remove(nodeId);
                processPriorityYieldRounds.remove(nodeId);
            }
        }
    }

    private String resourceClaimKey(String nodeId, String resourceType) {
        if (!hasText(nodeId) || !hasText(resourceType)) {
            return "";
        }
        return nodeId + "#" + resourceType;
    }

    private String matchKey(JSONObject inquireData) {
        String matchId = safeText(inquireData.getString("matchId"));
        return matchId.isBlank() ? "default" : matchId;
    }

    private String squadOrderKey(String action, String targetNodeId) {
        return action + "#" + targetNodeId;
    }

    private boolean isBusy(String state) {
        return "VERIFYING".equals(state)
                || "PROCESSING".equals(state)
                || "CONTESTING".equals(state)
                || "RESTING".equals(state)
                || "FORCED_PASSING".equals(state)
                || "RETIRED".equals(state);
    }

    private boolean isRushPhase(JSONObject inquireData, int round) {
        String phase = inquireData.getString("phase");
        if ("RUSH".equalsIgnoreCase(phase)) {
            return true;
        }
        int rushStartRound = inquireData.getIntValue("rushStartRound");
        return rushStartRound > 0 && round >= rushStartRound;
    }

    private String playerTeam(JSONObject playerState) {
        return firstText(playerState, "camp", "teamId", "campId");
    }

    private RoleActionCommand decision(int round, JSONObject playerState, RoleActionCommand action, String reason) {
        LOG.info(
                "全能型 Demo 决策 round={}, state={}, currentNode={}, nextNode={}, verified={}, freshness={}, action={}, target={}, resource={}, task={}, contest={}, card={}, rush={}, goodFruit={}, badFruit={}, extraGoodFruit={}, reason={}",
                round,
                playerState.getString("state"),
                playerState.getString("currentNodeId"),
                playerState.getString("nextNodeId"),
                playerState.getBooleanValue("verified"),
                playerState.getDoubleValue("freshness"),
                action.getAction(),
                action.getTargetNodeId(),
                action.getResourceType(),
                action.getTaskId(),
                action.getContestId(),
                action.getCard(),
                action.getRushTactic(),
                action.getGoodFruit(),
                action.getBadFruit(),
                action.getExtraGoodFruit(),
                reason);
        return action;
    }
}
