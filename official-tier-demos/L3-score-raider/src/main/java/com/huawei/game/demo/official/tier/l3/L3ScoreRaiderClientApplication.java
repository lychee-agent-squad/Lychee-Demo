package com.huawei.game.demo.official.tier.l3;

import com.huawei.game.demo.official.tier.l3.client.GameClientConfig;
import com.huawei.game.demo.official.tier.l3.client.NettyGameClient;
import java.util.Arrays;

public final class L3ScoreRaiderClientApplication {
    private L3ScoreRaiderClientApplication() {
    }

    public static void main(String[] args) throws InterruptedException {
        if (Arrays.asList(args).contains("--smoke")) {
            L3ScoreRaiderSmokeApp.main(args);
            return;
        }

        GameClientConfig config = L3ScoreRaiderConfig.fromArgs(args, System.getenv());
        L3ScoreRaiderAgent agent = new L3ScoreRaiderAgent(config.playerId(), config.strategyConfig());
        try (NettyGameClient client = new NettyGameClient(config, agent)) {
            client.runUntilClosed();
        }
    }
}
