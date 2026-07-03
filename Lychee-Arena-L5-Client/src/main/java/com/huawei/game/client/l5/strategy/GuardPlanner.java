package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

class GuardPlanner {
    private final RushPlanner rushPlanner;

    GuardPlanner(RushPlanner rushPlanner) {
        this.rushPlanner = rushPlanner;
    }

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config, String nextHop) {
        ActionCommand breakOrPass = breakEnemyGuardIfNeeded(snapshot, self, config, nextHop);
        if (breakOrPass != null) {
            return breakOrPass;
        }
        if (shouldSetGuard(snapshot, self, config)) {
            int extra = Math.min(config.guardExtraGoodFruit, Math.max(0, self.getGoodFruit() - 1));
            return ActionCommand.setGuard(self.getCurrentNodeId(), extra);
        }
        return null;
    }

    private ActionCommand breakEnemyGuardIfNeeded(GameSnapshot snapshot, PlayerState self,
                                                  L5StrategyConfig config, String nextHop) {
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
                                                            L5StrategyConfig config, String nextHop) {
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

    private boolean shouldSetGuard(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        String nodeId = self.getCurrentNodeId();
        if (nodeId == null || !config.strategicGuardNodes.contains(nodeId)) {
            return false;
        }
        if (snapshot.getRound() >= config.rushMinRound || self.getGoodFruit() < 2) {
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
}

