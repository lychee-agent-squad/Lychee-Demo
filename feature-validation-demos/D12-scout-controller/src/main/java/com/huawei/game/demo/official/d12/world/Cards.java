package com.huawei.game.demo.official.d12.world;

/**
 * 窗口出牌选择（文档 §4.9 真实克制：兵争/献贡各克 2 张最强，验牒/强行各只克 1 张最弱）。
 * useGuardPoint=false 时跳过兵争——给设卡型 demo 把护卫行动点留给设卡。
 */
public final class Cards {
    public static final String ABSTAIN = "ABSTAIN";

    private Cards() {
    }

    public static String best(PlayerView me, boolean useGuardPoint) {
        if (useGuardPoint && me.guardActionPoint > 0) {
            return "BING_ZHENG";
        }
        if (me.freshness >= 80.0D && me.goodFruit > 0) {
            return "XIAN_GONG";
        }
        if (me.has("FAST_HORSE") || me.has("SHORT_HORSE")) {
            return "QIANG_XING";
        }
        if (me.has("PASS_TOKEN") || me.has("OFFICIAL_PERMIT")) {
            return "YAN_DIE";
        }
        return ABSTAIN;
    }
}
