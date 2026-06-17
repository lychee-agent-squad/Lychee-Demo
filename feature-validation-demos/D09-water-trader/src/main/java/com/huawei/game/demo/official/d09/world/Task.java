package com.huawei.game.demo.official.d09.world;

import com.alibaba.fastjson.JSONObject;

/** 皇榜任务（自研领域模型）。 */
public final class Task {
    public final String taskId;
    public final String templateId;
    public final String nodeId;
    public final String processType;
    public final boolean active;
    public final boolean completed;
    public final boolean failed;
    public final int expireRound;
    public final int processRound;
    public final int score;
    public final int ownerPlayerId;

    private Task(JSONObject j) {
        this.taskId = j.getString("taskId");
        this.templateId = j.getString("taskTemplateId");
        this.nodeId = j.getString("nodeId");
        this.processType = j.getString("processType");
        this.active = j.getBooleanValue("active");
        this.completed = j.getBooleanValue("completed");
        this.failed = j.getBooleanValue("failed");
        this.expireRound = j.getIntValue("expireRound");
        this.processRound = j.getIntValue("processRound");
        this.score = j.getIntValue("score");
        this.ownerPlayerId = j.getIntValue("ownerPlayerId");
    }

    static Task from(JSONObject j) {
        return j == null ? null : new Task(j);
    }

    public boolean open() {
        return active && !completed && !failed;
    }

    /** 还来得及处理（剩余时间够读条）。 */
    public boolean inTime(int round) {
        return expireRound <= 0 || round + Math.max(1, processRound) <= expireRound;
    }

    public boolean at(String node) {
        return node != null && node.equals(nodeId);
    }
}
