package com.huawei.game.demo.official.tier.l2.client;

import com.huawei.game.demo.official.tier.l2.strategy.L2StrategyConfig;

public record GameClientConfig(
        String backendHost,
        int backendPort,
        int playerId,
        String playerName,
        String version,
        L2StrategyConfig strategyConfig) {
}
