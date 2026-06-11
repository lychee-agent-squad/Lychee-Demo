package com.huawei.game.client.l5.config;

import com.alibaba.fastjson.JSON;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class L5StrategyConfigLoader {
    private static final String RESOURCE_NAME = "l5-strategy.json";

    private L5StrategyConfigLoader() {
    }

    public static L5StrategyConfig loadDefault() {
        InputStream input = Thread.currentThread().getContextClassLoader().getResourceAsStream(RESOURCE_NAME);
        if (input == null) {
            return L5StrategyConfig.defaults();
        }
        try {
            String text = readUtf8(input);
            L5StrategyConfig config = JSON.parseObject(text, L5StrategyConfig.class);
            return config == null ? L5StrategyConfig.defaults() : config;
        } catch (Exception ex) {
            return L5StrategyConfig.defaults();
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
