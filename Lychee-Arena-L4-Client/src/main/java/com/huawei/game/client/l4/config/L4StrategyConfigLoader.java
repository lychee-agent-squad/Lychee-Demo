package com.huawei.game.client.l4.config;

import com.alibaba.fastjson.JSON;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class L4StrategyConfigLoader {
    private static final String RESOURCE_NAME = "l4-strategy.json";

    private L4StrategyConfigLoader() {
    }

    public static L4StrategyConfig loadDefault() {
        InputStream input = Thread.currentThread().getContextClassLoader().getResourceAsStream(RESOURCE_NAME);
        if (input == null) {
            return L4StrategyConfig.defaults();
        }
        try {
            String text = readUtf8(input);
            L4StrategyConfig config = JSON.parseObject(text, L4StrategyConfig.class);
            return config == null ? L4StrategyConfig.defaults() : config;
        } catch (Exception ex) {
            return L4StrategyConfig.defaults();
        } finally {
            try {
                input.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static String readUtf8(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = input.read(buffer)) >= 0) {
            output.write(buffer, 0, read);
        }
        return new String(output.toByteArray(), "UTF-8");
    }
}
