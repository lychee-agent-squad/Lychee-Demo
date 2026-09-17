package com.huawei.game.demo.official.d21.strategy;

import com.huawei.game.demo.official.d21.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d21.world.Cards;
import com.huawei.game.demo.official.d21.world.Contest;
import com.huawei.game.demo.official.d21.world.Memory;
import com.huawei.game.demo.official.d21.world.Node;
import com.huawei.game.demo.official.d21.world.PlayerView;
import com.huawei.game.demo.official.d21.world.Task;
import com.huawei.game.demo.official.d21.world.World;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * D21 最小反制：重复争抢失败后拉黑对象，立刻切去低冲突对象或主线推进。
 */
public final class D21RepeatStoplossStrategy implements Strategy {
    @Override
    public RoleActionCommand chooseMain(World world, Memory memory) {
        PlayerView me = world.me;
        String cur = me.currentNodeId;

        RoleActionCommand currentTask = claimCurrentTask(world, memory, cur);
        if (currentTask != null) {
            return currentTask;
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
        windowCard(world, memory).ifPresent(out::add);
        return out;
    }

    private RoleActionCommand claimCurrentTask(World world, Memory memory, String cur) {
        for (Task task : world.tasks) {
            if (task.open() && task.at(cur) && task.inTime(world.round)
                    && !memory.abandonedTasks.contains(task.taskId)) {
                return RoleActionCommand.claimTask(task.taskId);
            }
        }
        return null;
    }

    private RoleActionCommand claimHere(World world, Memory memory, String cur) {
        Node node = world.node(cur);
        if (node == null) {
            return null;
        }
        String res = node.bestResource(D21RepeatStoplossStrategy::value);
        if (res == null || memory.claimAbandoned(cur, res)) {
            return null;
        }
        return RoleActionCommand.claimResource(cur, res);
    }

    private Optional<RoleActionCommand> windowCard(World world, Memory memory) {
        for (Contest c : world.contests) {
            if (c.openFor(world.me.playerId, world.round) && !memory.suppressedContests.contains(c.contestId)) {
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
