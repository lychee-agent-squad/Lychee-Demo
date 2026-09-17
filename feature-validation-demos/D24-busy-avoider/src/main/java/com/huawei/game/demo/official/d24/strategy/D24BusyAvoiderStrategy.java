package com.huawei.game.demo.official.d24.strategy;

import com.huawei.game.demo.official.d24.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d24.world.Memory;
import com.huawei.game.demo.official.d24.world.Node;
import com.huawei.game.demo.official.d24.world.PlayerView;
import com.huawei.game.demo.official.d24.world.Task;
import com.huawei.game.demo.official.d24.world.World;
import java.util.Optional;

/**
 * D24 最小反制：对象 busy 后不刷同一对象，改选其他任务/资源或短等待。
 */
public final class D24BusyAvoiderStrategy implements Strategy {
    @Override
    public RoleActionCommand chooseMain(World world, Memory memory) {
        PlayerView me = world.me;
        String cur = me.currentNodeId;

        RoleActionCommand localTask = claimCurrentTask(world, memory, cur);
        if (localTask != null) {
            return localTask;
        }

        Optional<RoleActionCommand> otherTask = moveTowardOtherTask(world, memory);
        if (otherTask.isPresent()) {
            return otherTask.orElseThrow();
        }

        RoleActionCommand localResource = claimHere(world, memory, cur);
        if (localResource != null) {
            return localResource;
        }
        return SafetyNet.advance(world, me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE);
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

    private Optional<RoleActionCommand> moveTowardOtherTask(World world, Memory memory) {
        Task best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (Task task : world.tasks) {
            if (!task.open() || !task.inTime(world.round) || memory.abandonedTasks.contains(task.taskId)
                    || task.at(world.me.currentNodeId)) {
                continue;
            }
            java.util.OptionalInt distance = world.map.distance(world.me.currentNodeId, task.nodeId,
                    world.weather.penalizedRouteTypes);
            if (distance.isPresent() && distance.getAsInt() < bestDistance) {
                best = task;
                bestDistance = distance.getAsInt();
            }
        }
        if (best == null) {
            return Optional.empty();
        }
        return world.map.nextHop(world.me.currentNodeId, best.nodeId, world.weather.penalizedRouteTypes)
                .map(RoleActionCommand::moveTo);
    }

    private RoleActionCommand claimHere(World world, Memory memory, String cur) {
        Node node = world.node(cur);
        if (node == null) {
            return null;
        }
        String res = node.bestResource(D24BusyAvoiderStrategy::value);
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
