package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

import java.util.HashSet;
import java.util.Set;

class SquadPlanner {
    private final Set<String> dispatchedTargets = new HashSet<>();

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (snapshot.isRushPhase() || self.getSquadAvailable() <= 0 || config.terminalNodeId.equals(self.getCurrentNodeId())) {
            return null;
        }
        ActionCommand clear = remoteClear(snapshot, self, config);
        if (clear != null) {
            return clear;
        }
        if (self.getSquadAvailable() >= 2) {
            ActionCommand weaken = weakenEnemyGuard(snapshot, self, config);
            if (weaken != null) {
                return weaken;
            }
            ActionCommand reinforce = reinforceOwnGuard(snapshot, self, config);
            if (reinforce != null) {
                return reinforce;
            }
        }
        if (snapshot.getRound() < 60 && self.getSquadAvailable() > 6) {
            for (String target : config.squadScoutTargets) {
                if (snapshot.isNode(target)) {
                    return ActionCommand.squadScout(target);
                }
            }
        }
        return null;
    }

    private ActionCommand remoteClear(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        for (String target : config.squadClearTargets) {
            if (snapshot.isObstacle(target) && !target.equals(self.getCurrentNodeId())
                    && !dispatchedTargets.contains(target)
                    && !wouldDestroyNearbyTask(snapshot, self, target, config)) {
                dispatchedTargets.add(target);
                return ActionCommand.squadClear(target);
            }
        }
        for (String target : snapshot.getNodes().keySet()) {
            if (snapshot.isObstacle(target) && !target.equals(self.getCurrentNodeId())
                    && !dispatchedTargets.contains(target)
                    && !wouldDestroyNearbyTask(snapshot, self, target, config)) {
                dispatchedTargets.add(target);
                return ActionCommand.squadClear(target);
            }
        }
        return null;
    }

    private boolean wouldDestroyNearbyTask(GameSnapshot snapshot, PlayerState self, String targetNodeId,
                                           L5StrategyConfig config) {
        for (JSONObject task : snapshot.getTasks()) {
            if (!targetNodeId.equals(task.getString("nodeId"))
                    || !"T04".equals(task.getString("taskTemplateId"))
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")) {
                continue;
            }
            return snapshot.hopDistance(self.getCurrentNodeId(), targetNodeId) <= config.maxTaskDetourHops + 1;
        }
        return false;
    }

    private ActionCommand weakenEnemyGuard(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        for (String target : config.strategicGuardNodes) {
            JSONObject guard = snapshot.guardAt(target);
            if (guard != null && guard.getIntValue("defense") > 0
                    && !String.valueOf(guard.getString("ownerTeamId")).equals(self.getTeamId())
                    && !dispatchedTargets.contains("WEAKEN:" + target)) {
                dispatchedTargets.add("WEAKEN:" + target);
                return ActionCommand.squadWeaken(target);
            }
        }
        return null;
    }

    private ActionCommand reinforceOwnGuard(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        for (String target : config.strategicGuardNodes) {
            JSONObject guard = snapshot.guardAt(target);
            if (guard != null && guard.getIntValue("defense") > 0
                    && String.valueOf(guard.getString("ownerTeamId")).equals(self.getTeamId())
                    && !dispatchedTargets.contains("REINFORCE:" + target)) {
                dispatchedTargets.add("REINFORCE:" + target);
                return ActionCommand.squadReinforce(target);
            }
        }
        return null;
    }
}
