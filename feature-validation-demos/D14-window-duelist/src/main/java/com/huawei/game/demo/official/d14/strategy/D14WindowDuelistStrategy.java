package com.huawei.game.demo.official.d14.strategy;

import com.huawei.game.demo.official.d14.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d14.world.Cards;
import com.huawei.game.demo.official.d14.world.Contest;
import com.huawei.game.demo.official.d14.world.Memory;
import com.huawei.game.demo.official.d14.world.Node;
import com.huawei.game.demo.official.d14.world.Task;
import com.huawei.game.demo.official.d14.world.World;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * D14 窗口决斗型大脑（自研）：贴脸抢当前节点的争议资源与争议任务，
 * 触发 RESOURCE / TASK 双窗口，被拒后重试最多 3 次把窗口打满并按 §4.9 正确克制争胜。不设卡。
 */
public final class D14WindowDuelistStrategy implements Strategy {
    private static final int MAX_RETRY = 3;

    @Override
    public RoleActionCommand chooseMain(World world, Memory memory) {
        String cur = world.me.currentNodeId;

        Task task = openTaskAt(world, cur);
        if (task != null && retryTask(memory, task.taskId)) {
            return RoleActionCommand.claimTask(task.taskId);
        }
        Node node = world.node(cur);
        if (node != null) {
            String res = node.bestResource(D14WindowDuelistStrategy::value);
            if (res != null && retryResource(memory, cur, res)) {
                return RoleActionCommand.claimResource(cur, res);
            }
        }
        return SafetyNet.advance(world, world.me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE);
    }

    @Override
    public List<RoleActionCommand> extras(World world, Memory memory, RoleActionCommand main) {
        List<RoleActionCommand> out = new ArrayList<>();
        windowCard(world).ifPresent(out::add);
        return out;
    }

    private Task openTaskAt(World world, String cur) {
        for (Task t : world.tasks) {
            if (t.open() && t.inTime(world.round) && t.at(cur)) {
                return t;
            }
        }
        return null;
    }

    /** 资源争夺重试：被拒后最多再争 3 次（让窗口打满），仍不得手才放弃。 */
    private boolean retryResource(Memory memory, String cur, String res) {
        String key = cur + "#" + res;
        if (memory.abandonedClaims.contains(key)) {
            if (memory.bump("retry#" + key) > MAX_RETRY) {
                return false;
            }
            memory.abandonedClaims.remove(key);
        }
        return true;
    }

    private boolean retryTask(Memory memory, String taskId) {
        if (memory.abandonedTasks.contains(taskId)) {
            if (memory.bump("retry#task#" + taskId) > MAX_RETRY) {
                return false;
            }
            memory.abandonedTasks.remove(taskId);
        }
        return true;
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
            case "PASS_TOKEN", "OFFICIAL_PERMIT" -> 50;
            case "BOAT_RIGHT" -> 40;
            case "INTEL" -> 30;
            default -> 0;
        };
    }
}
