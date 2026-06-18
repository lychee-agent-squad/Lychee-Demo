package com.huawei.game.demo.official.d10;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.d10.client.DemoAgent;
import com.huawei.game.demo.official.d10.map.RouteMap;
import com.huawei.game.demo.official.d10.protocol.ProtocolMessages;
import com.huawei.game.demo.official.d10.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d10.strategy.D10GuardBuilderStrategy;
import com.huawei.game.demo.official.d10.strategy.SafetyNet;
import com.huawei.game.demo.official.d10.strategy.Strategy;
import com.huawei.game.demo.official.d10.world.Memory;
import com.huawei.game.demo.official.d10.world.World;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** D10 客户端（自研架构）：World -> SafetyNet -> 策略 -> action。 */
public final class D10GuardBuilderAgent implements DemoAgent {
    private static final Logger LOG = LoggerFactory.getLogger(D10GuardBuilderAgent.class);

    private final int playerId;
    private final Memory memory = new Memory();
    private final Strategy strategy = new D10GuardBuilderStrategy();
    private RouteMap map = new RouteMap();

    public D10GuardBuilderAgent(int playerId) {
        this.playerId = playerId;
    }

    @Override
    public void onStart(JSONObject startData) {
        map = RouteMap.fromStart(startData);
        memory.reset();
        LOG.info("D10 收到 start，策略就绪。playerId={}", playerId);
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
            LOG.info("D10 round={}, node={}, verified={}, main={}, target={}", world.round,
                    world.me.currentNodeId, world.me.verified, main.getAction(), main.getTargetNodeId());
        }
        return ProtocolMessages.action(inquireData.getString("matchId"), playerId, world.round, actions);
    }
}
