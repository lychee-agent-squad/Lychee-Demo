package com.huawei.game.demo.official.d13.world;

import com.alibaba.fastjson.JSONObject;
import java.util.HashMap;
import java.util.Map;

/** 地图站点（自研领域模型）。 */
public final class Node {
    public final String id;
    public final String name;
    public final String type;
    public final int x;
    public final int y;
    public final String processType;
    public final int processRound;
    public final boolean hasObstacle;
    public final String obstacleType;
    public final GuardInfo guard;
    public final Map<String, Integer> resourceStock;

    private Node(JSONObject j) {
        this.id = j.getString("nodeId");
        this.name = j.getString("name");
        this.type = j.getString("nodeType");
        this.x = j.getIntValue("x");
        this.y = j.getIntValue("y");
        this.processType = j.getString("processType");
        this.processRound = j.getIntValue("processRound");
        this.hasObstacle = j.getBooleanValue("hasObstacle");
        this.obstacleType = j.getString("obstacleType");
        this.guard = GuardInfo.from(j.getJSONObject("guard"));
        this.resourceStock = parseStock(j.getJSONObject("resourceStock"));
    }

    static Node from(JSONObject j) {
        return j == null ? null : new Node(j);
    }

    /** 是否为离站前必须处理的交接站点（VERIFY 走 VERIFY_GATE，不算这里）。 */
    public boolean isProcessStation() {
        return processType != null && !processType.isBlank() && !"VERIFY".equals(processType);
    }

    public boolean hasResource(String type) {
        return resourceStock.getOrDefault(type, 0) > 0;
    }

    /** 库存里价值最高的资源类型（按 score 函数），没有返回 null。 */
    public String bestResource(java.util.function.ToIntFunction<String> value) {
        String best = null;
        int bestVal = 0;
        for (Map.Entry<String, Integer> e : resourceStock.entrySet()) {
            if (e.getValue() <= 0) {
                continue;
            }
            int v = value.applyAsInt(e.getKey());
            if (v > bestVal) {
                bestVal = v;
                best = e.getKey();
            }
        }
        return best;
    }

    private static Map<String, Integer> parseStock(JSONObject stock) {
        Map<String, Integer> out = new HashMap<>();
        if (stock == null) {
            return out;
        }
        for (String k : stock.keySet()) {
            Object v = stock.get(k);
            int count;
            if (v instanceof Number) {
                count = ((Number) v).intValue();
            } else {
                // "***" 等隐藏数量：可见即存在，按 1 计。
                count = (v != null && !"0".equals(String.valueOf(v))) ? 1 : 0;
            }
            if (count > 0) {
                out.put(k, count);
            }
        }
        return out;
    }
}
