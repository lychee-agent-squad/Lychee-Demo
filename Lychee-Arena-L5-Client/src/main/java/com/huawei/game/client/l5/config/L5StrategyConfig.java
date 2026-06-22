package com.huawei.game.client.l5.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class L5StrategyConfig {
    public String gateNodeId = "S14";
    public String terminalNodeId = "S15";
    public int rushMinRound = 360;
    public int deliveryClosureRound = 80;
    public int hardDeliveryClosureRound = 340;
    public int minTaskScoreBeforeDeliveryClosure = 90;
    public int targetTaskScoreBeforeDelivery = 120;
    public int latestTaskRound = 320;
    public int strongTaskScoreClosureThreshold = 60;
    public int strongTaskScoreClosureRound = 220;
    public int preferredRouteTaskScoreThreshold = 25;
    public int preferredRouteBucketBonus = 1100;
    public List<String> preferredTaskRouteBuckets = new ArrayList<>(Arrays.asList("ROAD", "WATER", "MOUNTAIN"));
    public double iceBoxFreshnessThreshold = 96.0D;
    public double rushProtectFreshnessThreshold = 70.0D;
    public double rushSpeedFreshnessFloor = 62.0D;
    public int guardExtraGoodFruit = 2;
    public int maxTaskDetourHops = 2;
    public int maxObjectiveDetourCost = 140;
    public int objectiveDetourPenalty = 2;
    public int taskScoreWeight = 28;
    public int taskExpireSafetyRounds = 5;
    public int obstacleRoutePenalty = 60;
    public int enemyGuardRoutePenalty = 45;
    public Map<String, Integer> routeTypeCostPercent = defaultRouteTypeCostPercent();
    public Map<String, Integer> resourceValue = defaultResourceValue();
    public List<String> resourcePriority = new ArrayList<>(Arrays.asList(
            "FAST_HORSE", "SHORT_HORSE", "ICE_BOX", "PASS_TOKEN", "OFFICIAL_PERMIT", "INTEL", "BOAT_RIGHT"));
    public List<String> strategicGuardNodes = new ArrayList<>(Arrays.asList("S03", "S10", "S11", "S13"));
    public List<String> squadClearTargets = new ArrayList<>(Arrays.asList("S11", "S08", "S13", "S06"));
    public List<String> squadScoutTargets = new ArrayList<>(Arrays.asList("S10", "S11", "S13", "S14"));
    public List<String> dockProcessTypes = new ArrayList<>(Arrays.asList("BOARD", "WATER_TRANSFER"));
    public List<String> normalProcessTypes = new ArrayList<>(Arrays.asList("TRANSFER", "PASS_TRANSFER", "PALACE_TRANSFER"));
    public List<String> highValueContestTypes = new ArrayList<>(Arrays.asList("GATE", "PASS", "DOCK", "TASK"));
    public Map<String, List<String>> windowCardsByContestType = defaultWindowCards();

    public static L5StrategyConfig defaults() {
        return new L5StrategyConfig();
    }

    public List<String> cardsFor(String contestType) {
        List<String> cards = windowCardsByContestType.get(contestType);
        if (cards != null && !cards.isEmpty()) {
            return cards;
        }
        cards = windowCardsByContestType.get("DEFAULT");
        return cards == null || cards.isEmpty()
                ? Arrays.asList("BING_ZHENG", "YAN_DIE", "XIAN_GONG", "QIANG_XING")
                : cards;
    }

    private static Map<String, List<String>> defaultWindowCards() {
        Map<String, List<String>> cards = new LinkedHashMap<>();
        cards.put("RESOURCE", Arrays.asList("YAN_DIE", "BING_ZHENG", "XIAN_GONG", "QIANG_XING"));
        cards.put("TASK", Arrays.asList("BING_ZHENG", "YAN_DIE", "XIAN_GONG", "QIANG_XING"));
        cards.put("GATE", Arrays.asList("BING_ZHENG", "YAN_DIE", "XIAN_GONG", "QIANG_XING"));
        cards.put("DOCK", Arrays.asList("BING_ZHENG", "QIANG_XING", "YAN_DIE", "XIAN_GONG"));
        cards.put("PASS", Arrays.asList("BING_ZHENG", "YAN_DIE", "XIAN_GONG", "QIANG_XING"));
        cards.put("OBSTACLE", Arrays.asList("BING_ZHENG", "XIAN_GONG", "YAN_DIE", "QIANG_XING"));
        cards.put("DEFAULT", Arrays.asList("BING_ZHENG", "YAN_DIE", "XIAN_GONG", "QIANG_XING"));
        return cards;
    }

    private static Map<String, Integer> defaultRouteTypeCostPercent() {
        Map<String, Integer> costs = new LinkedHashMap<>();
        costs.put("ROAD", 138);
        costs.put("BRANCH", 155);
        costs.put("WATER", 125);
        costs.put("MOUNTAIN", 178);
        return costs;
    }

    private static Map<String, Integer> defaultResourceValue() {
        Map<String, Integer> values = new LinkedHashMap<>();
        values.put("FAST_HORSE", 120);
        values.put("ICE_BOX", 55);
        values.put("SHORT_HORSE", 90);
        values.put("PASS_TOKEN", 48);
        values.put("OFFICIAL_PERMIT", 42);
        values.put("BOAT_RIGHT", 34);
        values.put("INTEL", 20);
        return values;
    }
}
