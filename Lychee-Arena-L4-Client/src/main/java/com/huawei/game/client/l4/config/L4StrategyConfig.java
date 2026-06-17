package com.huawei.game.client.l4.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class L4StrategyConfig {
    public String gateNodeId = "S14";
    public String terminalNodeId = "S15";
    public int rushMinRound = 390;
    public int deliveryClosureRound = 360;
    public int minTaskScoreBeforeDeliveryClosure = 50;
    public List<String> preferredDeliveryRoute = new ArrayList<>(Arrays.asList(
            "S01", "S02", "S03", "S07", "S09", "S10", "S11", "S12", "S13", "S14", "S15"));
    public double iceBoxFreshnessThreshold = 82.0D;
    public double rushProtectFreshnessThreshold = 76.0D;
    public double rushSpeedFreshnessFloor = 78.0D;
    public int guardExtraGoodFruit = 2;
    public int maxTaskDetourHops = 3;
    public List<String> resourcePriority = new ArrayList<>(Arrays.asList(
            "FAST_HORSE", "ICE_BOX", "SHORT_HORSE", "PASS_TOKEN", "OFFICIAL_PERMIT", "INTEL", "BOAT_RIGHT"));
    public List<String> strategicGuardNodes = new ArrayList<>(Arrays.asList("S03", "S10", "S11", "S13"));
    public List<String> squadClearTargets = new ArrayList<>(Arrays.asList("S06", "S08"));
    public List<String> squadScoutTargets = new ArrayList<>(Arrays.asList("S10", "S11", "S14"));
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
}
