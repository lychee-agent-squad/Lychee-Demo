package com.huawei.game.demo.official.l2;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.l2.client.DemoAgent;
import com.huawei.game.demo.official.l2.map.MapGraph;
import com.huawei.game.demo.official.l2.protocol.ProtocolMessages;
import com.huawei.game.demo.official.l2.protocol.RoleActionCommand;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class L2ResourceRouteAgent implements DemoAgent {
    private static final Logger LOG = LoggerFactory.getLogger(L2ResourceRouteAgent.class);
    private static final String VERIFY_GATE_NODE_ID = "S14";
    private static final String TERMINAL_NODE_ID = "S15";
    private static final double ICE_BOX_FRESHNESS_THRESHOLD = 76.0D;
    private static final int MIN_CURRENT_RESOURCE_VALUE = 70;

    private final int playerId;
    private final Set<String> processedNodeIds = new HashSet<>();
    private MapGraph graph = new MapGraph();
    private String pendingProcessNodeId = "";
    private boolean pendingProcessObserved;

    public L2ResourceRouteAgent(int playerId) {
        this.playerId = playerId;
    }

    @Override
    public void onStart(JSONObject startData) {
        graph = MapGraph.fromStart(startData);
        processedNodeIds.clear();
        pendingProcessNodeId = "";
        pendingProcessObserved = false;
        LOG.info("L2 收到 start，已初始化路线图。playerId={}", playerId);
    }

    @Override
    public String onInquire(JSONObject inquireData) {
        graph.addEdges(inquireData.getJSONArray("edges"));
        graph.updateBlockedNodes(inquireData.getJSONArray("nodes"));
        rememberCompletedProcesses(inquireData);
        String matchId = inquireData.getString("matchId");
        int round = inquireData.getIntValue("round");
        Optional<JSONObject> playerState = playerState(inquireData);
        RoleActionCommand action = playerState
                .map(player -> chooseAction(player, inquireData, round))
                .orElseGet(() -> {
                    LOG.warn("L2 未找到己方玩家状态，保守提交 WAIT。round={}, playerId={}", round, playerId);
                    return RoleActionCommand.waitAction();
                });
        return ProtocolMessages.action(matchId, playerId, round, List.of(action));
    }

    private RoleActionCommand chooseAction(JSONObject playerState, JSONObject inquireData, int round) {
        // L2 先保证交付，再在低风险范围内争取资源、天气和任务收益。
        if (playerState.getBooleanValue("delivered")) {
            return decision(round, playerState, RoleActionCommand.waitAction(), "已经交付，后续回合保持等待");
        }

        String state = playerState.getString("state");
        String currentNodeId = playerState.getString("currentNodeId");
        currentNodeId = currentNodeId == null ? "" : currentNodeId;
        rememberObservedProcessProgress(currentNodeId, state);

        if (isBusy(state)) {
            return decision(round, playerState, RoleActionCommand.waitAction(), "正在处理/争夺/休整中，等待服务端结算");
        }

        // 移动中的回合延续服务端给出的 nextNodeId，避免重复规划导致非法动作。
        if ("MOVING".equals(state) && hasText(playerState.getString("nextNodeId"))) {
            return decision(round, playerState, RoleActionCommand.moveTo(playerState.getString("nextNodeId")),
                    "移动中，继续沿服务端下发的 nextNodeId 前进");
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

        // 即时资源优先级高于绕路：能直接提升鲜度或速度，且不会改变当前位置。
        Optional<RoleActionCommand> resourceUse = usefulResourceUse(playerState);
        if (resourceUse.isPresent()) {
            return decision(round, playerState, resourceUse.get(), "当前库存存在可直接生效的资源");
        }

        Optional<RoleActionCommand> currentResource = claimCurrentResource(currentNodeId, inquireData);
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

        Optional<String> resourceDetour = nextHopTowardUsefulResource(currentNodeId, targetNodeId, inquireData,
                weatherPenalties);
        if (resourceDetour.isPresent()) {
            return decision(round, playerState, RoleActionCommand.moveTo(resourceDetour.get()),
                    "高价值资源绕路成本可接受，选择资源路线");
        }

        return moveOrClearToward(round, playerState, currentNodeId, targetNodeId, weatherPenalties,
                "未发现低风险资源/任务机会，按交付目标移动", "找不到去目标点的可达路径，保守等待");
    }

    private RoleActionCommand moveOrClearToward(int round, JSONObject playerState, String currentNodeId,
                                                String targetNodeId, Set<String> weatherPenalties,
                                                String moveReason, String waitReason) {
        Optional<String> nextHop = graph.nextHop(currentNodeId, targetNodeId, weatherPenalties);
        if (nextHop.isPresent()) {
            return decision(round, playerState, RoleActionCommand.moveTo(nextHop.get()), moveReason);
        }

        // 默认规则会在 S11 等必经点布置障碍；无绕行路线时，先推进到障碍前并清障。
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
            String nodeId = payload.getString("targetNodeId");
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

    private Optional<RoleActionCommand> claimCurrentResource(String currentNodeId, JSONObject inquireData) {
        return bestResourceAt(currentNodeId, inquireData.getJSONArray("nodes"))
                .filter(resource -> resourceValue(resource) >= MIN_CURRENT_RESOURCE_VALUE)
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

    private Set<String> weatherPenalties(JSONObject weather) {
        Set<String> penalties = new HashSet<>();
        addWeatherPenalties(weather == null ? null : weather.getJSONArray("active"), penalties);
        addWeatherPenalties(weather == null ? null : weather.getJSONArray("forecast"), penalties);
        if (!penalties.isEmpty()) {
            LOG.info("L2 天气路线惩罚生效：penalizedRouteTypes={}", penalties);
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
            String type = buff == null ? "" : buff.getString("resourceType");
            String effect = buff == null ? "" : buff.getString("effectType");
            if ("FAST_HORSE".equals(type) || "SHORT_HORSE".equals(type) || "MOVE_MULTIPLIER".equals(effect)) {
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

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private RoleActionCommand decision(int round, JSONObject playerState, RoleActionCommand action, String reason) {
        LOG.info(
                "L2 决策 round={}, state={}, currentNode={}, nextNode={}, verified={}, freshness={}, action={}, target={}, resource={}, task={}, reason={}",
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
                reason);
        return action;
    }
}
