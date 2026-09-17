package com.huawei.game.demo.official.d25.strategy;

import com.huawei.game.demo.official.d25.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d25.world.Memory;
import com.huawei.game.demo.official.d25.world.Node;
import com.huawei.game.demo.official.d25.world.PlayerView;
import com.huawei.game.demo.official.d25.world.World;

/**
 * D25 休整恢复：RESTING/冷却阶段完全等待，恢复 IDLE 后只领取低冲突资源，
 * 否则继续朝宫门/终点推进。
 */
public final class D25RestingRecoverStrategy implements Strategy {
    @Override
    public RoleActionCommand chooseMain(World world, Memory memory) {
        PlayerView me = world.me;
        String cur = me.currentNodeId;

        RoleActionCommand claim = claimHere(world, memory, cur);
        if (claim != null) {
            return claim;
        }
        return SafetyNet.advance(world, me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE);
    }

    private RoleActionCommand claimHere(World world, Memory memory, String cur) {
        Node node = world.node(cur);
        if (node == null) {
            return null;
        }
        String res = node.bestResource(D25RestingRecoverStrategy::value);
        if (res == null || memory.claimAbandoned(cur, res)) {
            return null;
        }
        return RoleActionCommand.claimResource(cur, res);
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
