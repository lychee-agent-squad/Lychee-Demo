package com.huawei.game.client.l5;

import com.huawei.game.client.l5.strategy.L5Strategy;

public class L5ClientApplication {
    public static void main(String[] args) throws Exception {
        ClientOptions options = ClientOptions.parse(args);
        new LycheeNettyClient(options, new L5Strategy()).runUntilClosed();
    }
}
