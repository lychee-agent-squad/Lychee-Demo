package com.huawei.game.demo.official.allpurpose.map;

import static com.huawei.game.demo.official.allpurpose.support.JsonSupport.hasText;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.allpurpose.strategy.AllPurposeStrategyTables;
import com.huawei.game.demo.official.allpurpose.strategy.OpponentProfile;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class WeatherRouteContext {
    private static final List<String> ROUTE_BIAS_TYPES = List.of(
            "ROAD", "OFFICIAL_ROAD", "PALACE_ROAD", "WATER", "MOUNTAIN", "BRANCH");

    private final JSONObject weather;
    private final AllPurposeStrategyTables strategyTables;
    private final OpponentProfile opponentProfile;

    private WeatherRouteContext(JSONObject weather, AllPurposeStrategyTables strategyTables,
                                OpponentProfile opponentProfile) {
        this.weather = weather;
        this.strategyTables = strategyTables;
        this.opponentProfile = opponentProfile;
    }

    public static WeatherRouteContext from(JSONObject weather, AllPurposeStrategyTables strategyTables,
                                           OpponentProfile opponentProfile) {
        return new WeatherRouteContext(weather, strategyTables, opponentProfile);
    }

    public Set<String> penalizedRouteTypes() {
        Set<String> penalties = new HashSet<>();
        addWeatherPenalties(activeWeather(), penalties);
        addWeatherPenalties(forecastWeather(), penalties);
        return penalties;
    }

    public Map<String, Integer> routeBiases() {
        boolean heavyRain = hasWeatherSignal("HEAVY_RAIN", "");
        boolean waterWeather = heavyRain || hasWeatherSignal("", "WATER");
        boolean mountainWeather = hasWeatherSignal("MOUNTAIN_FOG", "") || hasWeatherSignal("", "MOUNTAIN");
        Map<String, Integer> biases = new HashMap<>();
        for (String routeType : ROUTE_BIAS_TYPES) {
            String canonicalType = canonicalRouteBiasType(routeType);
            String weatherType = routeBiasWeatherType(canonicalType, heavyRain, waterWeather, mountainWeather);
            int bias = strategyTables.routeBiasFor(opponentProfile, canonicalType, weatherType);
            if (bias != 0) {
                biases.put(routeType, bias);
            }
        }
        return biases;
    }

    private JSONArray activeWeather() {
        return weather == null ? null : weather.getJSONArray("active");
    }

    private JSONArray forecastWeather() {
        return weather == null ? null : weather.getJSONArray("forecast");
    }

    private String canonicalRouteBiasType(String routeType) {
        if ("OFFICIAL_ROAD".equals(routeType) || "PALACE_ROAD".equals(routeType)) {
            return "ROAD";
        }
        return routeType;
    }

    private String routeBiasWeatherType(String routeType, boolean heavyRain, boolean waterWeather,
                                        boolean mountainWeather) {
        if ("WATER".equals(routeType) && waterWeather) {
            return "HEAVY_RAIN";
        }
        if ("MOUNTAIN".equals(routeType) && mountainWeather) {
            return "MOUNTAIN_FOG";
        }
        if ("ROAD".equals(routeType) && heavyRain) {
            return "HEAVY_RAIN";
        }
        return "CLEAR";
    }

    private boolean hasWeatherSignal(String expectedType, String expectedRegion) {
        return hasWeatherSignal(activeWeather(), expectedType, expectedRegion)
                || hasWeatherSignal(forecastWeather(), expectedType, expectedRegion);
    }

    private boolean hasWeatherSignal(JSONArray weatherEvents, String expectedType, String expectedRegion) {
        if (weatherEvents == null) {
            return false;
        }
        for (int i = 0; i < weatherEvents.size(); i++) {
            JSONObject weatherEvent = weatherEvents.getJSONObject(i);
            if (weatherEvent == null) {
                continue;
            }
            boolean typeMatched = !hasText(expectedType) || expectedType.equals(weatherEvent.getString("type"));
            boolean regionMatched = !hasText(expectedRegion) || expectedRegion.equals(weatherEvent.getString("region"));
            if (typeMatched && regionMatched) {
                return true;
            }
        }
        return false;
    }

    private void addWeatherPenalties(JSONArray weatherEvents, Set<String> penalties) {
        if (weatherEvents == null) {
            return;
        }
        for (int i = 0; i < weatherEvents.size(); i++) {
            JSONObject weatherEvent = weatherEvents.getJSONObject(i);
            if (weatherEvent == null) {
                continue;
            }
            String type = weatherEvent.getString("type");
            String region = weatherEvent.getString("region");
            if ("HEAVY_RAIN".equals(type) || "WATER".equals(region)) {
                penalties.add("WATER");
            }
            if ("MOUNTAIN_FOG".equals(type) || "MOUNTAIN".equals(region)) {
                penalties.add("MOUNTAIN");
            }
        }
    }
}
