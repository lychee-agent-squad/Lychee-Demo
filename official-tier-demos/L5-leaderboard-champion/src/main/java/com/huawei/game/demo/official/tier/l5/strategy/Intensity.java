package com.huawei.game.demo.official.tier.l5.strategy;

import java.util.Locale;

public enum Intensity {
    LOW,
    NORMAL,
    HIGH,
    PUNISHER;

    public static Intensity parse(String value) {
        if (value == null || value.isBlank()) {
            return NORMAL;
        }
        return Intensity.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
