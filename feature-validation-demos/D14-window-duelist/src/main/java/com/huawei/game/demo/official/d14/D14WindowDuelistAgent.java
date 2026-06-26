package com.huawei.game.demo.official.d14;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.d14.client.DemoAgent;
import com.huawei.game.demo.official.d14.map.RouteMap;
import com.huawei.game.demo.official.d14.protocol.ProtocolMessages;
import com.huawei.game.demo.official.d14.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d14.strategy.D14WindowDuelistStrategy;
import com.huawei.game.demo.official.d14.strategy.SafetyNet;
import com.huawei.game.demo.official.d14.strategy.Strategy;
import com.huawei.game.demo.official.d14.world.Memory;
import com.huawei.game.demo.official.d14.world.World;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** D14 客户端（自研架构）：World -> SafetyNet -> 策略 -> action。 */
public final class D14WindowDuelistAgent implements DemoAgent {
    private static final Logger LOG = LoggerFactory.getLogger(D14WindowDuelistAgent.class);

    private final int playerId;
    private final Memory memory = new Memory();
    private final Strategy strategy = new D14WindowDuelistStrategy();
    private RouteMap map = new RouteMap();

    public D14WindowDuelistAgent(int playerId) {
        this.playerId = playerId;
    }

    @Override
    public void onStart(JSONObject startData) {
        map = RouteMap.fromStart(startData);
        memory.reset();
        LOG.info("D14 收到 start，策略就绪。playerId={}", playerId);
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
            LOG.info("D14 round={}, node={}, verified={}, main={}, target={}", world.round,
                    world.me.currentNodeId, world.me.verified, main.getAction(), main.getTargetNodeId());
        }
        return ProtocolMessages.action(inquireData.getString("matchId"), playerId, world.round, actions);
    }
}
