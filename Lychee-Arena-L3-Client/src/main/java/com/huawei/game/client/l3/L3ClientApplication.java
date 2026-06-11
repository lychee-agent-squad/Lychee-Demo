package com.huawei.game.client.l3;

import com.huawei.game.client.l3.strategy.L3Strategy;

public class L3ClientApplication {
    public static void main(String[] args) throws Exception {
        ClientOptions options = ClientOptions.parse(args);
        new LycheeNettyClient(options, new L3Strategy()).runUntilClosed();
    }
}
