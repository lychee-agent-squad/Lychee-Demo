package com.huawei.game.demo.official.d13.world;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import java.util.HashSet;
import java.util.Set;

/** 天气：归一化成"哪些路线类型当前/预告受罚"（自研领域模型）。 */
public final class Weather {
    public final Set<String> penalizedRouteTypes;

    private Weather(Set<String> penalizedRouteTypes) {
        this.penalizedRouteTypes = penalizedRouteTypes;
    }

    public boolean penalizes(String routeType) {
        return routeType != null && penalizedRouteTypes.contains(routeType);
    }

    public boolean rainOnWater() {
        return penalizedRouteTypes.contains("WATER");
    }

    static Weather from(JSONObject weather) {
        Set<String> penalties = new HashSet<>();
        if (weather != null) {
            scan(weather.getJSONArray("active"), penalties);
            scan(weather.getJSONArray("forecast"), penalties);
        }
        return new Weather(penalties);
    }

    private static void scan(JSONArray events, Set<String> penalties) {
        if (events == null) {
            return;
        }
        for (int i = 0; i < events.size(); i++) {
            JSONObject e = events.getJSONObject(i);
            if (e == null) {
                continue;
            }
            String type = e.getString("type");
            String region = e.getString("region");
            if ("HEAVY_RAIN".equals(type) || "WATER".equals(region)) {
                penalties.add("WATER");
            }
            if ("MOUNTAIN_FOG".equals(type) || "MOUNTAIN".equals(region)) {
                penalties.add("MOUNTAIN");
            }
        }
    }
}
