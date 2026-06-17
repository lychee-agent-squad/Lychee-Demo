package com.huawei.game.demo.official.d14.world;

import com.alibaba.fastjson.JSONObject;

/** 争夺窗口（自研领域模型）。 */
public final class Contest {
    public final String contestId;
    public final String objectKey;
    public final String type;
    public final int redPlayerId;
    public final int bluePlayerId;
    public final boolean resolved;
    public final int deadlineRound;

    private Contest(JSONObject j) {
        this.contestId = j.getString("contestId");
        this.objectKey = j.getString("objectKey");
        this.type = j.getString("type");
        this.redPlayerId = j.getIntValue("redPlayerId");
        this.bluePlayerId = j.getIntValue("bluePlayerId");
        this.resolved = j.getBooleanValue("resolved");
        this.deadlineRound = j.getIntValue("deadlineRound");
    }

    static Contest from(JSONObject j) {
        return j == null ? null : new Contest(j);
    }

    public boolean involves(int playerId) {
        return redPlayerId == playerId || bluePlayerId == playerId;
    }

    /** 本拍还可出牌（未结算、未过截止）。 */
    public boolean openFor(int playerId, int round) {
        return !resolved && involves(playerId) && (deadlineRound <= 0 || round <= deadlineRound + 1);
    }
}
