package com.huawei.game.demo.official.d11.strategy;

import com.huawei.game.demo.official.d11.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d11.world.Cards;
import com.huawei.game.demo.official.d11.world.Contest;
import com.huawei.game.demo.official.d11.world.Memory;
import com.huawei.game.demo.official.d11.world.Node;
import com.huawei.game.demo.official.d11.world.PlayerView;
import com.huawei.game.demo.official.d11.world.World;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * D11 破关强攻型大脑（自研）：猎杀挡路的敌方设卡。
 * 满投破关（2 好 + 2 坏 = 12，必穿 ≤7 防御），可绑 BREAK_ORDER 急策；
 * 资源不够且时间紧则强行通行；小队提前削弱前方关隘。不设卡。
 */
public final class D11BreakerStrategy implements Strategy {

    @Override
    public RoleActionCommand chooseMain(World world, Memory memory) {
        PlayerView me = world.me;
        String cur = me.currentNodeId;
        String target = me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE;

        Optional<String> hop = world.map.nextHop(cur, target, world.weather.penalizedRouteTypes);
        if (hop.isPresent()) {
            Node next = world.node(hop.get());
            if (next != null && next.guard != null && next.guard.isEnemyOf(me.teamId)) {
                return assault(world, next.guard.defense, hop.get());
            }
        }
        RoleActionCommand claim = claimHere(world, memory, cur);
        if (claim != null) {
            return claim;
        }
        return SafetyNet.advance(world, target);
    }

    @Override
    public List<RoleActionCommand> extras(World world, Memory memory, RoleActionCommand main) {
        List<RoleActionCommand> out = new ArrayList<>();
        squadWeaken(world, main).ifPresent(out::add);
        windowCard(world).ifPresent(out::add);
        return out;
    }

    /** 凑够攻击值满投破关；够则 BREAK_GUARD（条件满足绑 BREAK_ORDER），不够则强通/攒资源。 */
    private RoleActionCommand assault(World world, int defense, String hop) {
        PlayerView me = world.me;
        int maxGood = Math.min(2, me.goodFruit);
        int maxBad = Math.min(2, me.badFruit);
        int good = 0;
        int bad = 0;
        while (good < maxGood && attack(good, bad) < defense) {
            good++;
        }
        while (bad < maxBad && attack(good, bad) < defense) {
            bad++;
        }
        if (attack(good, bad) >= defense && (good > 0 || bad > 0)) {
            RoleActionCommand cmd = RoleActionCommand.breakGuard(hop, good, bad);
            if (me.breakOrderReady && me.goodFruit >= good + 1 && me.badFruit >= bad + 2) {
                cmd = cmd.withRushTactic("BREAK_ORDER");
            }
            return cmd;
        }
        if (world.round >= 50 || me.freshness <= 72.0D) {
            return RoleActionCommand.forcedPass(hop);
        }
        return RoleActionCommand.waitAction();
    }

    /** 小队提前削弱路线前方另一处敌方设卡（不是主车正在打的那处），为后续破关降本。 */
    private Optional<RoleActionCommand> squadWeaken(World world, RoleActionCommand main) {
        PlayerView me = world.me;
        if (world.rushPhase() || me.squadAvailable < 2) {
            return Optional.empty();
        }
        for (Node n : world.nodes.values()) {
            if (n.guard != null && n.guard.isEnemyOf(me.teamId) && !n.id.equals(main.getTargetNodeId())
                    && world.map.reachable(me.currentNodeId, n.id, world.weather.penalizedRouteTypes)) {
                return Optional.of(RoleActionCommand.squadWeaken(n.id));
            }
        }
        return Optional.empty();
    }

    private RoleActionCommand claimHere(World world, Memory memory, String cur) {
        Node node = world.node(cur);
        if (node == null) {
            return null;
        }
        String res = node.bestResource(D11BreakerStrategy::value);
        if (res == null || memory.claimAbandoned(cur, res)) {
            return null;
        }
        return RoleActionCommand.claimResource(cur, res);
    }

    private Optional<RoleActionCommand> windowCard(World world) {
        for (Contest c : world.contests) {
            if (c.openFor(world.me.playerId, world.round)) {
                String card = Cards.best(world.me, true);
                if (!Cards.ABSTAIN.equals(card)) {
                    return Optional.of(RoleActionCommand.windowCard(c.contestId, card));
                }
            }
        }
        return Optional.empty();
    }

    private static int attack(int good, int bad) {
        return good * 2 + bad * 4;
    }

    private static int value(String type) {
        return switch (type) {
            case "FAST_HORSE" -> 100;
            case "ICE_BOX" -> 90;
            case "SHORT_HORSE" -> 80;
            case "PASS_TOKEN", "OFFICIAL_PERMIT" -> 45;
            default -> 0;
        };
    }
}
