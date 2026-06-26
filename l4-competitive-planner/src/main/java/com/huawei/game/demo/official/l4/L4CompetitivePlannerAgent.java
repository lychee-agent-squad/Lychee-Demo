package com.huawei.game.demo.official.l4;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.l4.client.DemoAgent;
import com.huawei.game.demo.official.l4.map.MapGraph;
import com.huawei.game.demo.official.l4.protocol.ProtocolMessages;
import com.huawei.game.demo.official.l4.protocol.RoleActionCommand;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class L4CompetitivePlannerAgent implements DemoAgent {
    private static final Logger LOG = LoggerFactory.getLogger(L4CompetitivePlannerAgent.class);
    private static final String VERIFY_GATE_NODE_ID = "S14";
    private static final String TERMINAL_NODE_ID = "S15";
    private static final double ICE_BOX_FRESHNESS_THRESHOLD = 76.0D;
    private static final int WINDOW_DRAW_COOLDOWN_ROUND = 12;
    private static final Set<String> KEY_GUARD_NODES = Set.of("S10", "S11", "S13", "S14");
    private static final Set<String> SCOUT_PRIORITY_NODES = Set.of("S10", "S11", "S13", "S14");

    private final int playerId;
    private final Set<String> locallyScoutedNodes = new HashSet<>();
    private final Set<String> processedNodeIds = new HashSet<>();
    private final Map<String, Integer> windowDrawCooldownUntilRound = new HashMap<>();
    private MapGraph graph = new MapGraph();
    private String pendingProcessNodeId = "";
    private boolean pendingProcessObserved;

    public L4CompetitivePlannerAgent(int playerId) {
        this.playerId = playerId;
    }

    @Override
    public void onStart(JSONObject startData) {
        graph = MapGraph.fromStart(startData);
        locallyScoutedNodes.clear();
        processedNodeIds.clear();
        windowDrawCooldownUntilRound.clear();
        pendingProcessNodeId = "";
        pendingProcessObserved = false;
        LOG.info("L4 收到 start，已初始化路线图。playerId={}", playerId);
    }

    @Override
    public String onInquire(JSONObject inquireData) {
        graph.addEdges(inquireData.getJSONArray("edges"));
        graph.updateBlockedNodes(inquireData.getJSONArray("nodes"));
        rememberCompletedProcesses(inquireData);
        String matchId = inquireData.getString("matchId");
        int round = inquireData.getIntValue("round");
        observeWindowDraws(inquireData, round);
        Optional<JSONObject> playerState = playerState(inquireData);
        List<RoleActionCommand> actions = playerState
                .map(player -> chooseActions(player, inquireData, round))
                .orElseGet(() -> {
                    LOG.warn("L4 未找到己方玩家状态，保守提交 WAIT。round={}, playerId={}", round, playerId);
                    return List.of(RoleActionCommand.waitAction());
                });
        return ProtocolMessages.action(matchId, playerId, round, actions);
    }

    private List<RoleActionCommand> chooseActions(JSONObject playerState, JSONObject inquireData, int round) {
        RoleActionCommand mainAction = chooseMainAction(playerState, inquireData, round);
        List<RoleActionCommand> actions = new ArrayList<>();
        actions.add(mainAction);

        chooseWindowCard(playerState, inquireData, round).ifPresent(actions::add);
        chooseSquadAction(playerState, inquireData, round, mainAction).ifPresent(actions::add);

        LOG.info("L4 回合动作汇总 round={}, main={}, extraActions={}, reason=主车队稳定推进，附加动作用于窗口和小队对抗",
                round, mainAction.getAction(), Math.max(0, actions.size() - 1));
        return actions;
    }

    private RoleActionCommand chooseMainAction(JSONObject playerState, JSONObject inquireData, int round) {
        // L4 仍以完成交付为底线，所有对抗动作都必须能在失败时回退到 L2 的稳定路线。
        if (playerState.getBooleanValue("delivered")) {
            return decision(round, playerState, RoleActionCommand.waitAction(), "已经交付，后续回合保持等待");
        }

        String state = playerState.getString("state");
        String currentNodeId = safeText(playerState.getString("currentNodeId"));
        rememberObservedProcessProgress(currentNodeId, state);

        if ("MOVING".equals(state) && hasText(playerState.getString("nextNodeId"))) {
            return decision(round, playerState, RoleActionCommand.moveTo(playerState.getString("nextNodeId")),
                    "移动中，继续沿服务端下发的 nextNodeId 前进");
        }
        if (isBusy(state)) {
            return decision(round, playerState, RoleActionCommand.waitAction(), "正在处理/争夺/休整中，等待服务端结算");
        }

        if (currentNodeId.isBlank()) {
            return decision(round, playerState, RoleActionCommand.waitAction(), "当前位置缺失，保守等待");
        }

        boolean verified = playerState.getBooleanValue("verified");
        if (verified && TERMINAL_NODE_ID.equals(currentNodeId)) {
            return decision(round, playerState, RoleActionCommand.deliver(), "已验核并到达终点，提交交付");
        }
        if (!verified && VERIFY_GATE_NODE_ID.equals(currentNodeId)) {
            return decision(round, playerState, RoleActionCommand.verifyGate(VERIFY_GATE_NODE_ID),
                    "已到朱雀门，提交宫门验核");
        }

        Optional<RoleActionCommand> rushTactic = chooseRushTactic(playerState, inquireData, currentNodeId, round);
        if (rushTactic.isPresent()) {
            return decision(round, playerState, rushTactic.get(), "L4 Rush规划：交付窗口变窄，优先用急策压缩移动或保鲜成本");
        }

        Optional<RoleActionCommand> guardAction = chooseSetGuard(playerState, inquireData, currentNodeId);
        if (guardAction.isPresent()) {
            return decision(round, playerState, guardAction.get(), "位于关键汇合点且资源足够，主动布防拖慢对手");
        }

        Optional<RoleActionCommand> resourceUse = usefulResourceUse(playerState);
        if (resourceUse.isPresent()) {
            return decision(round, playerState, resourceUse.get(), "当前库存存在可直接生效的资源");
        }

        Optional<RoleActionCommand> currentResource = claimCurrentResource(currentNodeId, inquireData, round);
        if (currentResource.isPresent()) {
            if (shouldYieldSameNodeObject(currentNodeId, inquireData)) {
                return decision(round, playerState, RoleActionCommand.waitAction(),
                        "同节点双方同时争抢资源，按 playerId 让拍避免三拍窗口平局循环");
            }
            return decision(round, playerState, currentResource.get(), "当前位置有高价值公开资源，优先领取");
        }

        Optional<RoleActionCommand> currentTask = claimCurrentTask(currentNodeId, inquireData);
        if (currentTask.isPresent()) {
            return decision(round, playerState, currentTask.get(), "当前位置存在低风险活跃任务，优先处理");
        }

        if (requiresProcess(currentNodeId, inquireData)) {
            if (shouldYieldSameNodeObject(currentNodeId, inquireData)) {
                return decision(round, playerState, RoleActionCommand.waitAction(),
                        "同节点双方同时需要 PROCESS，按 playerId 让拍避免三拍窗口平局循环");
            }
            return submitProcess(round, playerState, currentNodeId);
        }

        Set<String> weatherPenalties = weatherPenalties(inquireData.getJSONObject("weather"));
        String targetNodeId = verified ? TERMINAL_NODE_ID : VERIFY_GATE_NODE_ID;

        Optional<RoleActionCommand> antiGuard = chooseAntiGuard(playerState, inquireData, currentNodeId,
                targetNodeId, weatherPenalties, round);
        if (antiGuard.isPresent()) {
            return decision(round, playerState, antiGuard.get(), "下一跳存在敌方关隘，优先破关或强行通过");
        }

        Optional<String> resourceDetour = nextHopTowardUsefulResource(currentNodeId, targetNodeId, inquireData,
                weatherPenalties, round);
        if (resourceDetour.isPresent()) {
            return decision(round, playerState, RoleActionCommand.moveTo(resourceDetour.get()),
                    "高价值资源绕路成本可接受，选择资源路线");
        }

        return moveOrClearToward(round, playerState, currentNodeId, targetNodeId, weatherPenalties,
                "未发现低风险资源/任务机会，按交付目标移动", "找不到去目标点的可达路径，保守等待");
    }

    private Optional<RoleActionCommand> chooseSetGuard(JSONObject playerState, JSONObject inquireData,
                                                      String currentNodeId) {
        if (playerState.getBooleanValue("verified") || !KEY_GUARD_NODES.contains(currentNodeId)) {
            return Optional.empty();
        }
        if (playerState.getIntValue("guardActionPoint") <= 0 || playerState.getIntValue("goodFruit") < 2) {
            return Optional.empty();
        }
        JSONObject node = nodeById(inquireData.getJSONArray("nodes"), currentNodeId).orElse(null);
        if (hasActiveGuard(node)) {
            return Optional.empty();
        }
        int extraGoodFruit = Math.min(2, Math.max(1, playerState.getIntValue("goodFruit") - 1));
        return Optional.of(RoleActionCommand.setGuard(currentNodeId, extraGoodFruit));
    }

    private Optional<RoleActionCommand> chooseAntiGuard(JSONObject playerState, JSONObject inquireData,
                                                       String currentNodeId, String targetNodeId,
                                                       Set<String> weatherPenalties, int round) {
        Optional<String> nextHop = graph.nextHopAllowingBlocked(currentNodeId, targetNodeId, weatherPenalties);
        if (nextHop.isEmpty()) {
            return Optional.empty();
        }
        JSONObject nextNode = nodeById(inquireData.getJSONArray("nodes"), nextHop.get()).orElse(null);
        if (!isEnemyGuard(nextNode, playerTeam(playerState))) {
            return Optional.empty();
        }
        int defense = guardDefense(nextNode);
        int goodSpend = playerState.getIntValue("goodFruit") > 0 ? 1 : 0;
        int badSpend = playerState.getIntValue("badFruit") > 0 && defense > goodSpend * 2 ? 1 : 0;
        while (goodSpend < 2 && goodSpend < playerState.getIntValue("goodFruit")
                && attackValue(goodSpend, badSpend) < defense) {
            goodSpend++;
        }
        while (badSpend < 2 && badSpend < playerState.getIntValue("badFruit")
                && attackValue(goodSpend, badSpend) < defense) {
            badSpend++;
        }
        if (attackValue(goodSpend, badSpend) >= defense && (goodSpend > 0 || badSpend > 0)) {
            RoleActionCommand action = RoleActionCommand.breakGuard(nextHop.get(), goodSpend, badSpend);
            if (isRushPhase(inquireData, round) && canBindBreakOrder(playerState)) {
                LOG.info("L4 Rush破令绑定 round={}, target={}, reason=敌方关隘挡住主路线，绑定 BREAK_ORDER 提高破关确定性",
                        round, nextHop.get());
                action = action.withRushTactic("BREAK_ORDER");
            }
            return Optional.of(action);
        }
        if (round >= 120 || playerState.getDoubleValue("freshness") >= 78.0D) {
            return Optional.of(RoleActionCommand.forcedPass(nextHop.get()));
        }
        return Optional.empty();
    }

    private Optional<RoleActionCommand> chooseRushTactic(JSONObject playerState, JSONObject inquireData,
                                                        String currentNodeId, int round) {
        if (!isRushPhase(inquireData, round) || playerState.getIntValue("rushTacticUsedCount") > 0) {
            return Optional.empty();
        }
        if (playerState.getIntValue("goodFruit") <= 0) {
            return Optional.empty();
        }
        Set<String> weatherPenalties = weatherPenalties(inquireData.getJSONObject("weather"));
        OptionalInt terminalDistance = graph.distance(currentNodeId, TERMINAL_NODE_ID, weatherPenalties);
        boolean deliveryClockTight = round >= 180 || terminalDistance.orElse(0) >= 20;
        if (playerState.getBooleanValue("verified") && !TERMINAL_NODE_ID.equals(currentNodeId)
                && deliveryClockTight && !hasActiveMoveBuff(playerState)) {
            LOG.info("L4 Rush规划 round={}, tactic=RUSH_SPEED, distanceToEnd={}, reason=已验核但交付距离偏长，优先提速",
                    round, terminalDistance.isPresent() ? terminalDistance.getAsInt() : -1);
            return Optional.of(RoleActionCommand.rushSpeed());
        }
        if (playerState.getDoubleValue("freshness") > 0.0D && playerState.getDoubleValue("freshness") < 70.0D) {
            LOG.info("L4 Rush规划 round={}, tactic=RUSH_PROTECT, freshness={}, reason=新鲜度偏低，优先保鲜",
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
            if (contest == null || contest.getBooleanValue("resolved") || !contestBelongsToPlayer(contest)) {
                continue;
            }
            int deadlineRound = contest.getIntValue("deadlineRound");
            if (deadlineRound > 0 && round > deadlineRound + 1) {
                continue;
            }
            String card = bestWindowCard(playerState, contest, round);
            if (!"ABSTAIN".equals(card)) {
                LOG.info("L4 窗口出牌 round={}, contestId={}, card={}, reason=根据资源/鲜度/关隘点选择最高可用卡",
                        round, contest.getString("contestId"), card);
                return Optional.of(RoleActionCommand.windowCard(contest.getString("contestId"), card));
            }
        }
        return Optional.empty();
    }

    private Optional<RoleActionCommand> chooseSquadAction(JSONObject playerState, JSONObject inquireData, int round,
                                                         RoleActionCommand mainAction) {
        if (isRushPhase(inquireData, round) || playerState.getIntValue("squadAvailable") <= 0) {
            return Optional.empty();
        }
        String currentNodeId = safeText(playerState.getString("currentNodeId"));
        String targetNodeId = playerState.getBooleanValue("verified") ? TERMINAL_NODE_ID : VERIFY_GATE_NODE_ID;
        Set<String> weatherPenalties = weatherPenalties(inquireData.getJSONObject("weather"));

        Optional<String> obstacle = firstRouteObstacle(currentNodeId, targetNodeId, inquireData, weatherPenalties);
        if (obstacle.isPresent() && !"CLEAR".equals(mainAction.getAction())) {
            LOG.info("L4 小队派遣 round={}, action=SQUAD_CLEAR, target={}, reason=主车队继续推进，小队提前清理必经障碍",
                    round, obstacle.get());
            return Optional.of(RoleActionCommand.squadClear(obstacle.get()));
        }

        if (playerState.getIntValue("squadAvailable") >= 2) {
            Optional<String> enemyGuard = enemyGuardOnRoute(currentNodeId, targetNodeId, inquireData, weatherPenalties,
                    playerTeam(playerState));
            if (enemyGuard.isPresent() && !enemyGuard.get().equals(mainAction.getTargetNodeId())) {
                LOG.info("L4 小队派遣 round={}, action=SQUAD_WEAKEN, target={}, reason=削弱敌方关隘，为后续破关降成本",
                        round, enemyGuard.get());
                return Optional.of(RoleActionCommand.squadWeaken(enemyGuard.get()));
            }
        }

        Optional<String> scoutTarget = nextScoutTarget(currentNodeId, weatherPenalties, playerState);
        if (scoutTarget.isPresent()) {
            locallyScoutedNodes.add(scoutTarget.get());
            LOG.info("L4 小队派遣 round={}, action=SQUAD_SCOUT, target={}, reason=侦查关键节点的障碍/资源/关隘信息",
                    round, scoutTarget.get());
            return Optional.of(RoleActionCommand.squadScout(scoutTarget.get()));
        }
        return Optional.empty();
    }

    private RoleActionCommand moveOrClearToward(int round, JSONObject playerState, String currentNodeId,
                                                String targetNodeId, Set<String> weatherPenalties,
                                                String moveReason, String waitReason) {
        Optional<String> nextHop = graph.nextHop(currentNodeId, targetNodeId, weatherPenalties);
        if (nextHop.isPresent()) {
            return decision(round, playerState, RoleActionCommand.moveTo(nextHop.get()), moveReason);
        }

        // 默认地图会把 S11 等必经点设为障碍；没有可达路线时，先推进到障碍前并清障。
        return graph.nextHopAllowingBlocked(currentNodeId, targetNodeId, weatherPenalties)
                .map(next -> {
                    if (graph.isBlocked(next)) {
                        return decision(round, playerState, RoleActionCommand.clearObstacle(next),
                                "目标路线被障碍阻断，先清理相邻障碍点");
                    }
                    return decision(round, playerState, RoleActionCommand.moveTo(next),
                            moveReason + "，前方有障碍，先推进到清障点");
                })
                .orElseGet(() -> decision(round, playerState, RoleActionCommand.waitAction(), waitReason));
    }

    private RoleActionCommand submitProcess(int round, JSONObject playerState, String currentNodeId) {
        pendingProcessNodeId = currentNodeId;
        pendingProcessObserved = false;
        return decision(round, playerState, RoleActionCommand.process(currentNodeId),
                "当前节点配置了站点处理，先提交 PROCESS 再离站");
    }

    private boolean requiresProcess(String currentNodeId, JSONObject inquireData) {
        if (!hasText(currentNodeId) || processedNodeIds.contains(currentNodeId)) {
            return false;
        }
        Optional<JSONObject> currentNode = nodeById(inquireData.getJSONArray("nodes"), currentNodeId);
        if (currentNode.isEmpty()) {
            return false;
        }
        JSONObject node = currentNode.get();
        String processType = node.getString("processType");
        return hasText(processType) && !"VERIFY".equals(processType) && node.getIntValue("processRound") > 0;
    }

    private boolean shouldYieldSameNodeObject(String currentNodeId, JSONObject inquireData) {
        JSONArray players = inquireData.getJSONArray("players");
        if (players == null) {
            return false;
        }
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (player == null || player.getIntValue("playerId") == playerId) {
                continue;
            }
            if (player.getIntValue("playerId") < playerId
                    && currentNodeId.equals(player.getString("currentNodeId"))
                    && !player.getBooleanValue("delivered")
                    && !"MOVING".equals(player.getString("state"))) {
                return true;
            }
        }
        return false;
    }

    private void rememberObservedProcessProgress(String currentNodeId, String state) {
        if (!hasText(pendingProcessNodeId) || !pendingProcessNodeId.equals(currentNodeId)) {
            return;
        }
        if ("PROCESSING".equals(state)) {
            pendingProcessObserved = true;
            return;
        }
        if (pendingProcessObserved && !isBusy(state)) {
            processedNodeIds.add(pendingProcessNodeId);
            pendingProcessNodeId = "";
            pendingProcessObserved = false;
        }
    }

    private void rememberCompletedProcesses(JSONObject inquireData) {
        rememberCompletedProcesses(inquireData.getJSONArray("events"));
        rememberCompletedProcesses(inquireData.getJSONArray("messages"));
    }

    private void rememberCompletedProcesses(JSONArray events) {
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
                processedNodeIds.add(nodeId);
                if (nodeId.equals(pendingProcessNodeId)) {
                    pendingProcessNodeId = "";
                    pendingProcessObserved = false;
                }
            }
        }
    }

    private Optional<RoleActionCommand> usefulResourceUse(JSONObject playerState) {
        JSONObject resources = playerState.getJSONObject("resources");
        double freshness = playerState.getDoubleValue("freshness");
        if (freshness > 0.0D && freshness <= ICE_BOX_FRESHNESS_THRESHOLD
                && resourceCount(resources, "ICE_BOX") > 0) {
            return Optional.of(RoleActionCommand.useResource("ICE_BOX"));
        }
        if (resourceCount(resources, "FAST_HORSE") > 0 && !hasActiveMoveBuff(playerState)) {
            return Optional.of(RoleActionCommand.useResource("FAST_HORSE"));
        }
        if (resourceCount(resources, "SHORT_HORSE") > 0 && !hasActiveMoveBuff(playerState)) {
            return Optional.of(RoleActionCommand.useResource("SHORT_HORSE"));
        }
        return Optional.empty();
    }

    private Optional<RoleActionCommand> claimCurrentResource(String currentNodeId, JSONObject inquireData, int round) {
        return bestResourceAt(currentNodeId, inquireData.getJSONArray("nodes"), round)
                .map(resource -> RoleActionCommand.claimResource(currentNodeId, resource));
    }

    private Optional<RoleActionCommand> claimCurrentTask(String currentNodeId, JSONObject inquireData) {
        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null) {
            return Optional.empty();
        }
        int round = inquireData.getIntValue("round");
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (isLowRiskCurrentTask(task, currentNodeId, round)) {
                String taskId = task.getString("taskId");
                if (hasText(taskId)) {
                    return Optional.of(RoleActionCommand.claimTask(taskId));
                }
            }
        }
        return Optional.empty();
    }

    private Optional<String> nextHopTowardUsefulResource(String currentNodeId, String targetNodeId,
                                                        JSONObject inquireData, Set<String> weatherPenalties,
                                                        int round) {
        JSONArray nodes = inquireData.getJSONArray("nodes");
        if (nodes == null) {
            return Optional.empty();
        }
        OptionalInt direct = graph.distance(currentNodeId, targetNodeId, weatherPenalties);
        if (direct.isEmpty()) {
            return Optional.empty();
        }

        String bestNodeId = null;
        int bestValue = 0;
        int bestTotalCost = Integer.MAX_VALUE;
        for (int i = 0; i < nodes.size(); i++) {
            JSONObject node = nodes.getJSONObject(i);
            if (node == null) {
                continue;
            }
            String nodeId = node.getString("nodeId");
            if (!hasText(nodeId) || nodeId.equals(currentNodeId) || nodeId.equals(TERMINAL_NODE_ID)) {
                continue;
            }
            Optional<String> resource = bestResourceAt(nodeId, nodes, round);
            if (resource.isEmpty()) {
                continue;
            }
            int value = resourceValue(resource.get());
            if (value < 70) {
                continue;
            }
            OptionalInt toResource = graph.distance(currentNodeId, nodeId, weatherPenalties);
            OptionalInt fromResource = graph.distance(nodeId, targetNodeId, weatherPenalties);
            if (toResource.isEmpty() || fromResource.isEmpty()) {
                continue;
            }
            int totalCost = toResource.getAsInt() + fromResource.getAsInt();
            int allowedCost = direct.getAsInt() + detourBudget(value);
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

    private Optional<String> bestResourceAt(String nodeId, JSONArray nodes) {
        return bestResourceAt(nodeId, nodes, 0);
    }

    private Optional<String> bestResourceAt(String nodeId, JSONArray nodes, int round) {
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
                if (round > 0 && isWindowDrawCooling("RESOURCE", nodeId, resourceType, round)) {
                    continue;
                }
                int value = resourceValue(resourceType);
                if (value > bestValue) {
                    bestResource = resourceType;
                    bestValue = value;
                }
            }
        }
        return hasText(bestResource) ? Optional.of(bestResource) : Optional.empty();
    }

    private boolean isLowRiskCurrentTask(JSONObject task, String currentNodeId, int round) {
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
        return "STATION_PROCESS".equals(processType)
                || "PASS_NODE".equals(processType)
                || "CLEAR_OBSTACLE".equals(processType)
                || "PERMIT_PROCESS".equals(processType);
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

    private Optional<String> nextScoutTarget(String currentNodeId, Set<String> weatherPenalties,
                                             JSONObject playerState) {
        JSONArray scouted = playerState.getJSONArray("scoutedNodeIds");
        for (String nodeId : SCOUT_PRIORITY_NODES) {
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

    private Set<String> weatherPenalties(JSONObject weather) {
        Set<String> penalties = new HashSet<>();
        addWeatherPenalties(weather == null ? null : weather.getJSONArray("active"), penalties);
        addWeatherPenalties(weather == null ? null : weather.getJSONArray("forecast"), penalties);
        if (!penalties.isEmpty()) {
            LOG.info("L4 天气路线惩罚生效，penalizedRouteTypes={}", penalties);
        }
        return penalties;
    }

    private void addWeatherPenalties(JSONArray weatherEvents, Set<String> penalties) {
        if (weatherEvents == null) {
            return;
        }
        for (int i = 0; i < weatherEvents.size(); i++) {
            JSONObject weather = weatherEvents.getJSONObject(i);
            if (weather == null) {
                continue;
            }
            String type = weather.getString("type");
            String region = weather.getString("region");
            if ("HEAVY_RAIN".equals(type) || "WATER".equals(region)) {
                penalties.add("WATER");
            }
            if ("MOUNTAIN_FOG".equals(type) || "MOUNTAIN".equals(region)) {
                penalties.add("MOUNTAIN");
            }
        }
    }

    private String bestWindowCard(JSONObject playerState, JSONObject contest, int round) {
        String card = bestWindowCard(playerState);
        if ("ABSTAIN".equals(card) || contest == null) {
            return card;
        }
        String contestType = contest.getString("contestType");
        String targetNodeId = contest.getString("targetNodeId");
        String resourceType = contest.getString("resourceType");
        if ("RESOURCE".equals(contestType)) {
            if (isWindowDrawCooling("RESOURCE", targetNodeId, resourceType, round)) {
                LOG.info("L4 窗口出牌 round={}, contestId={}, card=ABSTAIN, reason=同一资源窗口刚刚平局，冷却避免镜像死锁",
                        round, contest.getString("contestId"));
                return "ABSTAIN";
            }
            if ("XIAN_GONG".equals(card) && resourceValue(resourceType) <= 80) {
                LOG.info("L4 窗口出牌 round={}, contestId={}, card=ABSTAIN, resource={}, reason=缺少可压制 XIAN_GONG 的资源牌，低价值资源不再镜像拖局",
                        round, contest.getString("contestId"), resourceType);
                return "ABSTAIN";
            }
        }
        return card;
    }

    private String bestWindowCard(JSONObject playerState) {
        JSONObject resources = playerState.getJSONObject("resources");
        if (resourceCount(resources, "PASS_TOKEN") > 0 || resourceCount(resources, "OFFICIAL_PERMIT") > 0) {
            return "YAN_DIE";
        }
        if (resourceCount(resources, "FAST_HORSE") > 0 || resourceCount(resources, "SHORT_HORSE") > 0
                || hasActiveMoveBuff(playerState)) {
            return "QIANG_XING";
        }
        if (playerState.getDoubleValue("freshness") >= 80.0D && playerState.getIntValue("goodFruit") > 0) {
            return "XIAN_GONG";
        }
        if (playerState.getIntValue("guardActionPoint") > 0) {
            return "BING_ZHENG";
        }
        return "ABSTAIN";
    }

    private void observeWindowDraws(JSONObject inquireData, int round) {
        JSONArray messages = inquireData.getJSONArray("messages");
        if (messages == null) {
            return;
        }
        for (int i = 0; i < messages.size(); i++) {
            JSONObject message = messages.getJSONObject(i);
            if (message == null || !"WINDOW_CONTEST_DRAW".equals(message.getString("type"))) {
                continue;
            }
            JSONObject payload = message.getJSONObject("payload");
            String contestType = payload == null ? "" : payload.getString("contestType");
            String targetNodeId = payload == null ? "" : payload.getString("targetNodeId");
            String subject = drawSubject(payload);
            if (!hasText(contestType) || !hasText(targetNodeId)) {
                continue;
            }
            int untilRound = round + WINDOW_DRAW_COOLDOWN_ROUND;
            windowDrawCooldownUntilRound.put(windowDrawKey(contestType, targetNodeId, subject), untilRound);
            if (hasText(subject)) {
                windowDrawCooldownUntilRound.put(windowDrawKey(contestType, targetNodeId, "*"), untilRound);
            }
            LOG.info("L4 记录窗口平局冷却 round={}, contestType={}, target={}, subject={}, cooldownUntil={}",
                    round, contestType, targetNodeId, subject, untilRound);
        }
    }

    private String drawSubject(JSONObject payload) {
        if (payload == null) {
            return "";
        }
        String resourceType = payload.getString("resourceType");
        if (hasText(resourceType)) {
            return resourceType;
        }
        String taskId = payload.getString("taskId");
        return hasText(taskId) ? taskId : "";
    }

    private boolean isWindowDrawCooling(String contestType, String targetNodeId, String subject, int round) {
        if (!hasText(contestType) || !hasText(targetNodeId)) {
            return false;
        }
        Integer exact = windowDrawCooldownUntilRound.get(windowDrawKey(contestType, targetNodeId, subject));
        Integer wildcard = windowDrawCooldownUntilRound.get(windowDrawKey(contestType, targetNodeId, "*"));
        return (exact != null && round <= exact) || (wildcard != null && round <= wildcard);
    }

    private String windowDrawKey(String contestType, String targetNodeId, String subject) {
        return contestType + "#" + targetNodeId + "#" + (hasText(subject) ? subject : "");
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

    private int guardDefense(JSONObject node) {
        JSONObject guard = node == null ? null : node.getJSONObject("guard");
        return guard == null ? 0 : Math.max(0, guard.getIntValue("defense"));
    }

    private int attackValue(int goodFruit, int badFruit) {
        return goodFruit * 2 + badFruit * 4;
    }

    private int detourBudget(int resourceValue) {
        if (resourceValue >= 90) {
            return 6;
        }
        if (resourceValue >= 70) {
            return 4;
        }
        return 0;
    }

    private int resourceValue(String resourceType) {
        if ("FAST_HORSE".equals(resourceType)) {
            return 100;
        }
        if ("ICE_BOX".equals(resourceType)) {
            return 90;
        }
        if ("SHORT_HORSE".equals(resourceType)) {
            return 80;
        }
        if ("PASS_TOKEN".equals(resourceType) || "OFFICIAL_PERMIT".equals(resourceType)) {
            return 45;
        }
        if ("INTEL".equals(resourceType)) {
            return 20;
        }
        if ("BOAT_RIGHT".equals(resourceType)) {
            return 10;
        }
        return 0;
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

    private String firstText(JSONObject object, String... keys) {
        if (object == null || keys == null) {
            return "";
        }
        for (String key : keys) {
            String value = object.getString(key);
            if (hasText(value)) {
                return value;
            }
        }
        return "";
    }

    private boolean arrayContains(JSONArray values, String value) {
        if (values == null || !hasText(value)) {
            return false;
        }
        for (int i = 0; i < values.size(); i++) {
            if (value.equals(values.getString(i))) {
                return true;
            }
        }
        return false;
    }

    private String safeText(String value) {
        return value == null ? "" : value;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private RoleActionCommand decision(int round, JSONObject playerState, RoleActionCommand action, String reason) {
        LOG.info(
                "L4 决策 round={}, state={}, currentNode={}, nextNode={}, verified={}, freshness={}, action={}, target={}, resource={}, task={}, contest={}, card={}, rush={}, goodFruit={}, badFruit={}, extraGoodFruit={}, reason={}",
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
