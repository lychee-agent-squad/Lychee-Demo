package com.huawei.game.demo.official.d08;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.d08.client.DemoAgent;
import com.huawei.game.demo.official.d08.map.RouteMap;
import com.huawei.game.demo.official.d08.protocol.ProtocolMessages;
import com.huawei.game.demo.official.d08.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d08.strategy.D08ObstacleEngineerStrategy;
import com.huawei.game.demo.official.d08.strategy.SafetyNet;
import com.huawei.game.demo.official.d08.strategy.Strategy;
import com.huawei.game.demo.official.d08.world.Memory;
import com.huawei.game.demo.official.d08.world.World;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** D08 客户端（自研架构）：World -> SafetyNet -> 策略 -> action。 */
public final class D08ObstacleEngineerAgent implements DemoAgent {
    private static final Logger LOG = LoggerFactory.getLogger(D08ObstacleEngineerAgent.class);

    private final int playerId;
    private final Memory memory = new Memory();
    private final Strategy strategy = new D08ObstacleEngineerStrategy();
    private RouteMap map = new RouteMap();

    public D08ObstacleEngineerAgent(int playerId) {
        this.playerId = playerId;
    }

    @Override
    public void onStart(JSONObject startData) {
        map = RouteMap.fromStart(startData);
        memory.reset();
        LOG.info("D08 收到 start，策略就绪。playerId={}", playerId);
    }

    @Override
    public String onInquire(JSONObject inquireData) {
        map.addEdges(inquireData.getJSONArray("edges"));
        World world = World.parse(inquireData, playerId, map);
        memory.update(world, playerId);

        List<RoleActionCommand> actions = new ArrayList<>();
        if (world.me == null) {
            actions.add(RoleActionCommand.waitAction());
        } else {
            RoleActionCommand main = SafetyNet.mandatory(world, memory)
                    .or(() -> SafetyNet.opportunisticResource(world))
                    .orElseGet(() -> strategy.chooseMain(world, memory));
            actions.add(main);
            actions.addAll(strategy.extras(world, memory, main));
            LOG.info("D08 round={}, node={}, verified={}, main={}, target={}", world.round,
                    world.me.currentNodeId, world.me.verified, main.getAction(), main.getTargetNodeId());
        }
        return ProtocolMessages.action(inquireData.getString("matchId"), playerId, world.round, actions);
    }
}
