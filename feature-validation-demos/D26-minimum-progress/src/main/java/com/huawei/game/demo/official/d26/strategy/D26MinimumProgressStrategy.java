package com.huawei.game.demo.official.d26.strategy;

import com.huawei.game.demo.official.d26.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d26.world.Memory;
import com.huawei.game.demo.official.d26.world.Node;
import com.huawei.game.demo.official.d26.world.PlayerView;
import com.huawei.game.demo.official.d26.world.World;

/**
 * D26 最低推进保底：连续无得分、无移动、无任务进度时放弃冲突对象，
 * 只朝宫门/终点推进。未触发保底时，只做低冲突资源领取。
 */
public final class D26MinimumProgressStrategy implements Strategy {
    private static final int FORCE_PROGRESS_AFTER_TICKS = 3;

    @Override
    public RoleActionCommand chooseMain(World world, Memory memory) {
        PlayerView me = world.me;
        String cur = me.currentNodeId;

        if (memory.noProgressTicks >= FORCE_PROGRESS_AFTER_TICKS) {
            return SafetyNet.advance(world, me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE);
        }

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
        String res = node.bestResource(D26MinimumProgressStrategy::value);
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
