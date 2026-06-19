package com.huawei.game.demo.official.tier.l4;

import com.huawei.game.demo.official.tier.l4.client.GameClientConfig;
import com.huawei.game.demo.official.tier.l4.client.NettyGameClient;
import java.util.Arrays;

public final class L4ContestControllerClientApplication {
    private L4ContestControllerClientApplication() {
    }

    public static void main(String[] args) throws InterruptedException {
        if (Arrays.asList(args).contains("--smoke")) {
            L4ContestControllerSmokeApp.main(args);
            return;
        }

        GameClientConfig config = L4ContestControllerConfig.fromArgs(args, System.getenv());
        L4ContestControllerAgent agent = new L4ContestControllerAgent(config.playerId(), config.strategyConfig());
        try (NettyGameClient client = new NettyGameClient(config, agent)) {
            client.runUntilClosed();
        }
    }
}
