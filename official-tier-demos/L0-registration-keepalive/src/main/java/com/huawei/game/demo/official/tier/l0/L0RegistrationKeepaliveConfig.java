package com.huawei.game.demo.official.tier.l0;

public record L0RegistrationKeepaliveConfig(
        String host,
        int port,
        int playerId,
        String playerName,
        String version) {
    public static L0RegistrationKeepaliveConfig defaults() {
        return new L0RegistrationKeepaliveConfig("127.0.0.1", 30000, 1000, "OfficialL0", "1.0");
    }

    public static L0RegistrationKeepaliveConfig parse(String[] args) {
        L0RegistrationKeepaliveConfig config = defaults();
        String host = config.host();
        int port = config.port();
        int playerId = config.playerId();
        String playerName = config.playerName();
        String version = config.version();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "--host" -> host = requireValue(args, ++i, arg);
                case "--port" -> port = Integer.parseInt(requireValue(args, ++i, arg));
                case "--player-id" -> playerId = Integer.parseInt(requireValue(args, ++i, arg));
                case "--player-name" -> playerName = requireValue(args, ++i, arg);
                case "--version" -> version = requireValue(args, ++i, arg);
                case "--help" -> {
                    printUsage();
                    System.exit(0);
                }
                default -> throw new IllegalArgumentException("unknown argument: " + arg);
            }
        }
        return new L0RegistrationKeepaliveConfig(host, port, playerId, playerName, version);
    }

    private static String requireValue(String[] args, int index, String option) {
        if (index >= args.length) {
            throw new IllegalArgumentException("missing value for " + option);
        }
        return args[index];
    }

    private static void printUsage() {
        System.out.println("Usage: java -jar target/l0-registration-keepalive-1.0.0-SNAPSHOT.jar "
                + "[--host HOST] [--port PORT] [--player-id ID] [--player-name NAME] [--version VERSION]");
    }
}
