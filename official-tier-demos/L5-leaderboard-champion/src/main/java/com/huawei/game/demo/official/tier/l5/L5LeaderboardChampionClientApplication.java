package com.huawei.game.demo.official.tier.l5;

import com.huawei.game.demo.official.tier.l5.client.GameClientConfig;
import com.huawei.game.demo.official.tier.l5.client.NettyGameClient;
import java.util.Arrays;

public final class L5LeaderboardChampionClientApplication {
    private L5LeaderboardChampionClientApplication() {
    }

    public static void main(String[] args) throws InterruptedException {
        if (Arrays.asList(args).contains("--smoke")) {
            L5LeaderboardChampionSmokeApp.main(args);
            return;
        }

        GameClientConfig config = L5LeaderboardChampionConfig.fromArgs(args, System.getenv());
        L5LeaderboardChampionAgent agent = new L5LeaderboardChampionAgent(config.playerId(), config.strategyConfig());
        try (NettyGameClient client = new NettyGameClient(config, agent)) {
            client.runUntilClosed();
        }
    }
}
