package com.huawei.game.client.l4.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class L4StrategyConfig {
    public String gateNodeId = "";
    public String terminalNodeId = "";
    public int rushMinRound = 360;
    public int deliveryClosureRound = 80;
    public int hardDeliveryClosureRound = 500;
    public int minTaskScoreBeforeDeliveryClosure = 90;
    public int targetTaskScoreBeforeDelivery = 135;
    public int latestTaskRound = 430;
    public int strongTaskScoreClosureThreshold = 90;
    public int strongTaskScoreClosureRound = 430;
    public int preferredRouteTaskScoreThreshold = 135;
    public int preferredRouteBucketBonus = 2400;
    public List<String> preferredTaskRouteBuckets = new ArrayList<>(Arrays.asList("WATER"));
    public double iceBoxFreshnessThreshold = 96.0D;
    public double rushProtectFreshnessThreshold = 70.0D;
    public double rushSpeedFreshnessFloor = 62.0D;
    public int guardExtraGoodFruit = 2;
    public int maxTaskDetourHops = 2;
    public int maxObjectiveDetourCost = 620;
    public int objectiveDetourPenalty = 1;
    public int taskScoreWeight = 36;
    public int taskExpireSafetyRounds = 12;
    public int obstacleRoutePenalty = 60;
    public int enemyGuardRoutePenalty = 45;
    public int weatherForecastLookaheadRounds = 120;
    public int heavyRainWaterRoutePenaltyPercent = 95;
    public int mountainFogRoutePenaltyPercent = 25;
    public int minTaskScoreBeforeResourceRace = 60;
    public boolean avoidMandatoryChokepointGuard = true;
    public boolean forcePassMandatoryChokepoint = true;
    public Map<String, Integer> routeTypeCostPercent = defaultRouteTypeCostPercent();
    public Map<String, Integer> resourceValue = defaultResourceValue();
    public List<String> resourcePriority = new ArrayList<>(Arrays.asList(
            "FAST_HORSE", "SHORT_HORSE", "ICE_BOX", "PASS_TOKEN", "OFFICIAL_PERMIT", "INTEL", "BOAT_RIGHT"));
    public List<String> strategicGuardNodes = new ArrayList<>();
    public List<String> squadClearTargets = new ArrayList<>();
    public List<String> squadScoutTargets = new ArrayList<>();
    public List<String> dockProcessTypes = new ArrayList<>(Arrays.asList("BOARD", "WATER_TRANSFER"));
    public List<String> normalProcessTypes = new ArrayList<>(Arrays.asList("TRANSFER", "PASS_TRANSFER", "PALACE_TRANSFER"));
    public List<String> highValueContestTypes = new ArrayList<>(Arrays.asList("GATE", "PASS", "DOCK", "TASK"));
    public Map<String, List<String>> windowCardsByContestType = defaultWindowCards();

    public static L4StrategyConfig defaults() {
        return new L4StrategyConfig();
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
