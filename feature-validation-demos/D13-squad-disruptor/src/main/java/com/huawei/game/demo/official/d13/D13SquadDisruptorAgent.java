package com.huawei.game.demo.official.d13;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.d13.client.DemoAgent;
import com.huawei.game.demo.official.d13.map.RouteMap;
import com.huawei.game.demo.official.d13.protocol.ProtocolMessages;
import com.huawei.game.demo.official.d13.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d13.strategy.D13SquadDisruptorStrategy;
import com.huawei.game.demo.official.d13.strategy.SafetyNet;
import com.huawei.game.demo.official.d13.strategy.Strategy;
import com.huawei.game.demo.official.d13.world.Memory;
import com.huawei.game.demo.official.d13.world.World;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** D13 客户端（自研架构）：World -> SafetyNet -> 策略 -> action。 */
public final class D13SquadDisruptorAgent implements DemoAgent {
    private static final Logger LOG = LoggerFactory.getLogger(D13SquadDisruptorAgent.class);

    private final int playerId;
    private final Memory memory = new Memory();
    private final Strategy strategy = new D13SquadDisruptorStrategy();
    private RouteMap map = new RouteMap();

    public D13SquadDisruptorAgent(int playerId) {
        this.playerId = playerId;
    }

    @Override
    public void onStart(JSONObject startData) {
        map = RouteMap.fromStart(startData);
        memory.reset();
        LOG.info("D13 收到 start，策略就绪。playerId={}", playerId);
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
            LOG.info("D13 round={}, node={}, verified={}, main={}, target={}", world.round,
                    world.me.currentNodeId, world.me.verified, main.getAction(), main.getTargetNodeId());
        }
        return ProtocolMessages.action(inquireData.getString("matchId"), playerId, world.round, actions);
    }
}
