package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

class SquadPlanner {
    private static final int SQUAD_SCOUT_COST = 1;
    private static final int SQUAD_CLEAR_COST = 2;
    private static final int SQUAD_SUPPORT_COST = 2;

    private final Set<String> dispatchedTargets = new HashSet<>();

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (snapshot.isRushPhase() || self.getSquadAvailable() <= 0 || config.terminalNodeId.equals(self.getCurrentNodeId())) {
            return null;
        }
        ActionCommand clear = remoteClear(snapshot, self, config);
        if (clear != null) {
            return clear;
        }
        ActionCommand scout = scoutUpcomingHorseTask(snapshot, self);
        if (scout != null) {
            return scout;
        }
        if (self.getSquadAvailable() >= SQUAD_SUPPORT_COST) {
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
                String dispatchKey = "SCOUT:" + target;
                if (snapshot.isNode(target) && !dispatchedTargets.contains(dispatchKey)) {
                    dispatchedTargets.add(dispatchKey);
                    return ActionCommand.squadScout(target);
                }
            }
        }
        return null;
    }

    private ActionCommand scoutUpcomingHorseTask(GameSnapshot snapshot, PlayerState self) {
        if (self.getSquadAvailable() < SQUAD_SCOUT_COST
                || snapshot.getRound() < 90
                || snapshot.getRound() > 200) {
            return null;
        }
        for (String target : horseRaceNodes(snapshot)) {
            String dispatchKey = "SCOUT:" + target;
            if (dispatchedTargets.contains(dispatchKey)
                    || !isApproachingHorseObjective(snapshot, self, target)
                    || !hasHorseRaceObjective(snapshot, target)) {
                continue;
            }
            dispatchedTargets.add(dispatchKey);
            return ActionCommand.squadScout(target);
        }
        return null;
    }

    private List<String> horseRaceNodes(GameSnapshot snapshot) {
        List<String> targets = new ArrayList<>();
        for (String nodeId : snapshot.getNodes().keySet()) {
            if (hasHorseRaceObjective(snapshot, nodeId)) {
                targets.add(nodeId);
            }
        }
        return targets;
    }

    private boolean isApproachingHorseObjective(GameSnapshot snapshot, PlayerState self, String targetNodeId) {
        int distance = snapshot.hopDistance(self.getCurrentNodeId(), targetNodeId);
        return distance != Integer.MAX_VALUE && distance <= 2;
    }

    private boolean hasHorseRaceObjective(GameSnapshot snapshot, String targetNodeId) {
        JSONObject node = snapshot.node(targetNodeId);
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        if (stock != null && stock.getIntValue("FAST_HORSE") > 0) {
            return true;
        }
        for (JSONObject task : snapshot.getTasks()) {
            if (task == null
                    || !targetNodeId.equals(task.getString("nodeId"))
                    || task.getBooleanValue("completed")
                    || task.getBooleanValue("failed")
                    || !task.getBooleanValue("active")) {
                continue;
            }
            if ("T06".equals(task.getString("taskTemplateId"))
                    || "CLAIM_TASK".equals(task.getString("processType"))) {
                return true;
            }
        }
        return false;
    }

    private ActionCommand remoteClear(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (self.getSquadAvailable() < SQUAD_CLEAR_COST) {
            return null;
        }
        for (String target : config.squadClearTargets) {
            if (snapshot.isObstacle(target) && !target.equals(self.getCurrentNodeId())
                    && !dispatchedTargets.contains(target)
                    && !wouldDestroyNearbyTask(snapshot, self, target, config)
                    && !shouldDelayClearForSquadSlot(snapshot, self, target)) {
                dispatchedTargets.add(target);
                return ActionCommand.squadClear(target);
            }
        }
        for (String target : snapshot.getNodes().keySet()) {
            if (snapshot.isObstacle(target) && !target.equals(self.getCurrentNodeId())
                    && !dispatchedTargets.contains(target)
                    && !wouldDestroyNearbyTask(snapshot, self, target, config)
                    && !shouldDelayClearForSquadSlot(snapshot, self, target)) {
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

    private boolean shouldDelayClearForSquadSlot(GameSnapshot snapshot, PlayerState self, String target) {
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null
                || opponent.isDelivered()
                || opponent.isRetired()
                || opponent.getSquadAvailable() < SQUAD_CLEAR_COST) {
            return false;
        }
        return !isOwnSquadSlot(snapshot, self, opponent, "SQUAD_CLEAR:" + target);
    }

    private boolean isOwnSquadSlot(GameSnapshot snapshot, PlayerState self, PlayerState opponent, String objectKey) {
        int ownSlot = retrySlot(snapshot, objectKey, self.getPlayerId());
        if (opponent != null
                && opponent.getPlayerId() != self.getPlayerId()
                && ownSlot == retrySlot(snapshot, objectKey, opponent.getPlayerId())) {
            int baseSlot = Math.floorMod(stableHash(snapshot.getMatchId() + ":" + objectKey), 3);
            long ownRank = unsignedHash(snapshot.getMatchId() + ":" + objectKey + ":" + self.getPlayerId());
            long opponentRank = unsignedHash(snapshot.getMatchId() + ":" + objectKey + ":" + opponent.getPlayerId());
            ownSlot = Math.floorMod(baseSlot + (Long.compareUnsigned(ownRank, opponentRank) <= 0 ? 0 : 1), 3);
        }
        return Math.floorMod(snapshot.getRound(), 3) == ownSlot;
    }

    private int retrySlot(GameSnapshot snapshot, String objectKey, int playerId) {
        return Math.floorMod(stableHash(snapshot.getMatchId() + ":" + objectKey + ":" + playerId), 3);
    }

    private long unsignedHash(String value) {
        return Integer.toUnsignedLong(stableHash(value));
    }

    private int stableHash(String value) {
        int hash = 17;
        if (value == null) {
            return hash;
        }
        for (int i = 0; i < value.length(); i++) {
            hash = 31 * hash + value.charAt(i);
        }
        return hash;
    }
}

