package com.huawei.game.client.l5;

public class ClientOptions {
    private String host = "127.0.0.1";
    private int port = 30000;
    private int playerId = 1004;
    private String playerName = "blue-l5";
    private String version = "L5";
    private int connectRetryAttempts = 30;
    private long connectRetryDelayMillis = 2000L;

    public static ClientOptions parse(String[] args) {
        ClientOptions options = new ClientOptions();
        for (int i = 0; args != null && i < args.length; i++) {
            String arg = args[i];
            String key;
            String value;
            if (arg.startsWith("--") && arg.contains("=")) {
                int split = arg.indexOf('=');
                key = arg.substring(2, split);
                value = arg.substring(split + 1);
            } else if (arg.startsWith("--") && i + 1 < args.length) {
                key = arg.substring(2);
                value = args[++i];
            } else {
                continue;
            }
            options.apply(key, value);
        }
        return options;
    }

    private void apply(String key, String value) {
        if ("host".equals(key)) {
            host = value;
        } else if ("port".equals(key)) {
            port = Integer.parseInt(value);
        } else if ("playerId".equals(key) || "player-id".equals(key)) {
            playerId = Integer.parseInt(value);
        } else if ("name".equals(key) || "playerName".equals(key)) {
            playerName = value;
        } else if ("version".equals(key)) {
            version = value;
        } else if ("connectRetryAttempts".equals(key) || "connectRetries".equals(key)) {
            connectRetryAttempts = Integer.parseInt(value);
        } else if ("connectRetryDelayMillis".equals(key) || "retryDelayMillis".equals(key)) {
            connectRetryDelayMillis = Long.parseLong(value);
        }
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public int getPlayerId() {
        return playerId;
    }

    public String getPlayerName() {
        return playerName;
    }

    public String getVersion() {
        return version;
    }

    public int getConnectRetryAttempts() {
        return connectRetryAttempts;
    }

    public long getConnectRetryDelayMillis() {
        return connectRetryDelayMillis;
    }
}
