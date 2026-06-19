package com.huawei.game.demo.official.tier.l2;

import com.huawei.game.demo.official.tier.l2.client.GameClientConfig;
import com.huawei.game.demo.official.tier.l2.client.NettyGameClient;
import java.util.Arrays;

public final class L2ResourceInterceptorClientApplication {
    private L2ResourceInterceptorClientApplication() {
    }

    public static void main(String[] args) throws InterruptedException {
        if (Arrays.asList(args).contains("--smoke")) {
            L2ResourceInterceptorSmokeApp.main(args);
            return;
        }

        GameClientConfig config = L2ResourceInterceptorConfig.fromArgs(args, System.getenv());
        L2ResourceInterceptorAgent agent = new L2ResourceInterceptorAgent(config.playerId(), config.strategyConfig());
        try (NettyGameClient client = new NettyGameClient(config, agent)) {
            client.runUntilClosed();
        }
    }
}
