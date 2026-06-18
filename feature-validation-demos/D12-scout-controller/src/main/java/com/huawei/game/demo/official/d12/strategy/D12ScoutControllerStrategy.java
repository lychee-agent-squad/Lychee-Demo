package com.huawei.game.demo.official.d12.strategy;

import com.huawei.game.demo.official.d12.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d12.world.Cards;
import com.huawei.game.demo.official.d12.world.Contest;
import com.huawei.game.demo.official.d12.world.Memory;
import com.huawei.game.demo.official.d12.world.Node;
import com.huawei.game.demo.official.d12.world.PlayerView;
import com.huawei.game.demo.official.d12.world.World;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * D12 侦查控制型大脑（自研）：按"绝对减时"对前方处理站点撒探路标记。
 * 持有情报 INTEL 时近距探路（带 targetNodeId、距离兜底），小队侦查覆盖路线处理站。
 */
public final class D12ScoutControllerStrategy implements Strategy {
    /** 可被探路标记减时的处理站，按处理时长(绝对减时)从大到小：S04(7)>S05(6)>S14(6)>S11(5)>S13(5)。 */
    private static final List<String> REDUCE_STATIONS = List.of("S04", "S05", "S14", "S11", "S13");
    private static final int INTEL_MAX_DISTANCE = 120;

    @Override
    public RoleActionCommand chooseMain(World world, Memory memory) {
        String cur = world.me.currentNodeId;

        RoleActionCommand intel = useIntel(world, memory);
        if (intel != null) {
            return intel;
        }
        RoleActionCommand claim = claimHere(world, memory, cur);
        if (claim != null) {
            return claim;
        }
        return SafetyNet.advance(world, world.me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE);
    }

    @Override
    public List<RoleActionCommand> extras(World world, Memory memory, RoleActionCommand main) {
        List<RoleActionCommand> out = new ArrayList<>();
        squadScout(world, memory).ifPresent(out::add);
        windowCard(world).ifPresent(out::add);
        return out;
    }

    /** 持有 INTEL → 对前方未标记的处理站近距探路（远目标服务端会拒、不消耗）。 */
    private RoleActionCommand useIntel(World world, Memory memory) {
        PlayerView me = world.me;
        if (me.resource("INTEL") <= 0) {
            return null;
        }
        for (String station : REDUCE_STATIONS) {
            if (station.equals(me.currentNodeId) || me.scoutedNodeIds.contains(station)
                    || memory.scoutedLocally.contains("intel#" + station)) {
                continue;
            }
            OptionalInt d = world.map.distance(me.currentNodeId, station, world.weather.penalizedRouteTypes);
            if (d.isPresent() && d.getAsInt() <= INTEL_MAX_DISTANCE) {
                memory.scoutedLocally.add("intel#" + station);
                return RoleActionCommand.useResource("INTEL", station);
            }
        }
        return null;
    }

    /** 小队侦查路线前方未标记的处理站。 */
    private Optional<RoleActionCommand> squadScout(World world, Memory memory) {
        PlayerView me = world.me;
        if (world.rushPhase() || me.squadAvailable < 1) {
            return Optional.empty();
        }
        for (String station : REDUCE_STATIONS) {
            if (station.equals(me.currentNodeId) || me.scoutedNodeIds.contains(station)
                    || memory.scoutedLocally.contains("scout#" + station)) {
                continue;
            }
            if (world.map.reachable(me.currentNodeId, station, world.weather.penalizedRouteTypes)) {
                memory.scoutedLocally.add("scout#" + station);
                return Optional.of(RoleActionCommand.squadScout(station));
            }
        }
        return Optional.empty();
    }

    private RoleActionCommand claimHere(World world, Memory memory, String cur) {
        Node node = world.node(cur);
        if (node == null) {
            return null;
        }
        String res = node.bestResource(D12ScoutControllerStrategy::value);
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
            case "INTEL" -> 100;
            case "FAST_HORSE" -> 90;
            case "ICE_BOX" -> 85;
            case "SHORT_HORSE" -> 75;
            default -> 0;
        };
    }
}
