package com.huawei.game.demo.official.d23.strategy;

import com.huawei.game.demo.official.d23.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d23.world.Memory;
import com.huawei.game.demo.official.d23.world.Node;
import com.huawei.game.demo.official.d23.world.PlayerView;
import com.huawei.game.demo.official.d23.world.World;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/**
 * D23 最小反制：障碍按 CLEAR -> SQUAD_CLEAR -> FORCED_PASS -> 绕路升级。
 */
public final class D23ObstacleCounterStrategy implements Strategy {
    @Override
    public RoleActionCommand chooseMain(World world, Memory memory) {
        PlayerView me = world.me;
        Optional<Node> obstacle = nextObstacle(world);
        if (obstacle.isPresent()) {
            return counterObstacle(world, memory, obstacle.orElseThrow());
        }
        return SafetyNet.advance(world, me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE);
    }

    @Override
    public List<RoleActionCommand> extras(World world, Memory memory, RoleActionCommand main) {
        List<RoleActionCommand> out = new ArrayList<>();
        Optional<Node> obstacle = nextObstacle(world);
        if (obstacle.isPresent()) {
            Node node = obstacle.orElseThrow();
            if (world.me.squadAvailable > 0 && memory.failed("CLEAR", node.id)
                    && !memory.failed("SQUAD_CLEAR", node.id)) {
                out.add(RoleActionCommand.squadClear(node.id));
            }
        }
        return out;
    }

    private RoleActionCommand counterObstacle(World world, Memory memory, Node obstacle) {
        if (memory.resourceShortageObstacles.contains(obstacle.id)) {
            Optional<RoleActionCommand> resourceMove = moveTowardUsefulResource(world);
            if (resourceMove.isPresent()) {
                return resourceMove.orElseThrow();
            }
        }
        if (!memory.failed("CLEAR", obstacle.id)) {
            return RoleActionCommand.clearObstacle(obstacle.id);
        }
        if (world.me.squadAvailable > 0 && !memory.failed("SQUAD_CLEAR", obstacle.id)) {
            return RoleActionCommand.waitAction();
        }
        if (!memory.failed("FORCED_PASS", obstacle.id)) {
            return RoleActionCommand.forcedPass(obstacle.id);
        }
        return routeAround(world, obstacle.id).orElseGet(() -> RoleActionCommand.waitAction());
    }

    private Optional<Node> nextObstacle(World world) {
        String target = world.me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE;
        Optional<String> hop = world.map.nextHop(world.me.currentNodeId, target, world.weather.penalizedRouteTypes);
        if (hop.isEmpty()) {
            return Optional.empty();
        }
        Node node = world.node(hop.orElseThrow());
        return node != null && node.hasObstacle ? Optional.of(node) : Optional.empty();
    }

    private Optional<RoleActionCommand> moveTowardUsefulResource(World world) {
        String bestNodeId = null;
        int bestDistance = Integer.MAX_VALUE;
        for (Node node : world.nodes.values()) {
            if (node.id.equals(world.me.currentNodeId) || node.bestResource(D23ObstacleCounterStrategy::value) == null) {
                continue;
            }
            Optional<String> hop = world.map.nextHop(world.me.currentNodeId, node.id, world.weather.penalizedRouteTypes);
            java.util.OptionalInt distance = world.map.distance(world.me.currentNodeId, node.id,
                    world.weather.penalizedRouteTypes);
            if (hop.isPresent() && distance.isPresent() && distance.getAsInt() < bestDistance) {
                bestNodeId = node.id;
                bestDistance = distance.getAsInt();
            }
        }
        if (bestNodeId == null) {
            return Optional.empty();
        }
        return world.map.nextHop(world.me.currentNodeId, bestNodeId, world.weather.penalizedRouteTypes)
                .map(RoleActionCommand::moveTo);
    }

    private Optional<RoleActionCommand> routeAround(World world, String obstacleNodeId) {
        HashSet<String> avoided = new HashSet<>();
        avoided.add(obstacleNodeId);
        String target = world.me.verified ? SafetyNet.TERMINAL : SafetyNet.GATE;
        return world.map.nextHopAvoiding(world.me.currentNodeId, target, world.weather.penalizedRouteTypes, avoided)
                .map(RoleActionCommand::moveTo);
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
