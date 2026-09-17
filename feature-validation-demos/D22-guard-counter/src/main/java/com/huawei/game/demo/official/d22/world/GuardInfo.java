package com.huawei.game.demo.official.d22.world;

import com.alibaba.fastjson.JSONObject;

/** 节点上的设卡信息（自研领域模型）。 */
public final class GuardInfo {
    public final String ownerTeamId;
    public final int defense;
    public final int maxDefense;

    public GuardInfo(String ownerTeamId, int defense, int maxDefense) {
        this.ownerTeamId = ownerTeamId;
        this.defense = defense;
        this.maxDefense = maxDefense;
    }

    /** 是否为有效设卡（防守值 > 0）。 */
    public boolean isActive() {
        return defense > 0;
    }

    /** 相对 myTeamId 是否为敌方有效设卡。 */
    public boolean isEnemyOf(String myTeamId) {
        return isActive() && has(ownerTeamId) && has(myTeamId) && !ownerTeamId.equalsIgnoreCase(myTeamId);
    }

    /** 是否为己方有效设卡。 */
    public boolean isMine(String myTeamId) {
        return isActive() && has(ownerTeamId) && ownerTeamId.equalsIgnoreCase(myTeamId);
    }

    static GuardInfo from(JSONObject guard) {
        if (guard == null) {
            return null;
        }
        return new GuardInfo(guard.getString("ownerTeamId"), guard.getIntValue("defense"),
                guard.getIntValue("maxDefense"));
    }

    private static boolean has(String s) {
        return s != null && !s.isBlank();
    }
}
