package com.huawei.game.client.l4.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l4.config.L4StrategyConfig;
import com.huawei.game.client.l4.model.ActionCommand;
import com.huawei.game.client.l4.model.GameSnapshot;
import com.huawei.game.client.l4.model.PlayerState;

import java.util.List;

class GuardPlanner {
    private final RushPlanner rushPlanner;
    private final RouteEvaluator routeEvaluator = new RouteEvaluator();

    GuardPlanner(RushPlanner rushPlanner) {
        this.rushPlanner = rushPlanner;
    }

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config, String nextHop) {
        return plan(snapshot, self, config, nextHop, null);
    }

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config,
                       String nextHop, String targetNodeId) {
        ActionCommand reroute = rerouteAroundNonTargetGuard(snapshot, self, config, nextHop, targetNodeId);
        if (reroute != null) {
            return reroute;
        }
        ActionCommand breakOrPass = breakEnemyGuardIfNeeded(snapshot, self, config, nextHop, targetNodeId);
        if (breakOrPass != null) {
            return breakOrPass;
        }
        if (shouldSetGuard(snapshot, self, config)) {
            int extra = Math.min(config.guardExtraGoodFruit, Math.max(0, self.getGoodFruit() - 1));
            return ActionCommand.setGuard(self.getCurrentNodeId(), extra);
        }
        return null;
    }

    private ActionCommand rerouteAroundNonTargetGuard(GameSnapshot snapshot, PlayerState self,
                                                      L4StrategyConfig config,
                                                      String nextHop, String targetNodeId) {
        if (nextHop == null
                || targetNodeId == null
                || nextHop.equals(targetNodeId)
                || !snapshot.hasActiveEnemyGuard(nextHop)
                || shouldForcePassForUrgentTaskBehindGuard(snapshot, self, config, nextHop)) {
            return null;
        }
        List<String> path = routeEvaluator.weightedPath(snapshot, self.getCurrentNodeId(),
                targetNodeId, true, true, config);
        if (path.size() <= 1 || nextHop.equals(path.get(1))) {
            return null;
        }
        return ActionCommand.move(path.get(1));
    }

    private ActionCommand breakEnemyGuardIfNeeded(GameSnapshot snapshot, PlayerState self,
                                                  L4StrategyConfig config, String nextHop, String targetNodeId) {
        if (nextHop == null || !snapshot.hasActiveEnemyGuard(nextHop)) {
            return null;
        }
        JSONObject guard = snapshot.guardAt(nextHop);
        int defense = guard == null ? 0 : guard.getIntValue("defense");
        if (defense <= 0) {
            return null;
        }
        if (shouldForcePassForUrgentTaskBehindGuard(snapshot, self, config, nextHop)) {
            return ActionCommand.forcedPass(nextHop);
        }
        int bad = Math.min(2, self.getBadFruit());
        int good = 0;
        int attack = bad * 4;
        while (attack < defense && good < Math.min(2, self.getGoodFruit())) {
            good++;
            attack += 2;
        }
        boolean bindBreakOrder = rushPlanner.shouldBindBreakOrder(snapshot, self, config, "BREAK_GUARD");
        int breakOrderBonus = bindBreakOrder ? 3 : 0;
        if (config.forcePassMandatoryChokepoint
                && isMandatoryDeliveryChokepoint(snapshot, nextHop, self.getCurrentNodeId(), deliveryTarget(self, config))
                && attack + breakOrderBonus < defense) {
            return ActionCommand.forcedPass(nextHop);
        }
        if (attack + breakOrderBonus >= defense || attack > 0) {
            ActionCommand action = ActionCommand.breakGuard(nextHop, good, bad);
            if (bindBreakOrder && attack + breakOrderBonus >= defense) {
                action.withRushTactic("BREAK_ORDER");
            }
            return action;
        }
        return ActionCommand.forcedPass(nextHop);
    }

    private boolean shouldForcePassForUrgentTaskBehindGuard(GameSnapshot snapshot, PlayerState self,
                                                            L4StrategyConfig config, String nextHop) {
        if (snapshot.getRound() >= config.latestTaskRound
                || self.getTaskScore() >= Math.max(0, config.minTaskScoreBeforeDeliveryClosure)) {
            return false;
        }
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || !nextHop.equals(task.getString("nodeId"))
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")
                    || (task.containsKey("active") && !task.getBooleanValue("active"))
                    || task.getIntValue("score") < 15
                    || (task.getIntValue("ownerPlayerId") != 0
                    && task.getIntValue("ownerPlayerId") != self.getPlayerId())) {
                continue;
            }
            int expireRound = task.getIntValue("expireRound");
            if (expireRound <= 0) {
                continue;
            }
            int remaining = expireRound - snapshot.getRound();
            int processRound = Math.max(1, Math.max(task.getIntValue("processRound"),
                    Math.max(task.getIntValue("processRounds"), task.getIntValue("durationRounds"))));
            if (remaining <= processRound + 55) {
                return true;
            }
        }
        return false;
    }

    private boolean shouldSetGuard(GameSnapshot snapshot, PlayerState self, L4StrategyConfig config) {
        String nodeId = self.getCurrentNodeId();
        if (nodeId == null || !config.strategicGuardNodes.contains(nodeId)) {
            return false;
        }
        if (snapshot.getRound() >= config.rushMinRound || self.getGoodFruit() < 2) {
            return false;
        }
        if (config.avoidMandatoryChokepointGuard && wouldCreateMandatoryChokepointBlock(snapshot, self, config, nodeId)) {
            return false;
        }
        JSONObject guard = snapshot.guardAt(nodeId);
        if (guard != null && guard.getIntValue("defense") > 0) {
            return false;
        }
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null || opponent.getCurrentNodeId() == null) {
            return true;
        }
        int selfDistance = snapshot.hopDistance(nodeId, config.gateNodeId);
        int opponentDistance = snapshot.hopDistance(opponent.getCurrentNodeId(), config.gateNodeId);
        return opponentDistance > selfDistance;
    }

    private boolean wouldCreateMandatoryChokepointBlock(GameSnapshot snapshot, PlayerState self,
                                                        L4StrategyConfig config, String nodeId) {
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null || nodeId == null) {
            return false;
        }
        String opponentTarget = deliveryTarget(opponent, config);
        if (isMandatoryDeliveryChokepoint(snapshot, nodeId, opponent.getCurrentNodeId(), opponentTarget)) {
            return true;
        }
        return isMandatoryDeliveryChokepoint(snapshot, nodeId, opponent.getNextNodeId(), opponentTarget);
    }

    // 如果绕开该节点后无法抵达交付目标，则把它视为强卡点，避免主动蹲守。
    private boolean isMandatoryDeliveryChokepoint(GameSnapshot snapshot, String nodeId,
                                                  String fromNodeId, String targetNodeId) {
        if (nodeId == null || fromNodeId == null || targetNodeId == null
                || nodeId.equals(fromNodeId) || nodeId.equals(targetNodeId)) {
            return false;
        }
        if (snapshot.path(fromNodeId, targetNodeId, false, false).isEmpty()) {
            return false;
        }
        return !snapshot.canReachAvoidingNode(fromNodeId, targetNodeId, nodeId, false, false);
    }

    private String deliveryTarget(PlayerState state, L4StrategyConfig config) {
        return state != null && state.isVerified() ? config.terminalNodeId : config.gateNodeId;
    }
}
