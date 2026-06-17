package com.huawei.game.demo.official.d10.strategy;

import com.huawei.game.demo.official.d10.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d10.world.Cards;
import com.huawei.game.demo.official.d10.world.Contest;
import com.huawei.game.demo.official.d10.world.Memory;
import com.huawei.game.demo.official.d10.world.Node;
import com.huawei.game.demo.official.d10.world.PlayerView;
import com.huawei.game.demo.official.d10.world.World;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * D10 设卡防守型大脑（自研）：在关键关隘设满防御设卡(extra=3)，
 * 小队增援己方设卡加固；护卫行动点只留给设卡，不出兵争窗口牌。
 */
public final class D10GuardBuilderStrategy implements Strategy {
    // 只堵 S10 武关（KEY_PASS，最关键且可被 S09→S11 绕开）：攻坚型会破它，非战斗型可绕行，
    // 既保留"满防设卡+增援"的招牌，又不至于把所有对手堵到交不了货。
    private static final Set<String> KEY_GUARD_NODES = Set.of("S10");
    private static final String LAST_GUARD = "lastGuardNode";

    @Override
    public RoleActionCommand chooseMain(World world, Memory memory) {
        PlayerView me = world.me;
        String cur = me.currentNodeId;

        if (!me.verified && KEY_GUARD_NODES.contains(cur) && me.guardActionPoint > 0 && me.goodFruit >= 2) {
            Node node = world.node(cur);
            boolean occupied = node != null && node.guard != null && node.guard.isActive();
            if (!occupied) {
                memory.counters.put(LAST_GUARD, cur.hashCode());
                memory.scoutedLocally.add(cur); // 复用集合记录已设卡节点
                int extra = Math.min(3, Math.max(1, me.goodFruit - 1));
                return RoleActionCommand.setGuard(cur, extra);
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
        reinforce(world, memory).ifPresent(out::add);
        windowCard(world).ifPresent(out::add);
        return out;
    }

    /** 小队增援己方已设卡的关隘（每个节点只增援一次）。 */
    private Optional<RoleActionCommand> reinforce(World world, Memory memory) {
        PlayerView me = world.me;
        if (world.rushPhase() || me.squadAvailable < 2) {
            return Optional.empty();
        }
        for (Node n : world.nodes.values()) {
            if (n.guard != null && n.guard.isMine(me.teamId) && n.guard.defense < n.guard.maxDefense
                    && !memory.abandonedTasks.contains("reinforced#" + n.id)
                    && world.map.reachable(me.currentNodeId, n.id, world.weather.penalizedRouteTypes)) {
                memory.abandonedTasks.add("reinforced#" + n.id); // 复用集合做"已增援"去重
                return Optional.of(RoleActionCommand.squadReinforce(n.id));
            }
        }
        return Optional.empty();
    }

    private RoleActionCommand claimHere(World world, Memory memory, String cur) {
        Node node = world.node(cur);
        if (node == null) {
            return null;
        }
        String res = node.bestResource(D10GuardBuilderStrategy::value);
        if (res == null || memory.claimAbandoned(cur, res)) {
            return null;
        }
        return RoleActionCommand.claimResource(cur, res);
    }

    /** 设卡型：护卫点留给设卡，窗口牌不用兵争。 */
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
