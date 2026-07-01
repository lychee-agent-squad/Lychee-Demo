package com.huawei.game.demo.official.tier.l0;

public final class L0RegistrationKeepaliveClientApplication {
    private L0RegistrationKeepaliveClientApplication() {
    }

    public static void main(String[] args) throws Exception {
        L0RegistrationKeepaliveConfig config = L0RegistrationKeepaliveConfig.parse(args);
        System.out.printf("[L0] connect %s:%d playerId=%d%n",
                config.host(), config.port(), config.playerId());
        try (SocketGameConnection connection = SocketGameConnection.connect(config.host(), config.port())) {
            new L0RegistrationKeepaliveAgent(config, connection).run();
        }
    }
}
