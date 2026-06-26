package com.huawei.game.demo.official.l1;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.l1.client.DemoAgent;
import com.huawei.game.demo.official.l1.map.MapGraph;
import com.huawei.game.demo.official.l1.protocol.ProtocolMessages;
import com.huawei.game.demo.official.l1.protocol.RoleActionCommand;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class L1FinishAgent implements DemoAgent {
    private static final Logger LOG = LoggerFactory.getLogger(L1FinishAgent.class);
    private static final String VERIFY_GATE_NODE_ID = "S14";
    private static final String TERMINAL_NODE_ID = "S15";

    private final int playerId;
    private final Set<String> processedNodeIds = new HashSet<>();
    private MapGraph graph = new MapGraph();
    private String pendingProcessNodeId = "";
    private boolean pendingProcessObserved;

    public L1FinishAgent(int playerId) {
        this.playerId = playerId;
    }

    @Override
    public void onStart(JSONObject startData) {
        graph = MapGraph.fromStart(startData);
        processedNodeIds.clear();
        pendingProcessNodeId = "";
        pendingProcessObserved = false;
        LOG.info("L1 收到 start，已初始化路线图。playerId={}", playerId);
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
                    LOG.warn("L1 未找到己方玩家状态，保守提交 WAIT。round={}, playerId={}", round, playerId);
                    return RoleActionCommand.waitAction();
                });
        return ProtocolMessages.action(matchId, playerId, round, List.of(action));
    }

    private RoleActionCommand chooseAction(JSONObject playerState, JSONObject inquireData, int round) {
        // L1 只保证基础交付链路：到 S14 验核，再到 S15 交付；不处理资源、任务和对抗。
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

        // 移动中的回合继续提交 nextNodeId，避免和服务端当前移动状态打架。
        if ("MOVING".equals(state) && hasText(playerState.getString("nextNodeId"))) {
            return decision(round, playerState, RoleActionCommand.moveTo(playerState.getString("nextNodeId")),
                    "移动中，继续沿服务端下发的 nextNodeId 前进");
        }

        if (currentNodeId.isBlank()) {
            return decision(round, playerState, RoleActionCommand.waitAction(), "当前位置缺失，保守等待");
        }

        boolean verified = playerState.getBooleanValue("verified");
        if (!verified) {
            if (VERIFY_GATE_NODE_ID.equals(currentNodeId)) {
                return decision(round, playerState, RoleActionCommand.verifyGate(VERIFY_GATE_NODE_ID),
                        "已到朱雀门，提交宫门验核");
            }
            if (requiresProcess(currentNodeId, inquireData)) {
                if (shouldYieldProcess(currentNodeId, inquireData)) {
                    return decision(round, playerState, RoleActionCommand.waitAction(),
                            "同节点双方同时需要 PROCESS，按 playerId 让拍避免三拍窗口平局循环");
                }
                return submitProcess(round, playerState, currentNodeId);
            }
            return moveOrClearToward(round, playerState, currentNodeId, VERIFY_GATE_NODE_ID,
                    "未验核，向朱雀门移动", "找不到去朱雀门的可达路径，保守等待");
        }

        if (TERMINAL_NODE_ID.equals(currentNodeId)) {
            return decision(round, playerState, RoleActionCommand.deliver(), "已验核并到达终点，提交交付");
        }

        if (requiresProcess(currentNodeId, inquireData)) {
            if (shouldYieldProcess(currentNodeId, inquireData)) {
                return decision(round, playerState, RoleActionCommand.waitAction(),
                        "同节点双方同时需要 PROCESS，按 playerId 让拍避免三拍窗口平局循环");
            }
            return submitProcess(round, playerState, currentNodeId);
        }

        return moveOrClearToward(round, playerState, currentNodeId, TERMINAL_NODE_ID,
                "已验核，向终点移动", "找不到去终点的可达路径，保守等待");
    }

    private RoleActionCommand moveOrClearToward(int round, JSONObject playerState, String currentNodeId,
                                                String targetNodeId, String moveReason, String waitReason) {
        Optional<String> nextHop = graph.nextHop(currentNodeId, targetNodeId);
        if (nextHop.isPresent()) {
            return decision(round, playerState, RoleActionCommand.moveTo(nextHop.get()), moveReason);
        }

        // 默认规则会在 S11 等节点放置障碍；无绕行路线时，先推进到障碍前并清障。
        return graph.nextHopAllowingBlocked(currentNodeId, targetNodeId)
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

    private boolean shouldYieldProcess(String currentNodeId, JSONObject inquireData) {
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

    private RoleActionCommand decision(int round, JSONObject playerState, RoleActionCommand action, String reason) {
        LOG.info("L1 决策 round={}, state={}, currentNode={}, nextNode={}, verified={}, action={}, target={}, reason={}",
                round,
                playerState.getString("state"),
                playerState.getString("currentNodeId"),
                playerState.getString("nextNodeId"),
                playerState.getBooleanValue("verified"),
                action.getAction(),
                action.getTargetNodeId(),
                reason);
        return action;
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
}
