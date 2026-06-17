package com.huawei.game.demo.official.d13.strategy;

import com.huawei.game.demo.official.d13.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d13.world.Cards;
import com.huawei.game.demo.official.d13.world.Contest;
import com.huawei.game.demo.official.d13.world.Memory;
import com.huawei.game.demo.official.d13.world.Node;
import com.huawei.game.demo.official.d13.world.PlayerView;
import com.huawei.game.demo.official.d13.world.World;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * D13 小队干扰型大脑（自研）：在 S10 武关设一道控点卡（供增援演示），
 * 小队"干扰优先 + 人手配额"——削弱敌卡 > 增援己卡 > 清障(留 2 人) > 不把人手清光。
 */
public final class D13SquadDisruptorStrategy implements Strategy {
    private static final String CONTROL_NODE = "S10";

    @Override
    public RoleActionCommand chooseMain(World world, Memory memory) {
        PlayerView me = world.me;
        String cur = me.currentNodeId;

        if (CONTROL_NODE.equals(cur) && !me.verified && me.guardActionPoint > 0 && me.goodFruit >= 2) {
            Node node = world.node(cur);
            boolean occupied = node != null && node.guard != null && node.guard.isActive();
            if (!occupied && !memory.scoutedLocally.contains("guarded#" + cur)) {
                memory.scoutedLocally.add("guarded#" + cur);
                return RoleActionCommand.setGuard(cur, Math.min(2, Math.max(1, me.goodFruit - 1)));
            }
        }
        RoleActionCommand claim = claimHere(world, memory, cur);
        if (claim != null) {
            return claim;
        }
        return SafetyNet.advance(world, me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE);
    }

    @Override
    public List<RoleActionCommand> extras(World world, Memory memory, RoleActionCommand main) {
        List<RoleActionCommand> out = new ArrayList<>();
        squad(world, memory).ifPresent(out::add);
        windowCard(world).ifPresent(out::add);
        return out;
    }

    private Optional<RoleActionCommand> squad(World world, Memory memory) {
        PlayerView me = world.me;
        if (world.rushPhase() || me.squadAvailable < 2) {
            return Optional.empty();
        }
        Node enemy = enemyGuard(world);
        if (enemy != null) {
            return Optional.of(RoleActionCommand.squadWeaken(enemy.id));
        }
        Node own = ownGuardToReinforce(world, memory);
        if (own != null) {
            memory.abandonedTasks.add("reinforced#" + own.id);
            return Optional.of(RoleActionCommand.squadReinforce(own.id));
        }
        if (me.squadAvailable >= 4) {
            Node obstacle = nearestObstacle(world);
            if (obstacle != null) {
                return Optional.of(RoleActionCommand.squadClear(obstacle.id));
            }
        }
        return Optional.empty();
    }

    private Node enemyGuard(World world) {
        PlayerView me = world.me;
        for (Node n : world.nodes.values()) {
            if (n.guard != null && n.guard.isEnemyOf(me.teamId)
                    && world.map.reachable(me.currentNodeId, n.id, world.weather.penalizedRouteTypes)) {
                return n;
            }
        }
        return null;
    }

    private Node ownGuardToReinforce(World world, Memory memory) {
        PlayerView me = world.me;
        for (Node n : world.nodes.values()) {
            if (n.guard != null && n.guard.isMine(me.teamId) && n.guard.defense < n.guard.maxDefense
                    && !memory.abandonedTasks.contains("reinforced#" + n.id)
                    && world.map.reachable(me.currentNodeId, n.id, world.weather.penalizedRouteTypes)) {
                return n;
            }
        }
        return null;
    }

    private Node nearestObstacle(World world) {
        PlayerView me = world.me;
        Node best = null;
        int bestDist = Integer.MAX_VALUE;
        for (Node n : world.nodes.values()) {
            if (!n.hasObstacle || n.id.equals(me.currentNodeId)) {
                continue;
            }
            OptionalInt d = world.map.distance(me.currentNodeId, n.id, world.weather.penalizedRouteTypes);
            if (d.isPresent() && d.getAsInt() < bestDist) {
                bestDist = d.getAsInt();
                best = n;
            }
        }
        return best;
    }

    private RoleActionCommand claimHere(World world, Memory memory, String cur) {
        Node node = world.node(cur);
        if (node == null) {
            return null;
        }
        String res = node.bestResource(D13SquadDisruptorStrategy::value);
        if (res == null || memory.claimAbandoned(cur, res)) {
            return null;
        }
        return RoleActionCommand.claimResource(cur, res);
    }

    private Optional<RoleActionCommand> windowCard(World world) {
        for (Contest c : world.contests) {
            if (c.openFor(world.me.playerId, world.round)) {
                String card = Cards.best(world.me, false);
                if (!Cards.ABSTAIN.equals(card)) {
                    return Optional.of(RoleActionCommand.windowCard(c.contestId, card));
                }
            }
        }
        return Optional.empty();
    }

    private static int value(String type) {
        return switch (type) {
            case "FAST_HORSE" -> 100;
            case "ICE_BOX" -> 90;
            case "SHORT_HORSE" -> 80;
            default -> 0;
        };
    }
}
