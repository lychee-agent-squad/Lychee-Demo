package com.huawei.game.demo.official.d08.strategy;

import com.huawei.game.demo.official.d08.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d08.world.Cards;
import com.huawei.game.demo.official.d08.world.Contest;
import com.huawei.game.demo.official.d08.world.Memory;
import com.huawei.game.demo.official.d08.world.Node;
import com.huawei.game.demo.official.d08.world.PlayerView;
import com.huawei.game.demo.official.d08.world.Task;
import com.huawei.game.demo.official.d08.world.World;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * D08 清障工程型大脑（自研）：主动走山路(S06→S08)去吃障碍，
 * 在障碍点抢 T04 清障任务拿分，小队提前清前方障碍；后期保交付则切回官道。
 */
public final class D08ObstacleEngineerStrategy implements Strategy {
    private static final Set<String> AFTER_MOUNTAIN = Set.of("S08", "S10", "S11", "S12", "S13", "S14", "S15");
    private static final int MOUNTAIN_GIVEUP_ROUND = 360;

    @Override
    public RoleActionCommand chooseMain(World world, Memory memory) {
        String cur = world.me.currentNodeId;

        Task t04 = clearTaskAt(world, cur);
        if (t04 != null && !memory.abandonedTasks.contains(t04.taskId)) {
            return RoleActionCommand.claimTask(t04.taskId);
        }
        RoleActionCommand claim = claimHere(world, memory, cur);
        if (claim != null) {
            return claim;
        }
        return SafetyNet.advance(world, mountainTarget(world, cur));
    }

    @Override
    public List<RoleActionCommand> extras(World world, Memory memory, RoleActionCommand main) {
        List<RoleActionCommand> out = new ArrayList<>();
        squadClear(world, main).ifPresent(out::add);
        windowCard(world).ifPresent(out::add);
        return out;
    }

    /**
     * 走最短路（保证交付）：主车清掉主线必经障碍 S11，小队远程清 S06/S08；
     * 山路全程太慢（600 回合内交不了货），故不强绕山路，清障靠主车+小队完成。
     */
    private String mountainTarget(World world, String cur) {
        return world.me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE;
    }

    private Task clearTaskAt(World world, String cur) {
        for (Task t : world.tasks) {
            if (t.open() && t.inTime(world.round) && t.at(cur)
                    && ("T04".equals(t.templateId) || "CLEAR_OBSTACLE".equals(t.processType))) {
                return t;
            }
        }
        return null;
    }

    /** 小队提前清掉路线前方最近的障碍（不是主车正在清的那个）。 */
    private Optional<RoleActionCommand> squadClear(World world, RoleActionCommand main) {
        PlayerView me = world.me;
        if (world.rushPhase() || me.squadAvailable < 2) {
            return Optional.empty();
        }
        String best = null;
        int bestDist = Integer.MAX_VALUE;
        for (Node n : world.nodes.values()) {
            if (!n.hasObstacle || n.id.equals(me.currentNodeId) || n.id.equals(main.getTargetNodeId())) {
                continue;
            }
            OptionalInt d = world.map.distance(me.currentNodeId, n.id, world.weather.penalizedRouteTypes);
            if (d.isPresent() && d.getAsInt() < bestDist) {
                bestDist = d.getAsInt();
                best = n.id;
            }
        }
        return best == null ? Optional.empty() : Optional.of(RoleActionCommand.squadClear(best));
    }

    private RoleActionCommand claimHere(World world, Memory memory, String cur) {
        Node node = world.node(cur);
        if (node == null) {
            return null;
        }
        String res = node.bestResource(D08ObstacleEngineerStrategy::value);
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

    private static int value(String type) {
        return switch (type) {
            case "FAST_HORSE" -> 100;
            case "ICE_BOX" -> 90;
            case "SHORT_HORSE" -> 80;
            case "INTEL" -> 20;
            default -> 0;
        };
    }
}
