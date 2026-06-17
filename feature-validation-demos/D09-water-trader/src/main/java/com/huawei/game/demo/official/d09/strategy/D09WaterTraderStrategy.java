package com.huawei.game.demo.official.d09.strategy;

import com.huawei.game.demo.official.d09.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d09.world.Cards;
import com.huawei.game.demo.official.d09.world.Contest;
import com.huawei.game.demo.official.d09.world.Memory;
import com.huawei.game.demo.official.d09.world.Node;
import com.huawei.game.demo.official.d09.world.PlayerView;
import com.huawei.game.demo.official.d09.world.Task;
import com.huawei.game.demo.official.d09.world.World;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * D09 水路换运型大脑（自研）：偏走水路，在 S04 登船 / S05 换运，
 * 主动抢「T08 码头争船」任务触发码头窗口，暴雨时切回官道。
 */
public final class D09WaterTraderStrategy implements Strategy {
    private static final String BOARD = "S04";
    private static final String TRANSFER = "S05";
    private static final Set<String> AFTER_WATER = Set.of("S05", "S09", "S10", "S11", "S12", "S13", "S14", "S15");

    @Override
    public RoleActionCommand chooseMain(World world, Memory memory) {
        String cur = world.me.currentNodeId;

        Task dock = dockTaskAt(world, cur);
        if (dock != null && !memory.abandonedTasks.contains(dock.taskId)) {
            return RoleActionCommand.claimTask(dock.taskId);
        }

        RoleActionCommand claim = claimHere(world, memory, cur);
        if (claim != null) {
            return claim;
        }

        return SafetyNet.advance(world, waterTarget(world, cur));
    }

    @Override
    public List<RoleActionCommand> extras(World world, Memory memory, RoleActionCommand main) {
        List<RoleActionCommand> out = new ArrayList<>();
        windowCard(world).ifPresent(out::add);
        return out;
    }

    /** 未验核优先走水路途经点（S04→S05），暴雨改官道；已验核/已过水路 → 直奔宫门/终点。 */
    private String waterTarget(World world, String cur) {
        PlayerView me = world.me;
        String fin = me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE;
        if (me.verified || AFTER_WATER.contains(cur) || world.weather.rainOnWater()) {
            return fin;
        }
        return BOARD.equals(cur) ? TRANSFER : BOARD;
    }

    private Task dockTaskAt(World world, String cur) {
        for (Task t : world.tasks) {
            if (t.open() && t.inTime(world.round) && t.at(cur)
                    && ("T08".equals(t.templateId) || "WIN_DOCK_WINDOW".equals(t.processType))) {
                return t;
            }
        }
        return null;
    }

    private RoleActionCommand claimHere(World world, Memory memory, String cur) {
        Node node = world.node(cur);
        if (node == null) {
            return null;
        }
        String resource = node.bestResource(D09WaterTraderStrategy::resourceValue);
        if (resource == null || memory.claimAbandoned(cur, resource)) {
            return null;
        }
        return RoleActionCommand.claimResource(cur, resource);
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

    private static int resourceValue(String type) {
        return switch (type) {
            case "FAST_HORSE" -> 100;
            case "ICE_BOX" -> 90;
            case "SHORT_HORSE" -> 80;
            case "BOAT_RIGHT" -> 60;
            case "PASS_TOKEN", "OFFICIAL_PERMIT" -> 45;
            case "INTEL" -> 20;
            default -> 0;
        };
    }
}
