package com.huawei.game.demo.official.tier.l3.client;

import com.huawei.game.demo.official.tier.l3.strategy.L3StrategyConfig;

public record GameClientConfig(
        String backendHost,
        int backendPort,
        int playerId,
        String playerName,
        String version,
        L3StrategyConfig strategyConfig) {
}
