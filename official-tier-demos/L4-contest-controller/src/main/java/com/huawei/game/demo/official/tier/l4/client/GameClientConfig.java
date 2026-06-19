package com.huawei.game.demo.official.tier.l4.client;

import com.huawei.game.demo.official.tier.l4.strategy.L4StrategyConfig;

public record GameClientConfig(
        String backendHost,
        int backendPort,
        int playerId,
        String playerName,
        String version,
        L4StrategyConfig strategyConfig) {
}
