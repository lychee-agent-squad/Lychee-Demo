package com.huawei.game.demo.official.tier.l1;

import com.huawei.game.demo.official.tier.l1.client.GameClientConfig;
import com.huawei.game.demo.official.tier.l1.client.NettyGameClient;
import java.util.Arrays;

public final class L1StarterBlockerClientApplication {
    private L1StarterBlockerClientApplication() {
    }

    public static void main(String[] args) throws InterruptedException {
        if (Arrays.asList(args).contains("--smoke")) {
            L1StarterBlockerSmokeApp.main(args);
            return;
        }

        GameClientConfig config = L1StarterBlockerConfig.fromArgs(args, System.getenv());
        L1StarterBlockerAgent agent = new L1StarterBlockerAgent(config.playerId(), config.strategyConfig());
        try (NettyGameClient client = new NettyGameClient(config, agent)) {
            client.runUntilClosed();
        }
    }
}
