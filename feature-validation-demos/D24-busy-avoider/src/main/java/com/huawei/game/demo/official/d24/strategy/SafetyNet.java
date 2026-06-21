package com.huawei.game.demo.official.d24.strategy;

import com.huawei.game.demo.official.d24.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d24.world.Memory;
import com.huawei.game.demo.official.d24.world.Node;
import com.huawei.game.demo.official.d24.world.PlayerView;
import com.huawei.game.demo.official.d24.world.World;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * 公共安全兜底（把冒烟换来的"必须正确"行为沉淀成一层，所有 demo 共用）：
 * 交付/忙碌/退避/续行/强制处理(等 PROCESS_COMPLETE 才离站)/宫门验核/终点交付。
 */
public final class SafetyNet {
    public static final String GATE = "S14";
    public static final String TERMINAL = "S15";
    public static final Set<String> PROCESS_STATIONS = Set.of("S02", "S04", "S05", "S11", "S13");

    private SafetyNet() {
    }

    /** 有强制/安全动作就返回它；否则交给各 demo 的策略。 */
    public static Optional<RoleActionCommand> mandatory(World world, Memory memory) {
        PlayerView me = world.me;
        if (me == null) {
            return Optional.of(RoleActionCommand.waitAction());
        }
        if (me.delivered) {
            return Optional.of(RoleActionCommand.waitAction());
        }
        if (me.moving() && has(me.nextNodeId)) {
            // 续行——但若前方目标节点中途被敌方设卡挡住，则不再盲目续行，交给策略破关/绕行/强通。
            Node ahead = world.node(me.nextNodeId);
            boolean blockedByGuard = ahead != null && ahead.guard != null && ahead.guard.isEnemyOf(me.teamId);
            if (!blockedByGuard) {
                return Optional.of(RoleActionCommand.moveTo(me.nextNodeId));
            }
        }
        if (me.busy()) {
            return Optional.of(RoleActionCommand.waitAction());
        }
        if (memory.backingOff(world.round)) {
            return Optional.of(RoleActionCommand.waitAction());
        }
        String cur = me.currentNodeId;
        if (!has(cur)) {
            return Optional.of(RoleActionCommand.waitAction());
        }
        if (PROCESS_STATIONS.contains(cur) && !memory.processedStations.contains(cur)) {
            if (yieldTo(world, cur) && memory.bump("yield#" + cur) <= 2) {
                return Optional.of(RoleActionCommand.waitAction());
            }
            return Optional.of(RoleActionCommand.process(cur));
        }
        if (me.verified && TERMINAL.equals(cur)) {
            return Optional.of(RoleActionCommand.deliver());
        }
        if (!me.verified && GATE.equals(cur)) {
            if (yieldTo(world, cur) && memory.bump("yield#" + cur) <= 2) {
                return Optional.of(RoleActionCommand.waitAction());
            }
            return Optional.of(RoleActionCommand.verifyGate(GATE));
        }
        return Optional.empty();
    }

    /**
     * 同站避撞：对手也在本处理/宫门节点、且我的 playerId 更大时，让对手先处理一拍，
     * 避免两车同帧争夺触发平局冷却。代价仅几拍（等对手处理完），远小于 18 回合冷却。
     */
    private static boolean yieldTo(World world, String node) {
        for (PlayerView other : world.others) {
            if (node.equals(other.currentNodeId) && world.me.playerId > other.playerId) {
                return true;
            }
        }
        return false;
    }

    /** 顺手用掉能直接提分的资源：鲜度低用冰鉴(保品质分)、没移动 buff 用马(提速赚用时分)。 */
    public static Optional<RoleActionCommand> opportunisticResource(World world) {
        PlayerView me = world.me;
        if (me == null || me.delivered) {
            return Optional.empty();
        }
        if (me.freshness > 0.0D && me.freshness <= 76.0D && me.has("ICE_BOX")) {
            return Optional.of(RoleActionCommand.useResource("ICE_BOX"));
        }
        if (!me.moveBuffActive && (me.has("FAST_HORSE") || me.has("SHORT_HORSE"))) {
            return Optional.of(RoleActionCommand.useResource(me.has("FAST_HORSE") ? "FAST_HORSE" : "SHORT_HORSE"));
        }
        return Optional.empty();
    }

    /** 朝目标推进：下一跳是敌方设卡先尝试绕开、绕不开则强行通行；是障碍则先清障。供各策略复用。 */
    public static RoleActionCommand advance(World world, String target) {
        PlayerView me = world.me;
        Set<String> penalized = world.weather.penalizedRouteTypes;
        Optional<String> hop = world.map.nextHop(me.currentNodeId, target, penalized);
        if (hop.isEmpty()) {
            return RoleActionCommand.waitAction();
        }
        Node next = world.node(hop.get());
        if (next != null && next.guard != null && next.guard.isEnemyOf(me.teamId)) {
            Optional<String> around = world.map.nextHopAvoiding(me.currentNodeId, target, penalized,
                    enemyGuardedNodes(world));
            if (around.isPresent()) {
                return stepInto(world, around.get());
            }
            // 绕不开 → 强行通行（攻坚型已在 chooseMain 里用 BREAK_GUARD 覆盖）。
            return RoleActionCommand.forcedPass(hop.get());
        }
        return stepInto(world, hop.get());
    }

    private static RoleActionCommand stepInto(World world, String hop) {
        Node node = world.node(hop);
        if (node != null && node.hasObstacle) {
            return RoleActionCommand.clearObstacle(hop);
        }
        return RoleActionCommand.moveTo(hop);
    }

    private static Set<String> enemyGuardedNodes(World world) {
        Set<String> out = new HashSet<>();
        for (Node node : world.nodes.values()) {
            if (node.guard != null && node.guard.isEnemyOf(world.me.teamId)) {
                out.add(node.id);
            }
        }
        return out;
    }

    private static boolean has(String s) {
        return s != null && !s.isBlank();
    }
}
