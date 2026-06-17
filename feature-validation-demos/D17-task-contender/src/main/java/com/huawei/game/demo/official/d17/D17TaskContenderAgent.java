package com.huawei.game.demo.official.d17;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.d17.client.DemoAgent;
import com.huawei.game.demo.official.d17.map.MapGraph;
import com.huawei.game.demo.official.d17.protocol.ProtocolMessages;
import com.huawei.game.demo.official.d17.protocol.RoleActionCommand;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class D17TaskContenderAgent implements DemoAgent {
    private static final Logger LOG = LoggerFactory.getLogger(D17TaskContenderAgent.class);
    private static final String VERIFY_GATE_NODE_ID = "S14";
    private static final String TERMINAL_NODE_ID = "S15";
    private static final double ICE_BOX_FRESHNESS_THRESHOLD = 76.0D;
    private static final Set<String> KEY_GUARD_NODES = Set.of("S10", "S11", "S13", "S14");
    private static final Set<String> SCOUT_PRIORITY_NODES = Set.of("S10", "S11", "S13", "S14");
    private static final Set<String> PROCESS_STATIONS = Set.of("S02", "S04", "S05", "S11", "S13");

    private final int playerId;
    private final Set<String> locallyScoutedNodes = new HashSet<>();
    private final Set<String> processedStations = new HashSet<>();
    private final Set<String> abandonedClaims = new HashSet<>();
    private final Set<String> abandonedTasks = new HashSet<>();
    private final Set<String> taskContestTargets = new HashSet<>();
    private String lastClaimResourceKey;
    private String lastClaimTaskId;
    private int rejectBackoffUntilRound;
    private MapGraph graph = new MapGraph();

    public D17TaskContenderAgent(int playerId) {
        this.playerId = playerId;
    }

    @Override
    public void onStart(JSONObject startData) {
        graph = MapGraph.fromStart(startData);
        locallyScoutedNodes.clear();
        processedStations.clear();
        abandonedClaims.clear();
        abandonedTasks.clear();
        taskContestTargets.clear();
        lastClaimResourceKey = null;
        lastClaimTaskId = null;
        rejectBackoffUntilRound = 0;
        LOG.info("D17 收到 start，已初始化路线图。playerId={}", playerId);
    }

    @Override
    public String onInquire(JSONObject inquireData) {
        graph.addEdges(inquireData.getJSONArray("edges"));
        graph.updateBlockedNodes(inquireData.getJSONArray("nodes"));
        processActionResults(inquireData);
        String matchId = inquireData.getString("matchId");
        int round = inquireData.getIntValue("round");
        Optional<JSONObject> playerState = playerState(inquireData);
        List<RoleActionCommand> actions = playerState
                .map(player -> chooseActions(player, inquireData, round))
                .orElseGet(() -> {
                    LOG.warn("D17 未找到己方玩家状态，保守提交 WAIT。round={}, playerId={}", round, playerId);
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

        LOG.info("D17 回合动作汇总 round={}, main={}, extraActions={}, reason=主车队稳定推进，附加动作用于窗口和小队对抗",
                round, mainAction.getAction(), Math.max(0, actions.size() - 1));
        return actions;
    }

    private RoleActionCommand chooseMainAction(JSONObject playerState, JSONObject inquireData, int round) {
        // L3 仍以完成交付为底线，所有对抗动作都必须能在失败时回退到 L2 的稳定路线。
        if (playerState.getBooleanValue("delivered")) {
            return decision(round, playerState, RoleActionCommand.waitAction(), "已经交付，后续回合保持等待");
        }

        String state = playerState.getString("state");
        if ("MOVING".equals(state) && hasText(playerState.getString("nextNodeId"))) {
            return decision(round, playerState, RoleActionCommand.moveTo(playerState.getString("nextNodeId")),
                    "移动中，继续沿服务端下发的 nextNodeId 前进");
        }
        if (isBusy(state)) {
            return decision(round, playerState, RoleActionCommand.waitAction(), "正在处理/争夺/休整中，等待服务端结算");
        }

        if (round < rejectBackoffUntilRound && !playerState.getBooleanValue("delivered")) {
            return decision(round, playerState, RoleActionCommand.waitAction(),
                    "上一动作被拒(平局冷却/被占)，按 playerId 错峰退避，避免与对手锁步反复争夺");
        }

        String currentNodeId = safeText(playerState.getString("currentNodeId"));
        if (currentNodeId.isBlank()) {
            return decision(round, playerState, RoleActionCommand.waitAction(), "当前位置缺失，保守等待");
        }

        // 文档 §2.8：到达强制处理站点(S02/S04/S05/S11/S13)须先提交通用处理(PROCESS)才能离站。
        // 每次停靠只处理一次；被拒或当前服务端不强制时也只会多花一次处理时间，不会卡死。
        if (PROCESS_STATIONS.contains(currentNodeId) && !processedStations.contains(currentNodeId)) {
            return decision(round, playerState, RoleActionCommand.process(currentNodeId),
                    "到达强制处理站点，提交通用处理(PROCESS)，等待 PROCESS_COMPLETE 后再离站");
        }

        boolean verified = playerState.getBooleanValue("verified");
        if (verified && TERMINAL_NODE_ID.equals(currentNodeId)) {
            return decision(round, playerState, RoleActionCommand.deliver(), "已验核并到达终点，提交交付");
        }
        if (!verified && VERIFY_GATE_NODE_ID.equals(currentNodeId)) {
            return decision(round, playerState, RoleActionCommand.verifyGate(VERIFY_GATE_NODE_ID),
                    "已到朱雀门，提交宫门验核");
        }

        Optional<RoleActionCommand> currentTask = claimCurrentTask(currentNodeId, inquireData);
        if (currentTask.isPresent()) {
            return decision(round, playerState, currentTask.get(),
                    "D17 强应用 CLAIM_TASK/TASK_WINDOW：当前位置存在活跃任务，优先处理并接受同帧争夺");
        }

        Optional<RoleActionCommand> adjacentClearTask = claimAdjacentClearObstacleTask(currentNodeId, inquireData);
        if (adjacentClearTask.isPresent()) {
            return decision(round, playerState, adjacentClearTask.get(),
                    "D17 识别相邻清障任务，从邻点提交 CLAIM_TASK，避免 MOVE 撞入障碍节点");
        }

        Optional<RoleActionCommand> guardAction = chooseSetGuard(playerState, inquireData, currentNodeId);
        if (guardAction.isPresent()) {
            return decision(round, playerState, guardAction.get(), "位于关键汇合点且资源足够，主动布防拖慢对手");
        }

        Optional<RoleActionCommand> resourceUse = usefulResourceUse(playerState);
        if (resourceUse.isPresent()) {
            return decision(round, playerState, resourceUse.get(), "当前库存存在可直接生效的资源");
        }

        Optional<RoleActionCommand> currentResource = claimCurrentResource(currentNodeId, inquireData);
        if (currentResource.isPresent()) {
            return decision(round, playerState, currentResource.get(), "当前位置有高价值公开资源，优先领取");
        }

        Set<String> weatherPenalties = weatherPenalties(inquireData.getJSONObject("weather"));
        String targetNodeId = verified ? TERMINAL_NODE_ID : VERIFY_GATE_NODE_ID;

        Optional<String> taskDetour = nextHopTowardContestTask(currentNodeId, targetNodeId, inquireData,
                weatherPenalties, round);
        if (taskDetour.isPresent()) {
            return decision(round, playerState, RoleActionCommand.moveTo(taskDetour.get()),
                    "D17 主动向高价值任务移动，制造或参与 TASK_WINDOW");
        }

        Optional<RoleActionCommand> antiGuard = chooseAntiGuard(playerState, inquireData, currentNodeId,
                targetNodeId, weatherPenalties, round);
        if (antiGuard.isPresent()) {
            return decision(round, playerState, antiGuard.get(), "下一跳存在敌方关隘，优先破关或强行通过");
        }

        Optional<String> resourceDetour = nextHopTowardUsefulResource(currentNodeId, targetNodeId, inquireData,
                weatherPenalties);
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
            return Optional.of(RoleActionCommand.breakGuard(nextHop.get(), goodSpend, badSpend));
        }
        if (round >= 120 || playerState.getDoubleValue("freshness") >= 78.0D) {
            return Optional.of(RoleActionCommand.forcedPass(nextHop.get()));
        }
        return Optional.empty();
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
            String card = bestWindowCard(playerState);
            if (!"ABSTAIN".equals(card)) {
                LOG.info("D17 窗口出牌 round={}, contestId={}, card={}, reason=根据资源/鲜度/关隘点选择最高可用卡",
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
            LOG.info("D17 小队派遣 round={}, action=SQUAD_CLEAR, target={}, reason=主车队继续推进，小队提前清理必经障碍",
                    round, obstacle.get());
            return Optional.of(RoleActionCommand.squadClear(obstacle.get()));
        }

        if (playerState.getIntValue("squadAvailable") >= 2) {
            Optional<String> enemyGuard = enemyGuardOnRoute(currentNodeId, targetNodeId, inquireData, weatherPenalties,
                    playerTeam(playerState));
            if (enemyGuard.isPresent() && !enemyGuard.get().equals(mainAction.getTargetNodeId())) {
                LOG.info("D17 小队派遣 round={}, action=SQUAD_WEAKEN, target={}, reason=削弱敌方关隘，为后续破关降成本",
                        round, enemyGuard.get());
                return Optional.of(RoleActionCommand.squadWeaken(enemyGuard.get()));
            }
        }

        Optional<String> scoutTarget = nextScoutTarget(currentNodeId, weatherPenalties, playerState);
        if (scoutTarget.isPresent()) {
            locallyScoutedNodes.add(scoutTarget.get());
            LOG.info("D17 小队派遣 round={}, action=SQUAD_SCOUT, target={}, reason=侦查关键节点的障碍/资源/关隘信息",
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

    // 读取上一帧 actionResults，把被拒绝(平局冷却/被占)的领取与任务拉黑，避免无限重试导致 livelock。
    private void processActionResults(JSONObject inquireData) {
        JSONArray results = inquireData.getJSONArray("actionResults");
        if (results != null) {
            for (int i = 0; i < results.size(); i++) {
            JSONObject result = results.getJSONObject(i);
            if (result == null || result.getIntValue("playerId") != playerId
                    || result.getBooleanValue("accepted")) {
                continue;
            }
            String action = result.getString("action");
            // 任意动作被拒：按 playerId 错峰退避，打断与对手的锁步争夺。
            rejectBackoffUntilRound = inquireData.getIntValue("round") + 1 + (playerId % 4);
            if ("CLAIM_RESOURCE".equals(action) && hasText(lastClaimResourceKey)) {
                abandonedClaims.add(lastClaimResourceKey);
                LOG.info("放弃被拒领取，转向交付。key={}, errorCode={}", lastClaimResourceKey,
                        result.getString("errorCode"));
            }
            if ("CLAIM_TASK".equals(action) && hasText(lastClaimTaskId)) {
                abandonedTasks.add(lastClaimTaskId);
                LOG.info("放弃被拒任务，转向交付。taskId={}, errorCode={}", lastClaimTaskId,
                        result.getString("errorCode"));
                }
            }
        }
        markCompletedProcessStations(inquireData);
    }

    // 服务端 PROCESS_COMPLETE 落地后才算该站点处理完成，可以离站（新版强制处理 + 处理对象加锁）。
    private void markCompletedProcessStations(JSONObject inquireData) {
        JSONArray events = inquireData.getJSONArray("events");
        if (events == null) {
            return;
        }
        int round = inquireData.getIntValue("round");
        for (int i = 0; i < events.size(); i++) {
            JSONObject event = events.getJSONObject(i);
            if (event == null) {
                continue;
            }
            String type = event.getString("type");
            JSONObject payload = event.getJSONObject("payload");
            if (payload == null || payload.getIntValue("playerId") != playerId) {
                continue;
            }
            if ("PROCESS_COMPLETE".equals(type)) {
                String node = payload.getString("targetNodeId");
                if (hasText(node)) {
                    processedStations.add(node);
                }
            } else if ("ACTION_REJECTED".equals(type) || "INVALID_ACTION".equals(type)) {
                // 被拒（含同帧锁冲突 OBJECT_BUSY/ROUND_CONFLICT）→ 按 playerId 错峰退避，打断锁步。
                rejectBackoffUntilRound = Math.max(rejectBackoffUntilRound, round + 1 + (playerId % 8));
                String resourceType = payload.getString("resourceType");
                String rejectNode = payload.getString("targetNodeId");
                String taskId = payload.getString("taskId");
                if (hasText(resourceType) && hasText(rejectNode)) {
                    abandonedClaims.add(rejectNode + "#" + resourceType);
                }
                if (hasText(taskId)) {
                    abandonedTasks.add(taskId);
                }
            }
        }
    }

    private Optional<RoleActionCommand> claimCurrentResource(String currentNodeId, JSONObject inquireData) {
        Optional<String> resource = bestResourceAt(currentNodeId, inquireData.getJSONArray("nodes"));
        if (resource.isEmpty()) {
            return Optional.empty();
        }
        String key = currentNodeId + "#" + resource.get();
        if (abandonedClaims.contains(key)) {
            return Optional.empty();
        }
        lastClaimResourceKey = key;
        return Optional.of(RoleActionCommand.claimResource(currentNodeId, resource.get()));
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
                if (hasText(taskId) && !abandonedTasks.contains(taskId)) {
                    lastClaimTaskId = taskId;
                    taskContestTargets.add(taskId);
                    return Optional.of(RoleActionCommand.claimTask(taskId));
                }
            }
        }
        return Optional.empty();
    }

    private Optional<RoleActionCommand> claimAdjacentClearObstacleTask(String currentNodeId, JSONObject inquireData) {
        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null) {
            return Optional.empty();
        }
        int round = inquireData.getIntValue("round");
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            String taskId = task == null ? "" : task.getString("taskId");
            String nodeId = task == null ? "" : task.getString("nodeId");
            int processRound = task == null ? 1 : Math.max(1, task.getIntValue("processRound"));
            int expireRound = task == null ? 0 : task.getIntValue("expireRound");
            if (!isProcessableTask(task) || !hasText(taskId) || !hasText(nodeId)
                    || abandonedTasks.contains(taskId) || !isClearObstacleTask(task)
                    || !isBlockedNode(nodeId, inquireData.getJSONArray("nodes"))
                    || !isDirectNeighbor(inquireData.getJSONArray("edges"), currentNodeId, nodeId)
                    || expireRound > 0 && round + processRound > expireRound) {
                continue;
            }
            lastClaimTaskId = taskId;
            taskContestTargets.add(taskId);
            return Optional.of(RoleActionCommand.claimTask(taskId));
        }
        return Optional.empty();
    }

    private Optional<String> nextHopTowardContestTask(String currentNodeId, String targetNodeId,
                                                     JSONObject inquireData, Set<String> weatherPenalties,
                                                     int round) {
        JSONArray tasks = inquireData.getJSONArray("tasks");
        if (tasks == null) {
            return Optional.empty();
        }
        OptionalInt direct = graph.distance(currentNodeId, targetNodeId, weatherPenalties);
        if (direct.isEmpty()) {
            return Optional.empty();
        }

        String bestNodeId = null;
        String bestTaskId = null;
        int bestScore = 0;
        int bestCost = Integer.MAX_VALUE;
        for (int i = 0; i < tasks.size(); i++) {
            JSONObject task = tasks.getJSONObject(i);
            if (task == null || !task.getBooleanValue("active")
                    || task.getBooleanValue("completed") || task.getBooleanValue("failed")) {
                continue;
            }
            String taskId = task.getString("taskId");
            String nodeId = task.getString("nodeId");
            if (!hasText(taskId) || !hasText(nodeId) || abandonedTasks.contains(taskId)
                    || nodeId.equals(currentNodeId)) {
                continue;
            }
            // 障碍节点不能作为普通任务终点；相邻 T04 清障已在主逻辑提前处理。
            if (isBlockedNode(nodeId, inquireData.getJSONArray("nodes"))) {
                continue;
            }
            int processRound = Math.max(1, task.getIntValue("processRound"));
            int expireRound = task.getIntValue("expireRound");
            OptionalInt toTask = graph.distance(currentNodeId, nodeId, weatherPenalties);
            OptionalInt fromTask = graph.distance(nodeId, targetNodeId, weatherPenalties);
            if (toTask.isEmpty() || fromTask.isEmpty()) {
                continue;
            }
            if (expireRound > 0 && round + toTask.getAsInt() + processRound + 3 > expireRound) {
                continue;
            }
            int totalCost = toTask.getAsInt() + fromTask.getAsInt();
            int score = Math.max(task.getIntValue("score"), task.getIntValue("rewardScore"));
            if (score <= 0) {
                score = taskValue(task.getString("taskType"));
            }
            int allowedCost = direct.getAsInt() + 10 + score / 4;
            if (totalCost > allowedCost) {
                continue;
            }
            if (score > bestScore || score == bestScore && totalCost < bestCost) {
                bestScore = score;
                bestCost = totalCost;
                bestNodeId = nodeId;
                bestTaskId = taskId;
            }
        }
        if (hasText(bestTaskId)) {
            taskContestTargets.add(bestTaskId);
        }
        return hasText(bestNodeId) ? graph.nextHop(currentNodeId, bestNodeId, weatherPenalties) : Optional.empty();
    }

    private int taskValue(String taskType) {
        if ("T08".equals(taskType) || "T06".equals(taskType)) {
            return 25;
        }
        if ("T04".equals(taskType)) {
            return 22;
        }
        return 20;
    }

    private boolean isProcessableTask(JSONObject task) {
        return task != null && task.getBooleanValue("active")
                && !task.getBooleanValue("completed") && !task.getBooleanValue("failed");
    }

    private boolean isClearObstacleTask(JSONObject task) {
        String processType = task == null ? "" : task.getString("processType");
        String taskType = task == null ? "" : task.getString("taskType");
        return "CLEAR_OBSTACLE".equals(processType) || "T04".equals(taskType);
    }

    private boolean isBlockedNode(String nodeId, JSONArray nodes) {
        return nodeById(nodes, nodeId).map(node -> node.getBooleanValue("hasObstacle")).orElse(false);
    }

    private boolean isDirectNeighbor(JSONArray edges, String currentNodeId, String targetNodeId) {
        if (edges == null || !hasText(currentNodeId) || !hasText(targetNodeId)) {
            return false;
        }
        for (int i = 0; i < edges.size(); i++) {
            JSONObject edge = edges.getJSONObject(i);
            if (edge == null) {
                continue;
            }
            String from = edge.getString("fromNodeId");
            String to = edge.getString("toNodeId");
            boolean bidirectional = edge.getBooleanValue("bidirectional");
            if (currentNodeId.equals(from) && targetNodeId.equals(to)
                    || bidirectional && currentNodeId.equals(to) && targetNodeId.equals(from)) {
                return true;
            }
        }
        return false;
    }

    private Optional<String> nextHopTowardUsefulResource(String currentNodeId, String targetNodeId,
                                                        JSONObject inquireData, Set<String> weatherPenalties) {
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
            Optional<String> resource = bestResourceAt(nodeId, nodes);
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
            LOG.info("D17 天气路线惩罚生效，penalizedRouteTypes={}", penalties);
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

    private String bestWindowCard(JSONObject playerState) {
        // 文档 §4.9 克制表：兵争/献贡各克 2 张(最强)，验牒/强行各只克 1 张(最弱)。
        // 故优先出“强且便宜”的兵争(1 护卫点)与献贡，验牒留到没有别的牌时再用。
        JSONObject resources = playerState.getJSONObject("resources");
        if (playerState.getIntValue("guardActionPoint") > 0) {
            return "BING_ZHENG";
        }
        if (playerState.getDoubleValue("freshness") >= 80.0D && playerState.getIntValue("goodFruit") > 0) {
            return "XIAN_GONG";
        }
        if (resourceCount(resources, "FAST_HORSE") > 0 || resourceCount(resources, "SHORT_HORSE") > 0
                || hasActiveMoveBuff(playerState)) {
            return "QIANG_XING";
        }
        if (resourceCount(resources, "PASS_TOKEN") > 0 || resourceCount(resources, "OFFICIAL_PERMIT") > 0) {
            return "YAN_DIE";
        }
        return "ABSTAIN";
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
                "D17 决策 round={}, state={}, currentNode={}, nextNode={}, verified={}, freshness={}, action={}, target={}, resource={}, task={}, contest={}, card={}, rush={}, goodFruit={}, badFruit={}, extraGoodFruit={}, reason={}",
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
