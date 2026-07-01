package com.huawei.game.demo.official.tier.l0;

public interface GameConnection extends AutoCloseable {
    String read();

    void write(String json);

    @Override
    default void close() {
    }
}
