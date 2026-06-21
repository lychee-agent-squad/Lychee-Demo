package com.huawei.game.demo.official.d22.strategy;

import com.huawei.game.demo.official.d22.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d22.world.GuardInfo;
import com.huawei.game.demo.official.d22.world.Memory;
import com.huawei.game.demo.official.d22.world.Node;
import com.huawei.game.demo.official.d22.world.PlayerView;
import com.huawei.game.demo.official.d22.world.World;
import java.util.Optional;
import java.util.HashSet;
import java.util.Set;

/**
 * D22 最小反制：遇到敌方设卡后按 BREAK_GUARD -> FORCED_PASS -> 绕路升级。
 */
public final class D22GuardCounterStrategy implements Strategy {
    @Override
    public RoleActionCommand chooseMain(World world, Memory memory) {
        PlayerView me = world.me;
        String target = me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE;
        Optional<String> hop = world.map.nextHop(me.currentNodeId, target, world.weather.penalizedRouteTypes);
        if (hop.isPresent()) {
            Node next = world.node(hop.get());
            if (next != null && next.guard != null && next.guard.isEnemyOf(me.teamId)) {
                return counterGuard(world, memory, next);
            }
        }
        return SafetyNet.advance(world, target);
    }

    private RoleActionCommand counterGuard(World world, Memory memory, Node guardedNode) {
        PlayerView me = world.me;
        if (memory.failed("FORCED_PASS", guardedNode.id)) {
            return routeAround(world, guardedNode.id).orElseGet(() -> RoleActionCommand.waitAction());
        }
        if (memory.failed("BREAK_GUARD", guardedNode.id)) {
            return RoleActionCommand.forcedPass(guardedNode.id);
        }
        GuardInfo guard = guardedNode.guard;
        int goodSpend = Math.min(2, me.goodFruit);
        int badSpend = 0;
        while (attackValue(goodSpend, badSpend) < guard.defense && badSpend < 2 && badSpend < me.badFruit) {
            badSpend++;
        }
        if (attackValue(goodSpend, badSpend) > 0) {
            return RoleActionCommand.breakGuard(guardedNode.id, goodSpend, badSpend);
        }
        return RoleActionCommand.forcedPass(guardedNode.id);
    }

    private Optional<RoleActionCommand> routeAround(World world, String guardedNodeId) {
        Set<String> avoided = new HashSet<>();
        avoided.add(guardedNodeId);
        for (Node node : world.nodes.values()) {
            if (node.guard != null && node.guard.isEnemyOf(world.me.teamId)) {
                avoided.add(node.id);
            }
        }
        String target = world.me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE;
        return world.map.nextHopAvoiding(world.me.currentNodeId, target, world.weather.penalizedRouteTypes, avoided)
                .map(RoleActionCommand::moveTo);
    }

    private static int attackValue(int goodFruit, int badFruit) {
        return goodFruit * 2 + badFruit * 3;
    }
}
