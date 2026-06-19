package com.huawei.game.demo.official.tier.l1.client;

import com.huawei.game.demo.official.tier.l1.strategy.L1StrategyConfig;

public record GameClientConfig(
        String backendHost,
        int backendPort,
        int playerId,
        String playerName,
        String version,
        L1StrategyConfig strategyConfig) {
}
