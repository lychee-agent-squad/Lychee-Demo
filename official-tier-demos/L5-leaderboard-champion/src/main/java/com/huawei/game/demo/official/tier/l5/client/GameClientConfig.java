package com.huawei.game.demo.official.tier.l5.client;

import com.huawei.game.demo.official.tier.l5.strategy.L5StrategyConfig;

public record GameClientConfig(
        String backendHost,
        int backendPort,
        int playerId,
        String playerName,
        String version,
        L5StrategyConfig strategyConfig) {
}
