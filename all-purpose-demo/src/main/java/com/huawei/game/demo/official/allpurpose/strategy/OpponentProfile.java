package com.huawei.game.demo.official.allpurpose.strategy;

import com.alibaba.fastjson.JSONObject;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public enum OpponentProfile {
    PASSIVE_FINISHER,
    RESOURCE_ROUTE,
    TASK_RACER,
    WATER_TASK_RACER,
    COMBAT_CONTROLLER,
    ADVANCED_FULL_RULES,
    CHAMPION,
    UNKNOWN;

    public static OpponentProfile classify(JSONObject player) {
        return classify(player, (name, defaultValue) -> defaultValue, defaultNameHints());
    }

    public static OpponentProfile classify(JSONObject player, Thresholds thresholds) {
        return classify(player, thresholds, defaultNameHints());
    }

    public static OpponentProfile classify(JSONObject player, Thresholds thresholds,
                                           Map<OpponentProfile, List<String>> nameHints) {
        if (player == null) {
            return UNKNOWN;
        }
        Thresholds profileThresholds = thresholds == null ? (name, defaultValue) -> defaultValue : thresholds;
        Map<OpponentProfile, List<String>> profileNameHints = nameHints == null ? defaultNameHints() : nameHints;
        String label = firstText(player, "name", "playerName", "version").toLowerCase(Locale.ROOT);
        if (player.getIntValue("rushTacticUsedCount") >= profileThresholds.value("opponentRushTacticUsedCount", 1)) {
            return CHAMPION;
        }
        if (matchesHint(label, profileNameHints, ADVANCED_FULL_RULES)) {
            return ADVANCED_FULL_RULES;
        }
        if (matchesHint(label, profileNameHints, CHAMPION)) {
            return CHAMPION;
        }
        if (isWeakPassiveNameTaskSignal(player, profileThresholds, label, profileNameHints)) {
            return PASSIVE_FINISHER;
        }
        if (isAdvancedFullRulesBehavior(player, profileThresholds)) {
            return ADVANCED_FULL_RULES;
        }
        if (isWaterTaskRacerBehavior(player, profileThresholds)) {
            return WATER_TASK_RACER;
        }
        if (player.getIntValue("taskScore") >= profileThresholds.value("opponentTaskRacerTaskScore", 30)
                || matchesHint(label, profileNameHints, TASK_RACER)) {
            return TASK_RACER;
        }
        if (player.getIntValue("guardActionPoint") >= profileThresholds.value("opponentCombatGuardPoint", 3)) {
            return COMBAT_CONTROLLER;
        }
        if (player.getIntValue("squadInFlight") > 0
                || usedSquadCount(player, profileThresholds) >= profileThresholds.value("opponentSquadUsedCount", 1)) {
            return COMBAT_CONTROLLER;
        }
        if (visibleResourceCount(player) >= profileThresholds.value("opponentResourceInventoryCount", 1)) {
            return RESOURCE_ROUTE;
        }
        if (isPassiveFinisherBehavior(player, profileThresholds)) {
            return PASSIVE_FINISHER;
        }
        if (matchesHint(label, profileNameHints, COMBAT_CONTROLLER)) {
            return COMBAT_CONTROLLER;
        }
        if (matchesHint(label, profileNameHints, RESOURCE_ROUTE)) {
            return RESOURCE_ROUTE;
        }
        if (matchesHint(label, profileNameHints, PASSIVE_FINISHER)) {
            return PASSIVE_FINISHER;
        }
        return UNKNOWN;
    }

    public static Map<OpponentProfile, List<String>> defaultNameHints() {
        return Map.of(
                PASSIVE_FINISHER, List.of("finish", "starter", "passive", "baseline"),
                RESOURCE_ROUTE, List.of("resource", "route"),
                TASK_RACER, List.of("score", "task", "raider"),
                WATER_TASK_RACER, List.of(),
                COMBAT_CONTROLLER, List.of("guard", "contest", "blocker", "controller"),
                ADVANCED_FULL_RULES, List.of("full-rules", "advanced", "grandmaster", "leaderboard"),
                CHAMPION, List.of("champion", "全能", "winrate", "all-purpose"));
    }

    private static boolean isWeakPassiveNameTaskSignal(JSONObject player, Thresholds thresholds, String label,
                                                       Map<OpponentProfile, List<String>> nameHints) {
        return matchesHint(label, nameHints, PASSIVE_FINISHER)
                && player.getIntValue("taskScore") < thresholds.value("opponentPassiveNameTaskRacerTaskScore", 35)
                && player.getIntValue("guardActionPoint") < thresholds.value("opponentCombatGuardPoint", 3)
                && visibleResourceCount(player) < thresholds.value("opponentResourceInventoryCount", 1)
                && usedSquadCount(player, thresholds) < thresholds.value("opponentSquadUsedCount", 1);
    }

    private static boolean isAdvancedFullRulesBehavior(JSONObject player, Thresholds thresholds) {
        boolean taskAndGuardPressure = player.getIntValue("taskScore")
                >= thresholds.value("opponentAdvancedTaskScore", 60)
                && player.getIntValue("guardActionPoint")
                >= thresholds.value("opponentAdvancedGuardPoint", 3);
        boolean hasResourceOrSquadSignal = visibleResourceCount(player)
                >= thresholds.value("opponentResourceInventoryCount", 1)
                || player.getIntValue("squadInFlight") > 0
                || usedSquadCount(player, thresholds) >= thresholds.value("opponentSquadUsedCount", 1);
        return taskAndGuardPressure && hasResourceOrSquadSignal;
    }

    private static boolean isWaterTaskRacerBehavior(JSONObject player, Thresholds thresholds) {
        return player.getIntValue("taskScore") >= thresholds.value("opponentWaterTaskRacerTaskScore", 25)
                && hasWaterRouteSignal(player, thresholds);
    }

    private static boolean hasWaterRouteSignal(JSONObject player, Thresholds thresholds) {
        if (player.getIntValue("waterRounds") >= thresholds.value("opponentWaterTaskRacerWaterRounds", 1)) {
            return true;
        }
        String routeType = firstText(player, "routeType", "currentRouteType", "mainRoute")
                .toUpperCase(Locale.ROOT);
        if (routeType.contains("WATER")) {
            return true;
        }
        String routeTaskScore = firstText(player, "routeTaskScore", "routeResourceCount")
                .toUpperCase(Locale.ROOT);
        return routeTaskScore.contains("WATER:");
    }

    private static int usedSquadCount(JSONObject player, Thresholds thresholds) {
        if (player.containsKey("squadUsed")) {
            return player.getIntValue("squadUsed");
        }
        if (!player.containsKey("squadAvailable")) {
            return 0;
        }
        int baseline = thresholds.value("opponentSquadAvailableBaseline", 8);
        int available = player.getIntValue("squadAvailable");
        // Some official lower-tier demos expose squadAvailable=0 as "no squad module"; do not treat that as full usage.
        if (available <= 0 || available >= baseline) {
            return 0;
        }
        return baseline - available;
    }

    private static int visibleResourceCount(JSONObject player) {
        JSONObject resources = player.getJSONObject("resources");
        if (resources == null || resources.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (String key : resources.keySet()) {
            total += Math.max(0, resources.getIntValue(key));
        }
        return total;
    }

    private static boolean isPassiveFinisherBehavior(JSONObject player, Thresholds thresholds) {
        if (!hasDeliveryProgress(player)) {
            return false;
        }
        return player.getIntValue("taskScore") <= thresholds.value("opponentPassiveTaskScoreMax", 0)
                && visibleResourceCount(player) <= thresholds.value("opponentPassiveResourceInventoryMax", 0)
                && usedSquadCount(player, thresholds) <= thresholds.value("opponentPassiveSquadUsedMax", 0);
    }

    private static boolean hasDeliveryProgress(JSONObject player) {
        if (player.getBooleanValue("verified") || player.getBooleanValue("delivered")) {
            return true;
        }
        JSONObject scoreDetail = player.getJSONObject("scoreDetail");
        return scoreDetail != null && scoreDetail.getIntValue("delivery") > 0;
    }

    private static boolean matchesHint(String value, Map<OpponentProfile, List<String>> nameHints,
                                       OpponentProfile profile) {
        List<String> hints = nameHints.getOrDefault(profile, List.of());
        for (String hint : hints) {
            String normalizedHint = hint == null ? "" : hint.trim().toLowerCase(Locale.ROOT);
            if (!normalizedHint.isEmpty() && value.contains(normalizedHint)) {
                return true;
            }
        }
        return false;
    }

    private static String firstText(JSONObject value, String... keys) {
        for (String key : keys) {
            String text = value.getString(key);
            if (text != null && !text.trim().isEmpty()) {
                return text.trim();
            }
        }
        return "";
    }

    @FunctionalInterface
    public interface Thresholds {
        int value(String name, int defaultValue);
    }
}
