package com.huawei.game.demo.official.d09;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.d09.client.DemoAgent;
import com.huawei.game.demo.official.d09.map.RouteMap;
import com.huawei.game.demo.official.d09.protocol.ProtocolMessages;
import com.huawei.game.demo.official.d09.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d09.strategy.D09WaterTraderStrategy;
import com.huawei.game.demo.official.d09.strategy.SafetyNet;
import com.huawei.game.demo.official.d09.strategy.Strategy;
import com.huawei.game.demo.official.d09.world.Memory;
import com.huawei.game.demo.official.d09.world.World;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * D09 水路换运型客户端（自研架构，非 L3 套壳）：
 * 薄胶水 —— 解析 World → SafetyNet 兜底 → D09 策略大脑 → action。
 */
public final class D09WaterTraderAgent implements DemoAgent {
    private static final Logger LOG = LoggerFactory.getLogger(D09WaterTraderAgent.class);

    private final int playerId;
    private final Memory memory = new Memory();
    private final Strategy strategy = new D09WaterTraderStrategy();
    private RouteMap map = new RouteMap();

    public D09WaterTraderAgent(int playerId) {
        this.playerId = playerId;
    }

    @Override
    public void onStart(JSONObject startData) {
        map = RouteMap.fromStart(startData);
        memory.reset();
        LOG.info("D09 收到 start，水路换运策略就绪。playerId={}", playerId);
    }

    @Override
    public String onInquire(JSONObject inquireData) {
        map.addEdges(inquireData.getJSONArray("edges"));
        World world = World.parse(inquireData, playerId, map);
        memory.update(world, playerId);

        List<RoleActionCommand> actions = new ArrayList<>();
        if (world.me == null) {
            LOG.warn("D09 未找到己方状态，保守 WAIT。round={}", world.round);
            actions.add(RoleActionCommand.waitAction());
        } else {
            RoleActionCommand main = SafetyNet.mandatory(world, memory)
                    .or(() -> SafetyNet.opportunisticResource(world))
                    .orElseGet(() -> strategy.chooseMain(world, memory));
            actions.add(main);
            actions.addAll(strategy.extras(world, memory, main));
            LOG.info("D09 round={}, node={}, verified={}, fresh={}, main={}, target={}", world.round,
                    world.me.currentNodeId, world.me.verified, world.me.freshness, main.getAction(),
                    main.getTargetNodeId());
        }
        return ProtocolMessages.action(inquireData.getString("matchId"), playerId, world.round, actions);
    }
}
