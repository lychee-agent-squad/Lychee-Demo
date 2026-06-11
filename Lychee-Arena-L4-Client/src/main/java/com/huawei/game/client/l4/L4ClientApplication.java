package com.huawei.game.client.l4;

import com.huawei.game.client.l4.strategy.L4Strategy;

public class L4ClientApplication {

    public static void main(String[] args) throws Exception {
        ClientOptions options = ClientOptions.parse(args);
        new LycheeNettyClient(options, new L4Strategy()).runUntilClosed();
    }
}
