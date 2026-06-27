package com.huawei.game.demo.official.allpurpose.strategy;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class AllPurposeStrategyTables {
    private static final String DEFAULT_RESOURCE = "/strategy/all-purpose-winrate.json";

    private final String version;
    private final String profile;
    private final int strength;
    private final Map<String, Integer> objectiveWeights;
    private final Map<String, Boolean> modules;
    private final Map<String, Integer> routeBiases;
    private final Map<String, Integer> taskBonuses;
    private final Map<String, Integer> resourceValues;
    private final EnumMap<StrategyIntent, Integer> intentBiases;
    private final Map<String, Integer> thresholds;
    private final Map<String, List<String>> contestCards;
    private final Set<String> breakOrderContestTypes;
    private final Map<String, JSONObject> profileOverrides;
    private final Map<OpponentProfile, List<String>> opponentProfileHints;
    private final Map<String, Set<OpponentProfile>> profileBehaviors;
    private final Map<OpponentProfile, Map<String, Integer>> opponentProfileThresholds;
    private final Map<OpponentProfile, EnumMap<StrategyIntent, Integer>> opponentProfileIntentBiases;
    private final Map<OpponentProfile, Map<String, Integer>> opponentProfileRouteBiases;
    private final Map<OpponentProfile, Map<String, List<String>>> opponentProfileContestCards;
    private final Map<OpponentProfile, Map<String, Integer>> opponentProfileResourceValues;
    private final Map<OpponentProfile, Map<String, Integer>> opponentProfileTaskBonuses;

    private AllPurposeStrategyTables(String version, String profile, int strength,
                                      Map<String, Integer> objectiveWeights,
                                      Map<String, Boolean> modules,
                                      Map<String, Integer> routeBiases,
                                      Map<String, Integer> taskBonuses,
                                      Map<String, Integer> resourceValues,
                                      EnumMap<StrategyIntent, Integer> intentBiases,
                                      Map<String, Integer> thresholds,
                                      Map<String, List<String>> contestCards,
                                      Set<String> breakOrderContestTypes,
                                      Map<String, JSONObject> profileOverrides,
                                      Map<OpponentProfile, List<String>> opponentProfileHints,
                                      Map<String, Set<OpponentProfile>> profileBehaviors,
                                      Map<OpponentProfile, Map<String, Integer>> opponentProfileThresholds,
                                      Map<OpponentProfile, EnumMap<StrategyIntent, Integer>> opponentProfileIntentBiases,
                                      Map<OpponentProfile, Map<String, Integer>> opponentProfileRouteBiases,
                                      Map<OpponentProfile, Map<String, List<String>>> opponentProfileContestCards,
                                      Map<OpponentProfile, Map<String, Integer>> opponentProfileResourceValues,
                                      Map<OpponentProfile, Map<String, Integer>> opponentProfileTaskBonuses) {
        this.version = version;
        this.profile = normalizeProfile(profile);
        this.strength = clampStrength(strength);
        this.objectiveWeights = Map.copyOf(objectiveWeights);
        this.modules = Map.copyOf(modules);
        this.routeBiases = Map.copyOf(routeBiases);
        this.taskBonuses = Map.copyOf(taskBonuses);
        this.resourceValues = Map.copyOf(resourceValues);
        this.intentBiases = new EnumMap<>(intentBiases);
        this.thresholds = Map.copyOf(thresholds);
        this.contestCards = copyContestCards(contestCards);
        this.breakOrderContestTypes = Set.copyOf(breakOrderContestTypes);
        this.profileOverrides = copyProfiles(profileOverrides);
        this.opponentProfileHints = copyOpponentProfileHints(opponentProfileHints);
        this.profileBehaviors = copyProfileBehaviors(profileBehaviors);
        this.opponentProfileThresholds = copyOpponentProfileThresholds(opponentProfileThresholds);
        this.opponentProfileIntentBiases = copyOpponentProfileIntentBiases(opponentProfileIntentBiases);
        this.opponentProfileRouteBiases = copyOpponentProfileRouteBiases(opponentProfileRouteBiases);
        this.opponentProfileContestCards = copyOpponentProfileContestCards(opponentProfileContestCards);
        this.opponentProfileResourceValues = copyOpponentProfileResourceValues(opponentProfileResourceValues);
        this.opponentProfileTaskBonuses = copyOpponentProfileTaskBonuses(opponentProfileTaskBonuses);
    }

    public static AllPurposeStrategyTables loadDefault() {
        try (InputStream input = AllPurposeStrategyTables.class.getResourceAsStream(DEFAULT_RESOURCE)) {
            if (input != null) {
                String text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                return fromJson(JSON.parseObject(text));
            }
        } catch (IOException | RuntimeException ignored) {
            // Fall back to the built-in table so the demo stays runnable even if resources are unavailable.
        }
        return builtInDefault();
    }

    public static AllPurposeStrategyTables loadProfilePreset(String configPath, String profileOverride) {
        return load(configPath, profileOverride, 100, false);
    }

    public static AllPurposeStrategyTables load(String configPath, String profileOverride, int strengthOverride) {
        // Legacy callers pass 100 as the default candidate strength; only non-100 values mean explicit override here.
        return load(configPath, profileOverride, strengthOverride, strengthOverride != 100);
    }

    public static AllPurposeStrategyTables load(String configPath, String profileOverride, int strengthOverride,
                                                boolean strengthOverrideProvided) {
        AllPurposeStrategyTables base = loadDefault();
        if (hasText(configPath)) {
            try {
                String text = Files.readString(Path.of(configPath), StandardCharsets.UTF_8);
                base = base.withRootOverrides(JSON.parseObject(text));
            } catch (IOException | RuntimeException ignored) {
                // Keep the packaged winrate table if an external tuning file is missing or malformed.
            }
        }
        return base.withRuntimeOverrides(profileOverride, strengthOverride, strengthOverrideProvided);
    }

    private static AllPurposeStrategyTables builtInDefault() {
        Map<String, Integer> routeBiases = new HashMap<>();
        routeBiases.put(routeKey("ROAD", "CLEAR"), 0);
        routeBiases.put(routeKey("ROAD", "HEAVY_RAIN"), 0);
        routeBiases.put(routeKey("WATER", "CLEAR"), 0);
        routeBiases.put(routeKey("WATER", "HEAVY_RAIN"), 0);
        routeBiases.put(routeKey("MOUNTAIN", "CLEAR"), 0);
        routeBiases.put(routeKey("MOUNTAIN", "MOUNTAIN_FOG"), 0);

        Map<String, Integer> taskBonuses = new HashMap<>();
        taskBonuses.put(normalize("STATION_PROCESS"), 10);
        taskBonuses.put(normalize("PASS_NODE"), 9);
        taskBonuses.put(normalize("CLEAR_OBSTACLE"), 8);
        taskBonuses.put(normalize("PERMIT_PROCESS"), 11);
        taskBonuses.put(normalize("FRESHNESS_CHECK"), 22);
        taskBonuses.put(normalize("DELIVER_FRESHNESS_CHECK"), 24);
        taskBonuses.put(normalize("CLAIM_TASK"), 18);
        taskBonuses.put(normalize("WIN_RESOURCE_WINDOW"), 16);
        taskBonuses.put(normalize("WIN_HORSE_WINDOW"), 18);
        taskBonuses.put(normalize("WIN_DOCK_WINDOW"), 14);
        taskBonuses.put(normalize("RUSH_VERIFY_GATE"), 26);

        Map<String, Integer> resourceValues = defaultResourceValues();

        EnumMap<StrategyIntent, Integer> intentBiases = new EnumMap<>(StrategyIntent.class);
        intentBiases.put(StrategyIntent.FAST_DELIVERY, 22);
        intentBiases.put(StrategyIntent.FRESH_DELIVERY, 20);
        intentBiases.put(StrategyIntent.RESOURCE_CONTROL, 16);
        intentBiases.put(StrategyIntent.TASK_CAP_PUSH, 21);
        intentBiases.put(StrategyIntent.BOUNTY_CHASE, 12);
        intentBiases.put(StrategyIntent.GUARD_PRESSURE, 14);
        intentBiases.put(StrategyIntent.CONTEST_DOMINANCE, 18);
        intentBiases.put(StrategyIntent.RUSH_COMEBACK, 28);
        intentBiases.put(StrategyIntent.LEAD_PROTECT, 30);

        Map<String, Integer> thresholds = new HashMap<>();
        thresholds.put(normalize("preGateRushSpeedMinDistance"), 24);
        thresholds.put(normalize("rushDeliveryClockRound"), 180);
        thresholds.put(normalize("rushDeliveryDistanceCost"), 20);
        thresholds.put(normalize("rushProtectFreshness"), 70);
        thresholds.put(normalize("leadProtectScoreMargin"), 30);
        thresholds.put(normalize("rushComebackScoreMargin"), 30);
        thresholds.put(normalize("xianGongFreshness"), 80);
        thresholds.put(normalize("staggerGateVerifyWithBreakOrder"), 1);
        thresholds.put(normalize("taskScoreDeliveryDiscountThreshold"), 999);
        thresholds.put(normalize("aggressiveTaskScoreTarget"), 150);
        thresholds.put(normalize("taskPressureUntilRound"), 430);
        thresholds.put(normalize("taskOpportunityMinValue"), 24);
        thresholds.put(normalize("latePalaceSkipTaskScore"), 150);
        thresholds.put(normalize("roadTaskRouteBonus"), 0);
        thresholds.put(normalize("waterTaskRouteBonus"), 18);
        thresholds.put(normalize("waterTaskNodeBonus"), 10);
        thresholds.put(normalize("mountainTaskRouteBonus"), 0);
        thresholds.put(normalize("branchTaskRouteBonus"), 0);
        thresholds.put(normalize("taskInterceptionBonus"), 32);
        thresholds.put(normalize("taskInterceptionLeadTolerance"), 10);
        thresholds.put(normalize("taskChainContestBonus"), 36);
        thresholds.put(normalize("taskChainContestLeadTolerance"), 56);
        thresholds.put(normalize("taskChainContestDetourBonus"), 20);
        thresholds.put(normalize("taskDetourContestedAdjustment"), 30);
        thresholds.put(normalize("taskDetourPressureHighBudget"), 14);
        thresholds.put(normalize("taskDetourPressureLowBudget"), 12);
        thresholds.put(normalize("taskDetourHighBudget"), 10);
        thresholds.put(normalize("taskDetourMediumBudget"), 6);
        thresholds.put(normalize("taskDetourLowBudget"), 3);
        thresholds.put(normalize("taskDetourAggressiveMinValue"), 12);
        thresholds.put(normalize("taskDetourNormalMinValue"), 24);
        thresholds.put(normalize("mediumOpponentTaskStopScore"), 120);
        thresholds.put(normalize("mediumOpponentTaskStopRound"), 300);
        thresholds.put(normalize("mediumOpponentTaskStopFreshness"), 84);
        thresholds.put(normalize("mediumOpponentAvoidWaterTaskChain"), 1);
        thresholds.put(normalize("mediumOpponentPenalizeWaterRoute"), 1);
        thresholds.put(normalize("palaceWindowFuelSkipRound"), 360);
        thresholds.put(normalize("opponentPassiveNameTaskRacerTaskScore"), 35);
        thresholds.put(normalize("opponentAdvancedTaskScore"), 60);
        thresholds.put(normalize("opponentAdvancedGuardPoint"), 3);
        thresholds.put(normalize("opponentWaterTaskRacerTaskScore"), 25);
        thresholds.put(normalize("opponentWaterTaskRacerWaterRounds"), 1);
        thresholds.put(normalize("opponentPassiveTaskScoreMax"), 0);
        thresholds.put(normalize("opponentPassiveResourceInventoryMax"), 0);
        thresholds.put(normalize("opponentPassiveSquadUsedMax"), 0);
        thresholds.put(normalize("championWaterTaskChainTargetScore"), 180);
        thresholds.put(normalize("championWaterTaskChainDetourBudget"), 120);
        thresholds.put(normalize("championWaterTaskChainMinScore"), 25);
        thresholds.put(normalize("championWaterTaskChainExpireSlack"), 24);
        thresholds.put(normalize("championWaterTempoSkipTaskMaxScore"), 30);
        thresholds.put(normalize("championWaterTempoLockRounds"), 90);
        thresholds.put(normalize("taskGuardThreatDistance"), 28);
        thresholds.put(normalize("movingGuardDetourGuardTax"), 24);
        thresholds.put(normalize("earlyWaterCorridorEntryMaxSelfDistance"), 30);
        thresholds.put(normalize("earlyWaterCorridorEntryMaxProgressRound"), 5);
        thresholds.put(normalize("earlyWaterCorridorEntryLeadTolerance"), 5);
        thresholds.put(normalize("lowPressureWaterCorridorEntryMaxProgressRound"), 1);
        thresholds.put(normalize("earlyWaterCorridorContestBonus"), 80);
        thresholds.put(normalize("earlyWaterCorridorLockRounds"), 80);
        thresholds.put(normalize("breakGuardMaxGoodFruit"), 2);
        thresholds.put(normalize("forcedPassMinRound"), 120);
        thresholds.put(normalize("forcedPassMinFreshness"), 78);
        thresholds.put(normalize("obstacleForcedPassMinRound"), 999);
        thresholds.put(normalize("obstacleForcedPassMinFreshness"), 101);
        thresholds.put(normalize("bountyDetourMinRewardScore"), 18);
        thresholds.put(normalize("bountyDetourBudget"), 6);
        thresholds.put(normalize("squadClearMinAvailable"), 2);
        thresholds.put(normalize("squadWeakenMinAvailable"), 2);
        thresholds.put(normalize("squadReinforceMinAvailable"), 2);
        thresholds.put(normalize("squadReinforceMaxDefense"), 4);
        thresholds.put(normalize("squadReinforceThreatDistance"), 8);
        thresholds.put(normalize("intelUseMinRound"), 999);
        thresholds.put(normalize("intelScoutMaxDistance"), 15);
        thresholds.put(normalize("postProcessTaskScoreCap"), 60);
        thresholds.put(normalize("postProcessTaskDetourBudget"), 42);
        thresholds.put(normalize("postProcessMinTaskScore"), 25);
        thresholds.put(normalize("remoteResourceMinValue"), 70);
        thresholds.put(normalize("resourceDetourHighValue"), 90);
        thresholds.put(normalize("resourceDetourHighBudget"), 6);
        thresholds.put(normalize("resourceDetourMediumValue"), 70);
        thresholds.put(normalize("resourceDetourMediumBudget"), 4);

        Map<String, List<String>> contestCards = new HashMap<>();
        contestCards.put(normalize("GATE"), List.of("BING_ZHENG", "XIAN_GONG", "BING_ZHENG"));
        contestCards.put(normalize("RESOURCE"), List.of("YAN_DIE", "QIANG_XING", "BING_ZHENG"));
        contestCards.put(normalize("TASK"), List.of("XIAN_GONG", "BING_ZHENG", "YAN_DIE"));
        contestCards.put(normalize("PASS"), List.of("BING_ZHENG", "YAN_DIE", "QIANG_XING"));
        contestCards.put(normalize("DOCK"), List.of("QIANG_XING", "YAN_DIE", "BING_ZHENG"));

        Set<String> breakOrderContestTypes = Set.of(normalize("GATE"));
        Map<String, JSONObject> profileOverrides = defaultTierProfiles();
        Map<OpponentProfile, List<String>> opponentProfileHints = OpponentProfile.defaultNameHints();
        Map<String, Set<OpponentProfile>> profileBehaviors = defaultProfileBehaviors();
        Map<OpponentProfile, Map<String, Integer>> opponentProfileThresholds = Map.of();
        Map<OpponentProfile, EnumMap<StrategyIntent, Integer>> opponentProfileIntentBiases = Map.of();
        Map<OpponentProfile, Map<String, Integer>> opponentProfileRouteBiases = Map.of();
        Map<OpponentProfile, Map<String, List<String>>> opponentProfileContestCards = Map.of();
        Map<OpponentProfile, Map<String, Integer>> opponentProfileResourceValues = Map.of();
        Map<OpponentProfile, Map<String, Integer>> opponentProfileTaskBonuses = Map.of();

        Map<String, Integer> objectiveWeights = new HashMap<>();
        objectiveWeights.put(normalize("winRate"), 100);
        objectiveWeights.put(normalize("finalScore"), 75);
        objectiveWeights.put(normalize("deliveryRate"), 100);
        objectiveWeights.put(normalize("ruleCoverage"), 20);

        Map<String, Boolean> modules = new HashMap<>();
        modules.put(normalize("task"), true);
        modules.put(normalize("resource"), true);
        modules.put(normalize("guard"), true);
        modules.put(normalize("window"), true);
        modules.put(normalize("squad"), true);
        modules.put(normalize("rush"), true);

        return new AllPurposeStrategyTables("all-purpose-winrate-v1", "winrate", 100, objectiveWeights, modules,
                routeBiases, taskBonuses, resourceValues, intentBiases,
                thresholds, contestCards, breakOrderContestTypes, profileOverrides, opponentProfileHints,
                profileBehaviors, opponentProfileThresholds, opponentProfileIntentBiases, opponentProfileRouteBiases,
                opponentProfileContestCards, opponentProfileResourceValues, opponentProfileTaskBonuses);
    }

    static AllPurposeStrategyTables fromJson(JSONObject root) {
        return builtInDefault().withRootOverrides(root);
    }

    private AllPurposeStrategyTables withRootOverrides(JSONObject root) {
        if (root == null) {
            return this;
        }

        Map<String, Integer> routeBiases = parseRouteBiases(root.getJSONObject("routeBiases"));
        Map<String, Integer> taskBonuses = parseIntegerMap(root.getJSONObject("taskBonuses"));
        Map<String, Integer> resourceValues = parseIntegerMap(root.getJSONObject("resourceValues"));
        EnumMap<StrategyIntent, Integer> intentBiases = parseIntentBiases(root.getJSONObject("intentBiases"));
        Map<String, Integer> thresholds = parseIntegerMap(root.getJSONObject("thresholds"));
        Map<String, List<String>> contestCards = parseContestCards(root.getJSONObject("contestCards"));

        boolean hasBreakOrderContestTypes = root.containsKey("breakOrderContestTypes");
        Set<String> breakOrderContestTypes = parseStringSet(root.getJSONArray("breakOrderContestTypes"));

        Map<String, Integer> objectiveWeights = parseObjectiveWeights(root.getJSONObject("objective"));
        Map<String, Boolean> modules = parseModules(root.getJSONObject("modules"));
        Map<String, JSONObject> profileOverrides = parseProfiles(root.getJSONObject("profiles"));
        Map<OpponentProfile, List<String>> opponentProfileHints =
                parseOpponentProfileHints(root.getJSONObject("opponentProfileHints"));
        Map<String, Set<OpponentProfile>> profileBehaviors = parseProfileBehaviors(root.getJSONObject("profileBehaviors"));
        Map<OpponentProfile, Map<String, Integer>> opponentProfileThresholds =
                parseOpponentProfileThresholds(root.getJSONObject("opponentProfileThresholds"));
        Map<OpponentProfile, EnumMap<StrategyIntent, Integer>> opponentProfileIntentBiases =
                parseOpponentProfileIntentBiases(root.getJSONObject("opponentProfileIntentBiases"));
        Map<OpponentProfile, Map<String, Integer>> opponentProfileRouteBiases =
                parseOpponentProfileRouteBiases(root.getJSONObject("opponentProfileRouteBiases"));
        Map<OpponentProfile, Map<String, List<String>>> opponentProfileContestCards =
                parseOpponentProfileContestCards(root.getJSONObject("opponentProfileContestCards"));
        Map<OpponentProfile, Map<String, Integer>> opponentProfileResourceValues =
                parseOpponentProfileResourceValues(root.getJSONObject("opponentProfileResourceValues"));
        Map<OpponentProfile, Map<String, Integer>> opponentProfileTaskBonuses =
                parseOpponentProfileTaskBonuses(root.getJSONObject("opponentProfileTaskBonuses"));

        EnumMap<StrategyIntent, Integer> mergedIntentBiases = new EnumMap<>(this.intentBiases);
        mergedIntentBiases.putAll(intentBiases);

        return new AllPurposeStrategyTables(
                root.getString("version") == null ? version() : root.getString("version"),
                root.getString("profile") == null ? profile() : root.getString("profile"),
                root.containsKey("strength") ? root.getIntValue("strength") : strength(),
                mergeObjectiveWeights(this.objectiveWeights, objectiveWeights),
                mergeModules(this.modules, modules),
                mergeIntegerMaps(this.routeBiases, routeBiases),
                mergeIntegerMaps(this.taskBonuses, taskBonuses),
                mergeIntegerMaps(this.resourceValues, resourceValues),
                mergedIntentBiases,
                mergeIntegerMaps(this.thresholds, thresholds),
                mergeContestCards(this.contestCards, contestCards),
                hasBreakOrderContestTypes ? breakOrderContestTypes : this.breakOrderContestTypes,
                profileOverrides.isEmpty()
                        ? this.profileOverrides
                        : mergeProfiles(this.profileOverrides, profileOverrides),
                mergeOpponentProfileHints(this.opponentProfileHints, opponentProfileHints),
                mergeProfileBehaviors(this.profileBehaviors, profileBehaviors),
                mergeOpponentProfileThresholds(this.opponentProfileThresholds, opponentProfileThresholds),
                mergeOpponentProfileIntentBiases(this.opponentProfileIntentBiases, opponentProfileIntentBiases),
                mergeOpponentProfileRouteBiases(this.opponentProfileRouteBiases, opponentProfileRouteBiases),
                mergeOpponentProfileContestCards(this.opponentProfileContestCards, opponentProfileContestCards),
                mergeOpponentProfileResourceValues(this.opponentProfileResourceValues, opponentProfileResourceValues),
                mergeOpponentProfileTaskBonuses(this.opponentProfileTaskBonuses, opponentProfileTaskBonuses));
    }

    public String version() {
        return version;
    }

    public String profile() {
        return profile;
    }

    public int strength() {
        return strength;
    }

    public int objectiveWeight(String name, int defaultValue) {
        return objectiveWeights.getOrDefault(normalize(name), defaultValue);
    }

    public boolean moduleEnabled(String name) {
        return modules.getOrDefault(normalize(name), true);
    }

    public int routeBias(String routeType, String weatherType) {
        return routeBiasFor(null, routeType, weatherType);
    }

    public int routeBiasFor(OpponentProfile opponentProfile, String routeType, String weatherType) {
        String normalizedWeather = normalize(weatherType);
        Map<String, Integer> effectiveRouteBiases = routeBiases;
        if (opponentProfile != null && opponentProfileRouteBiases.containsKey(opponentProfile)) {
            effectiveRouteBiases = mergeIntegerMaps(routeBiases, opponentProfileRouteBiases.get(opponentProfile));
        }
        Integer exact = effectiveRouteBiases.get(routeKey(routeType, normalizedWeather));
        if (exact != null) {
            return exact;
        }
        return effectiveRouteBiases.getOrDefault(routeKey(routeType, "CLEAR"), 0);
    }

    public int taskProcessTypeBonus(String processType) {
        return taskBonuses.getOrDefault(normalize(processType), 0);
    }

    public int taskProcessTypeBonusFor(OpponentProfile opponentProfile, String processType) {
        if (opponentProfile == null) {
            return taskProcessTypeBonus(processType);
        }
        Map<String, Integer> bonuses = opponentProfileTaskBonuses.get(opponentProfile);
        if (bonuses == null) {
            return taskProcessTypeBonus(processType);
        }
        return bonuses.getOrDefault(normalize(processType), taskProcessTypeBonus(processType));
    }

    public int resourceValue(String resourceType) {
        return resourceValues.getOrDefault(normalize(resourceType), 0);
    }

    public int resourceValueFor(OpponentProfile opponentProfile, String resourceType) {
        if (opponentProfile == null) {
            return resourceValue(resourceType);
        }
        Map<String, Integer> values = opponentProfileResourceValues.get(opponentProfile);
        if (values == null) {
            return resourceValue(resourceType);
        }
        return values.getOrDefault(normalize(resourceType), resourceValue(resourceType));
    }

    public int intentBias(StrategyIntent intent) {
        return intent == null ? 0 : intentBiases.getOrDefault(intent, 0);
    }

    public int intentBiasFor(OpponentProfile opponentProfile, StrategyIntent intent) {
        if (opponentProfile == null || intent == null) {
            return intentBias(intent);
        }
        EnumMap<StrategyIntent, Integer> overrides = opponentProfileIntentBiases.get(opponentProfile);
        if (overrides == null) {
            return intentBias(intent);
        }
        return overrides.getOrDefault(intent, intentBias(intent));
    }

    public int threshold(String name, int defaultValue) {
        return thresholds.getOrDefault(normalize(name), defaultValue);
    }

    public int thresholdFor(OpponentProfile opponentProfile, String name, int defaultValue) {
        if (opponentProfile == null) {
            return threshold(name, defaultValue);
        }
        Map<String, Integer> overrides = opponentProfileThresholds.get(opponentProfile);
        if (overrides == null) {
            return threshold(name, defaultValue);
        }
        return overrides.getOrDefault(normalize(name), threshold(name, defaultValue));
    }

    public String contestCard(String contestType, int roundIndex) {
        return contestCardFrom(contestCards, contestType, roundIndex);
    }

    public String contestCardFor(OpponentProfile opponentProfile, String contestType, int roundIndex) {
        if (opponentProfile != null) {
            Map<String, List<String>> cards = opponentProfileContestCards.get(opponentProfile);
            if (cards != null && cards.containsKey(normalize(contestType))) {
                return contestCardFrom(cards, contestType, roundIndex);
            }
        }
        return contestCard(contestType, roundIndex);
    }

    private String contestCardFrom(Map<String, List<String>> source, String contestType, int roundIndex) {
        List<String> cards = source.get(normalize(contestType));
        if (cards == null || cards.isEmpty()) {
            return "";
        }
        int index = Math.max(1, roundIndex) - 1;
        if (index >= cards.size()) {
            index = cards.size() - 1;
        }
        return cards.get(index);
    }

    public boolean shouldBindBreakOrderForContest(String contestType) {
        return breakOrderContestTypes.contains(normalize(contestType));
    }

    public boolean profileBehaviorEnabled(String behaviorName, OpponentProfile opponentProfile) {
        if (opponentProfile == null) {
            return false;
        }
        return profileBehaviors.getOrDefault(normalize(behaviorName), Set.of()).contains(opponentProfile);
    }

    public OpponentProfile classifyOpponent(JSONObject player) {
        return OpponentProfile.classify(player, this::threshold, opponentProfileHints);
    }

    private AllPurposeStrategyTables withRuntimeOverrides(String profileOverride, int strengthOverride,
                                                          boolean strengthOverrideProvided) {
        String requestedProfile = hasText(profileOverride) ? normalizeProfile(profileOverride) : profile;
        AllPurposeStrategyTables profiled = withProfile(requestedProfile);
        int resolvedStrength = strengthOverrideProvided ? strengthOverride : profiled.strength();
        return new AllPurposeStrategyTables(profiled.version, requestedProfile, resolvedStrength,
                profiled.objectiveWeights, profiled.modules, profiled.routeBiases, profiled.taskBonuses,
                profiled.resourceValues, profiled.intentBiases, profiled.thresholds, profiled.contestCards,
                profiled.breakOrderContestTypes, profiled.profileOverrides, profiled.opponentProfileHints,
                profiled.profileBehaviors, profiled.opponentProfileThresholds, profiled.opponentProfileIntentBiases,
                profiled.opponentProfileRouteBiases, profiled.opponentProfileContestCards,
                profiled.opponentProfileResourceValues, profiled.opponentProfileTaskBonuses);
    }

    private AllPurposeStrategyTables withProfile(String requestedProfile) {
        return withProfile(requestedProfile, new HashSet<>());
    }

    private AllPurposeStrategyTables withProfile(String requestedProfile, Set<String> resolvingProfiles) {
        String normalizedProfile = normalizeProfile(requestedProfile);
        JSONObject override = profileOverrides.get(normalizedProfile);
        if (override == null) {
            return new AllPurposeStrategyTables(version, normalizedProfile, strength, objectiveWeights, modules,
                    routeBiases, taskBonuses, resourceValues, intentBiases, thresholds, contestCards,
                    breakOrderContestTypes, profileOverrides, opponentProfileHints, profileBehaviors,
                    opponentProfileThresholds, opponentProfileIntentBiases, opponentProfileRouteBiases,
                    opponentProfileContestCards, opponentProfileResourceValues, opponentProfileTaskBonuses);
        }

        resolvingProfiles.add(normalizedProfile);
        AllPurposeStrategyTables baseProfile = inheritedProfileBase(override, resolvingProfiles);
        Map<String, Integer> mergedObjectiveWeights = mergeObjectiveWeights(baseProfile.objectiveWeights,
                parseObjectiveWeights(override.getJSONObject("objective")));
        Map<String, Boolean> mergedModules = mergeModules(baseProfile.modules, parseModules(override.getJSONObject("modules")));
        Map<String, Integer> mergedRouteBiases = mergeIntegerMaps(baseProfile.routeBiases,
                parseRouteBiases(override.getJSONObject("routeBiases")));
        Map<String, Integer> mergedTaskBonuses = mergeIntegerMaps(baseProfile.taskBonuses,
                parseIntegerMap(override.getJSONObject("taskBonuses")));
        Map<String, Integer> mergedResourceValues = mergeIntegerMaps(baseProfile.resourceValues,
                parseIntegerMap(override.getJSONObject("resourceValues")));
        EnumMap<StrategyIntent, Integer> mergedIntentBiases = new EnumMap<>(baseProfile.intentBiases);
        mergedIntentBiases.putAll(parseIntentBiases(override.getJSONObject("intentBiases")));
        Map<String, Integer> mergedThresholds = mergeIntegerMaps(baseProfile.thresholds,
                parseIntegerMap(override.getJSONObject("thresholds")));
        Map<String, List<String>> mergedContestCards = mergeContestCards(baseProfile.contestCards,
                parseContestCards(override.getJSONObject("contestCards")));
        Set<String> mergedBreakOrderContestTypes = override.containsKey("breakOrderContestTypes")
                ? parseStringSet(override.getJSONArray("breakOrderContestTypes"))
                : baseProfile.breakOrderContestTypes;
        Map<OpponentProfile, List<String>> mergedOpponentProfileHints = mergeOpponentProfileHints(
                baseProfile.opponentProfileHints, parseOpponentProfileHints(override.getJSONObject("opponentProfileHints")));
        Map<String, Set<OpponentProfile>> mergedProfileBehaviors = mergeProfileBehaviors(baseProfile.profileBehaviors,
                parseProfileBehaviors(override.getJSONObject("profileBehaviors")));
        Map<OpponentProfile, Map<String, Integer>> mergedOpponentProfileThresholds =
                mergeOpponentProfileThresholds(baseProfile.opponentProfileThresholds,
                        parseOpponentProfileThresholds(override.getJSONObject("opponentProfileThresholds")));
        Map<OpponentProfile, EnumMap<StrategyIntent, Integer>> mergedOpponentProfileIntentBiases =
                mergeOpponentProfileIntentBiases(baseProfile.opponentProfileIntentBiases,
                        parseOpponentProfileIntentBiases(override.getJSONObject("opponentProfileIntentBiases")));
        Map<OpponentProfile, Map<String, Integer>> mergedOpponentProfileRouteBiases =
                mergeOpponentProfileRouteBiases(baseProfile.opponentProfileRouteBiases,
                        parseOpponentProfileRouteBiases(override.getJSONObject("opponentProfileRouteBiases")));
        Map<OpponentProfile, Map<String, List<String>>> mergedOpponentProfileContestCards =
                mergeOpponentProfileContestCards(baseProfile.opponentProfileContestCards,
                        parseOpponentProfileContestCards(override.getJSONObject("opponentProfileContestCards")));
        Map<OpponentProfile, Map<String, Integer>> mergedOpponentProfileResourceValues =
                mergeOpponentProfileResourceValues(baseProfile.opponentProfileResourceValues,
                        parseOpponentProfileResourceValues(override.getJSONObject("opponentProfileResourceValues")));
        Map<OpponentProfile, Map<String, Integer>> mergedOpponentProfileTaskBonuses =
                mergeOpponentProfileTaskBonuses(baseProfile.opponentProfileTaskBonuses,
                        parseOpponentProfileTaskBonuses(override.getJSONObject("opponentProfileTaskBonuses")));
        int mergedStrength = override.containsKey("strength") ? override.getIntValue("strength") : baseProfile.strength;

        return new AllPurposeStrategyTables(
                override.getString("version") == null ? baseProfile.version : override.getString("version"),
                normalizedProfile,
                mergedStrength,
                mergedObjectiveWeights,
                mergedModules,
                mergedRouteBiases,
                mergedTaskBonuses,
                mergedResourceValues,
                mergedIntentBiases,
                mergedThresholds,
                mergedContestCards,
                mergedBreakOrderContestTypes,
                profileOverrides,
                mergedOpponentProfileHints,
                mergedProfileBehaviors,
                mergedOpponentProfileThresholds,
                mergedOpponentProfileIntentBiases,
                mergedOpponentProfileRouteBiases,
                mergedOpponentProfileContestCards,
                mergedOpponentProfileResourceValues,
                mergedOpponentProfileTaskBonuses);
    }

    private AllPurposeStrategyTables inheritedProfileBase(JSONObject override, Set<String> resolvingProfiles) {
        String parentProfile = override.getString("extends");
        if (!hasText(parentProfile)) {
            parentProfile = override.getString("baseProfile");
        }
        if (!hasText(parentProfile)) {
            return this;
        }
        String normalizedParent = normalizeProfile(parentProfile);
        if (resolvingProfiles.contains(normalizedParent)) {
            return this;
        }
        // Profile inheritance lets tuning files reuse baseline presets and override only the knobs they care about.
        return withProfile(normalizedParent, resolvingProfiles);
    }

    private static Map<String, List<String>> copyContestCards(Map<String, List<String>> source) {
        Map<String, List<String>> copied = new HashMap<>();
        for (Map.Entry<String, List<String>> entry : source.entrySet()) {
            copied.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return Map.copyOf(copied);
    }

    private static Map<OpponentProfile, List<String>> copyOpponentProfileHints(
            Map<OpponentProfile, List<String>> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        EnumMap<OpponentProfile, List<String>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, List<String>> entry : source.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                copied.put(entry.getKey(), List.copyOf(entry.getValue()));
            }
        }
        return Map.copyOf(copied);
    }

    private static Map<String, JSONObject> copyProfiles(Map<String, JSONObject> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<String, JSONObject> copied = new HashMap<>();
        for (Map.Entry<String, JSONObject> entry : source.entrySet()) {
            if (entry.getValue() != null) {
                copied.put(normalizeProfile(entry.getKey()), JSON.parseObject(entry.getValue().toJSONString()));
            }
        }
        return Map.copyOf(copied);
    }

    private static Map<String, Set<OpponentProfile>> copyProfileBehaviors(
            Map<String, Set<OpponentProfile>> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<String, Set<OpponentProfile>> copied = new HashMap<>();
        for (Map.Entry<String, Set<OpponentProfile>> entry : source.entrySet()) {
            if (entry.getValue() != null) {
                copied.put(normalize(entry.getKey()), Set.copyOf(entry.getValue()));
            }
        }
        return Map.copyOf(copied);
    }

    private static Map<OpponentProfile, Map<String, Integer>> copyOpponentProfileThresholds(
            Map<OpponentProfile, Map<String, Integer>> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        EnumMap<OpponentProfile, Map<String, Integer>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : source.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                copied.put(entry.getKey(), Map.copyOf(entry.getValue()));
            }
        }
        return Map.copyOf(copied);
    }

    private static Map<OpponentProfile, EnumMap<StrategyIntent, Integer>> copyOpponentProfileIntentBiases(
            Map<OpponentProfile, EnumMap<StrategyIntent, Integer>> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        EnumMap<OpponentProfile, EnumMap<StrategyIntent, Integer>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, EnumMap<StrategyIntent, Integer>> entry : source.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                copied.put(entry.getKey(), new EnumMap<>(entry.getValue()));
            }
        }
        return Map.copyOf(copied);
    }

    private static Map<OpponentProfile, Map<String, Integer>> copyOpponentProfileRouteBiases(
            Map<OpponentProfile, Map<String, Integer>> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        EnumMap<OpponentProfile, Map<String, Integer>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : source.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                copied.put(entry.getKey(), Map.copyOf(entry.getValue()));
            }
        }
        return Map.copyOf(copied);
    }

    private static Map<OpponentProfile, Map<String, List<String>>> copyOpponentProfileContestCards(
            Map<OpponentProfile, Map<String, List<String>>> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        EnumMap<OpponentProfile, Map<String, List<String>>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, List<String>>> entry : source.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                copied.put(entry.getKey(), copyContestCards(entry.getValue()));
            }
        }
        return Map.copyOf(copied);
    }

    private static Map<OpponentProfile, Map<String, Integer>> copyOpponentProfileResourceValues(
            Map<OpponentProfile, Map<String, Integer>> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        EnumMap<OpponentProfile, Map<String, Integer>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : source.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                copied.put(entry.getKey(), Map.copyOf(entry.getValue()));
            }
        }
        return Map.copyOf(copied);
    }

    private static Map<OpponentProfile, Map<String, Integer>> copyOpponentProfileTaskBonuses(
            Map<OpponentProfile, Map<String, Integer>> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        EnumMap<OpponentProfile, Map<String, Integer>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : source.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                copied.put(entry.getKey(), Map.copyOf(entry.getValue()));
            }
        }
        return Map.copyOf(copied);
    }

    private static Map<String, Integer> defaultResourceValues() {
        Map<String, Integer> values = new HashMap<>();
        values.put(normalize("FAST_HORSE"), 100);
        values.put(normalize("ICE_BOX"), 90);
        values.put(normalize("SHORT_HORSE"), 80);
        values.put(normalize("PASS_TOKEN"), 72);
        values.put(normalize("OFFICIAL_PERMIT"), 72);
        values.put(normalize("INTEL"), 20);
        values.put(normalize("BOAT_RIGHT"), 10);
        return values;
    }

    private static Map<String, Set<OpponentProfile>> defaultProfileBehaviors() {
        Map<String, Set<OpponentProfile>> behaviors = new HashMap<>();
        Set<OpponentProfile> mediumPressure = Set.of(OpponentProfile.TASK_RACER,
                OpponentProfile.COMBAT_CONTROLLER);
        Set<OpponentProfile> taskRacePressure = Set.of(OpponentProfile.TASK_RACER,
                OpponentProfile.WATER_TASK_RACER, OpponentProfile.ADVANCED_FULL_RULES, OpponentProfile.CHAMPION);
        behaviors.put(normalize("taskRacePressure"), taskRacePressure);
        behaviors.put(normalize("avoidRemoteWaterTaskChain"), mediumPressure);
        behaviors.put(normalize("penalizeWaterRoute"), mediumPressure);
        behaviors.put(normalize("protectTempoInsteadOfCurrentTask"), mediumPressure);
        behaviors.put(normalize("conserveDockWindowSpend"),
                Set.of(OpponentProfile.PASSIVE_FINISHER, OpponentProfile.RESOURCE_ROUTE));
        behaviors.put(normalize("counterMirroredWindow"),
                Set.of(OpponentProfile.COMBAT_CONTROLLER, OpponentProfile.ADVANCED_FULL_RULES,
                        OpponentProfile.CHAMPION, OpponentProfile.WATER_TASK_RACER));
        behaviors.put(normalize("waterTempoProtection"),
                Set.of(OpponentProfile.WATER_TASK_RACER, OpponentProfile.ADVANCED_FULL_RULES,
                        OpponentProfile.CHAMPION));
        behaviors.put(normalize("championWaterTaskChain"),
                Set.of(OpponentProfile.WATER_TASK_RACER, OpponentProfile.ADVANCED_FULL_RULES,
                        OpponentProfile.CHAMPION));
        behaviors.put(normalize("claimTaskFuelClusterReserve"),
                Set.of(OpponentProfile.WATER_TASK_RACER, OpponentProfile.ADVANCED_FULL_RULES,
                        OpponentProfile.CHAMPION));
        return behaviors;
    }

    private static Map<String, JSONObject> defaultTierProfiles() {
        return parseProfiles(JSON.parseObject("""
                {
                  "idle-connection": {
                    "strength": 0,
                    "modules": {
                      "resource": false,
                      "task": false,
                      "guard": false,
                      "window": false,
                      "squad": false,
                      "rush": false
                    },
                    "thresholds": {
                      "forceFinishAfterRound": 999,
                      "minResourceValue": 999,
                      "remoteResourceMinValue": 999
                    },
                    "intentBiases": {
                      "FAST_DELIVERY": 0,
                      "FRESH_DELIVERY": 0,
                      "RESOURCE_CONTROL": 0,
                      "TASK_CAP_PUSH": 0,
                      "BOUNTY_CHASE": 0,
                      "GUARD_PRESSURE": 0,
                      "CONTEST_DOMINANCE": 0,
                      "RUSH_COMEBACK": 0,
                      "LEAD_PROTECT": 0
                    }
                  },
                  "baseline-delivery": {
                    "strength": 20,
                    "modules": {
                      "resource": false,
                      "task": false,
                      "guard": false,
                      "window": false,
                      "squad": false,
                      "rush": false
                    },
                    "thresholds": {
                      "forceFinishAfterRound": 0,
                      "minResourceValue": 999,
                      "remoteResourceMinValue": 999,
                      "fallbackProcessStations": 0,
                      "remoteTaskDetourEnabled": 0
                    },
                    "intentBiases": {
                      "FAST_DELIVERY": 45,
                      "FRESH_DELIVERY": 12,
                      "RESOURCE_CONTROL": 0,
                      "TASK_CAP_PUSH": 0,
                      "BOUNTY_CHASE": 0,
                      "GUARD_PRESSURE": 0,
                      "CONTEST_DOMINANCE": 0,
                      "RUSH_COMEBACK": 0,
                      "LEAD_PROTECT": 55
                    }
                  },
                  "resource-runner": {
                    "strength": 41,
                    "modules": {
                      "resource": true,
                      "task": true,
                      "guard": false,
                      "window": false,
                      "squad": false,
                      "rush": false
                    },
                    "thresholds": {
                      "minResourceValue": 70,
                      "forceFinishAfterRound": 430,
                      "remoteResourceMinValue": 70,
                      "resourceDetourHighBudget": 5,
                      "resourceDetourMediumBudget": 3,
                      "fallbackProcessStations": 0,
                      "currentResourceBeforeTask": 1,
                      "remoteTaskDetourEnabled": 0,
                      "postProcessTaskScoreCap": 0
                    },
                    "intentBiases": {
                      "FAST_DELIVERY": 28,
                      "FRESH_DELIVERY": 28,
                      "RESOURCE_CONTROL": 34,
                      "TASK_CAP_PUSH": 10,
                      "BOUNTY_CHASE": 0,
                      "GUARD_PRESSURE": 0,
                      "CONTEST_DOMINANCE": 0,
                      "RUSH_COMEBACK": 0,
                      "LEAD_PROTECT": 35
                    }
                  },
                  "task-racer": {
                    "strength": 55,
                    "modules": {
                      "resource": true,
                      "task": true,
                      "guard": false,
                      "window": true,
                      "squad": false,
                      "rush": false
                    },
                    "thresholds": {
                      "aggressiveTaskScoreTarget": 60,
                      "postProcessTaskScoreCap": 60,
                      "postProcessTaskDetourBudget": 30,
                      "minResourceValue": 65,
                      "taskChainContestDetourBonus": 12,
                      "xianGongFreshness": 90
                    },
                    "intentBiases": {
                      "FAST_DELIVERY": 20,
                      "FRESH_DELIVERY": 24,
                      "RESOURCE_CONTROL": 20,
                      "TASK_CAP_PUSH": 48,
                      "BOUNTY_CHASE": 4,
                      "GUARD_PRESSURE": 0,
                      "CONTEST_DOMINANCE": 10,
                      "RUSH_COMEBACK": 0,
                      "LEAD_PROTECT": 25
                    },
                    "profileBehaviors": {
                      "counterMirroredWindow": []
                    }
                  },
                  "contest-controller": {
                    "strength": 75,
                    "modules": {
                      "resource": true,
                      "task": true,
                      "guard": true,
                      "window": true,
                      "squad": true,
                      "rush": false
                    },
                    "thresholds": {
                      "proactiveGuardTaskLeadThreshold": 35,
                      "taskGuardThreatDistance": 30,
                      "taskInterceptionBonus": 28,
                      "bountyDetourBudget": 8,
                      "bountyDetourMinRewardScore": 15,
                      "squadWeakenMinAvailable": 3,
                      "squadReinforceMaxDefense": 5,
                      "xianGongFreshness": 86
                    },
                    "intentBiases": {
                      "FAST_DELIVERY": 18,
                      "FRESH_DELIVERY": 22,
                      "RESOURCE_CONTROL": 18,
                      "TASK_CAP_PUSH": 30,
                      "BOUNTY_CHASE": 28,
                      "GUARD_PRESSURE": 38,
                      "CONTEST_DOMINANCE": 16,
                      "RUSH_COMEBACK": 5,
                      "LEAD_PROTECT": 26
                    }
                  },
                  "full-rules-runner": {
                    "strength": 90,
                    "modules": {
                      "resource": true,
                      "task": true,
                      "guard": true,
                      "window": true,
                      "squad": true,
                      "rush": true
                    },
                    "thresholds": {
                      "aggressiveTaskScoreTarget": 120,
                      "taskPressureUntilRound": 430,
                      "waterTaskRouteBonus": 12,
                      "taskInterceptionBonus": 30,
                      "championWaterTaskChainDetourBudget": 80,
                      "championWaterTempoLockRounds": 60,
                      "rushDeliveryClockRound": 220,
                      "rushDeliveryDistanceCost": 24,
                      "rushProtectFreshness": 65,
                      "xianGongFreshness": 84
                    },
                    "intentBiases": {
                      "FAST_DELIVERY": 18,
                      "FRESH_DELIVERY": 22,
                      "RESOURCE_CONTROL": 22,
                      "TASK_CAP_PUSH": 35,
                      "BOUNTY_CHASE": 24,
                      "GUARD_PRESSURE": 30,
                      "CONTEST_DOMINANCE": 14,
                      "RUSH_COMEBACK": 38,
                      "LEAD_PROTECT": 28
                    }
                  },
                  "advanced-full-rules": {
                    "strength": 95,
                    "modules": {
                      "resource": true,
                      "task": true,
                      "guard": true,
                      "window": true,
                      "squad": true,
                      "rush": true
                    },
                    "thresholds": {
                      "championWaterTaskChainDetourBudget": 100,
                      "championWaterTempoLockRounds": 75,
                      "rushDeliveryClockRound": 200,
                      "rushDeliveryDistanceCost": 22,
                      "rushProtectFreshness": 68
                    },
                    "intentBiases": {
                      "FAST_DELIVERY": 20,
                      "FRESH_DELIVERY": 24,
                      "RESOURCE_CONTROL": 24,
                      "TASK_CAP_PUSH": 42,
                      "BOUNTY_CHASE": 30,
                      "GUARD_PRESSURE": 34,
                      "CONTEST_DOMINANCE": 16,
                      "RUSH_COMEBACK": 42,
                      "LEAD_PROTECT": 30
                    }
                  },
                  "l0": {
                    "extends": "idle-connection"
                  }
                }
                """));
    }

    private static Map<String, Integer> parseRouteBiases(JSONObject values) {
        Map<String, Integer> result = new HashMap<>();
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            String[] parts = key.split("#", 2);
            if (parts.length == 2) {
                result.put(routeKey(parts[0], parts[1]), values.getIntValue(key));
            }
        }
        return result;
    }

    private static Map<String, Integer> parseIntegerMap(JSONObject values) {
        Map<String, Integer> result = new HashMap<>();
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            result.put(normalize(key), values.getIntValue(key));
        }
        return result;
    }

    private static EnumMap<StrategyIntent, Integer> parseIntentBiases(JSONObject values) {
        EnumMap<StrategyIntent, Integer> result = new EnumMap<>(StrategyIntent.class);
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            try {
                result.put(StrategyIntent.valueOf(normalize(key)), values.getIntValue(key));
            } catch (IllegalArgumentException ignored) {
                // Unknown future intent names are ignored by this demo version.
            }
        }
        return result;
    }

    private static Map<String, List<String>> parseContestCards(JSONObject values) {
        Map<String, List<String>> result = new HashMap<>();
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            JSONArray cardsJson = values.getJSONArray(key);
            List<String> cards = new ArrayList<>();
            if (cardsJson != null) {
                for (int i = 0; i < cardsJson.size(); i++) {
                    cards.add(normalize(cardsJson.getString(i)));
                }
            }
            if (!cards.isEmpty()) {
                result.put(normalize(key), cards);
            }
        }
        return result;
    }

    private static Map<OpponentProfile, List<String>> parseOpponentProfileHints(JSONObject values) {
        EnumMap<OpponentProfile, List<String>> result = new EnumMap<>(OpponentProfile.class);
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            OpponentProfile profile;
            try {
                profile = OpponentProfile.valueOf(normalize(key));
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            JSONArray hintsJson = values.getJSONArray(key);
            List<String> hints = new ArrayList<>();
            if (hintsJson != null) {
                for (int i = 0; i < hintsJson.size(); i++) {
                    String hint = normalizeNameHint(hintsJson.getString(i));
                    if (!hint.isEmpty()) {
                        hints.add(hint);
                    }
                }
            }
            if (!hints.isEmpty()) {
                result.put(profile, hints);
            }
        }
        return result;
    }

    private static Map<String, JSONObject> parseProfiles(JSONObject values) {
        Map<String, JSONObject> result = new HashMap<>();
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            JSONObject profile = values.getJSONObject(key);
            if (profile != null) {
                result.put(normalizeProfile(key), JSON.parseObject(profile.toJSONString()));
            }
        }
        return result;
    }

    private static Map<String, Set<OpponentProfile>> parseProfileBehaviors(JSONObject values) {
        Map<String, Set<OpponentProfile>> result = new HashMap<>();
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            Set<OpponentProfile> profiles = parseOpponentProfileSet(values.getJSONArray(key));
            result.put(normalize(key), profiles);
        }
        return result;
    }

    private static Set<OpponentProfile> parseOpponentProfileSet(JSONArray values) {
        if (values == null || values.isEmpty()) {
            return Set.of();
        }
        java.util.EnumSet<OpponentProfile> profiles = java.util.EnumSet.noneOf(OpponentProfile.class);
        for (int i = 0; i < values.size(); i++) {
            try {
                profiles.add(OpponentProfile.valueOf(normalize(values.getString(i))));
            } catch (IllegalArgumentException ignored) {
                // Unknown future profile names are ignored by this demo version.
            }
        }
        return Set.copyOf(profiles);
    }

    private static Map<OpponentProfile, Map<String, Integer>> parseOpponentProfileThresholds(JSONObject values) {
        EnumMap<OpponentProfile, Map<String, Integer>> result = new EnumMap<>(OpponentProfile.class);
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            OpponentProfile profile;
            try {
                profile = OpponentProfile.valueOf(normalize(key));
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            Map<String, Integer> thresholds = parseIntegerMap(values.getJSONObject(key));
            if (!thresholds.isEmpty()) {
                result.put(profile, thresholds);
            }
        }
        return result;
    }

    private static Map<OpponentProfile, EnumMap<StrategyIntent, Integer>> parseOpponentProfileIntentBiases(
            JSONObject values) {
        EnumMap<OpponentProfile, EnumMap<StrategyIntent, Integer>> result = new EnumMap<>(OpponentProfile.class);
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            OpponentProfile profile;
            try {
                profile = OpponentProfile.valueOf(normalize(key));
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            EnumMap<StrategyIntent, Integer> biases = parseIntentBiases(values.getJSONObject(key));
            if (!biases.isEmpty()) {
                result.put(profile, biases);
            }
        }
        return result;
    }

    private static Map<OpponentProfile, Map<String, Integer>> parseOpponentProfileRouteBiases(JSONObject values) {
        EnumMap<OpponentProfile, Map<String, Integer>> result = new EnumMap<>(OpponentProfile.class);
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            OpponentProfile profile;
            try {
                profile = OpponentProfile.valueOf(normalize(key));
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            Map<String, Integer> biases = parseRouteBiases(values.getJSONObject(key));
            if (!biases.isEmpty()) {
                result.put(profile, biases);
            }
        }
        return result;
    }

    private static Map<OpponentProfile, Map<String, List<String>>> parseOpponentProfileContestCards(JSONObject values) {
        EnumMap<OpponentProfile, Map<String, List<String>>> result = new EnumMap<>(OpponentProfile.class);
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            OpponentProfile profile;
            try {
                profile = OpponentProfile.valueOf(normalize(key));
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            Map<String, List<String>> cards = parseContestCards(values.getJSONObject(key));
            if (!cards.isEmpty()) {
                result.put(profile, cards);
            }
        }
        return result;
    }

    private static Map<OpponentProfile, Map<String, Integer>> parseOpponentProfileResourceValues(JSONObject values) {
        EnumMap<OpponentProfile, Map<String, Integer>> result = new EnumMap<>(OpponentProfile.class);
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            OpponentProfile profile;
            try {
                profile = OpponentProfile.valueOf(normalize(key));
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            Map<String, Integer> valuesForProfile = parseIntegerMap(values.getJSONObject(key));
            if (!valuesForProfile.isEmpty()) {
                result.put(profile, valuesForProfile);
            }
        }
        return result;
    }

    private static Map<OpponentProfile, Map<String, Integer>> parseOpponentProfileTaskBonuses(JSONObject values) {
        EnumMap<OpponentProfile, Map<String, Integer>> result = new EnumMap<>(OpponentProfile.class);
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            OpponentProfile profile;
            try {
                profile = OpponentProfile.valueOf(normalize(key));
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            Map<String, Integer> bonuses = parseIntegerMap(values.getJSONObject(key));
            if (!bonuses.isEmpty()) {
                result.put(profile, bonuses);
            }
        }
        return result;
    }

    private static Set<String> parseStringSet(JSONArray values) {
        if (values == null || values.isEmpty()) {
            return Set.of();
        }
        java.util.HashSet<String> result = new java.util.HashSet<>();
        for (int i = 0; i < values.size(); i++) {
            String value = normalize(values.getString(i));
            if (!value.isEmpty()) {
                result.add(value);
            }
        }
        return result;
    }

    private static Map<String, Integer> parseObjectiveWeights(JSONObject values) {
        Map<String, Integer> result = new HashMap<>();
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            Number number = values.getObject(key, Number.class);
            if (number != null) {
                double raw = number.doubleValue();
                int weight = raw <= 1.0D ? (int) Math.round(raw * 100.0D) : (int) Math.round(raw);
                result.put(normalize(key), Math.max(0, weight));
            }
        }
        return result;
    }

    private static Map<String, Boolean> parseModules(JSONObject values) {
        Map<String, Boolean> result = new HashMap<>();
        if (values == null) {
            return result;
        }
        for (String key : values.keySet()) {
            result.put(normalize(key), values.getBooleanValue(key));
        }
        return result;
    }

    private static Map<String, Integer> mergeObjectiveWeights(Map<String, Integer> fallback,
                                                              Map<String, Integer> overrides) {
        Map<String, Integer> merged = new HashMap<>(fallback);
        merged.putAll(overrides);
        return merged;
    }

    private static Map<String, Boolean> mergeModules(Map<String, Boolean> fallback, Map<String, Boolean> overrides) {
        Map<String, Boolean> merged = new HashMap<>(fallback);
        merged.putAll(overrides);
        return merged;
    }

    private static Map<String, Integer> mergeIntegerMaps(Map<String, Integer> fallback,
                                                         Map<String, Integer> overrides) {
        Map<String, Integer> merged = new HashMap<>(fallback);
        merged.putAll(overrides);
        return merged;
    }

    private static Map<String, List<String>> mergeContestCards(Map<String, List<String>> fallback,
                                                               Map<String, List<String>> overrides) {
        Map<String, List<String>> merged = new HashMap<>(fallback);
        merged.putAll(overrides);
        return merged;
    }

    private static Map<OpponentProfile, List<String>> mergeOpponentProfileHints(
            Map<OpponentProfile, List<String>> fallback,
            Map<OpponentProfile, List<String>> overrides) {
        EnumMap<OpponentProfile, List<String>> merged = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, List<String>> entry : fallback.entrySet()) {
            merged.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        for (Map.Entry<OpponentProfile, List<String>> entry : overrides.entrySet()) {
            List<String> hints = merged.computeIfAbsent(entry.getKey(), ignored -> new ArrayList<>());
            for (String hint : entry.getValue()) {
                if (!hints.contains(hint)) {
                    hints.add(hint);
                }
            }
        }
        EnumMap<OpponentProfile, List<String>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, List<String>> entry : merged.entrySet()) {
            copied.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return Map.copyOf(copied);
    }

    private static Map<String, Set<OpponentProfile>> mergeProfileBehaviors(
            Map<String, Set<OpponentProfile>> fallback,
            Map<String, Set<OpponentProfile>> overrides) {
        Map<String, Set<OpponentProfile>> merged = new HashMap<>(copyProfileBehaviors(fallback));
        merged.putAll(copyProfileBehaviors(overrides));
        return Map.copyOf(merged);
    }

    private static Map<OpponentProfile, Map<String, Integer>> mergeOpponentProfileThresholds(
            Map<OpponentProfile, Map<String, Integer>> fallback,
            Map<OpponentProfile, Map<String, Integer>> overrides) {
        EnumMap<OpponentProfile, Map<String, Integer>> merged = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : fallback.entrySet()) {
            merged.put(entry.getKey(), new HashMap<>(entry.getValue()));
        }
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : overrides.entrySet()) {
            Map<String, Integer> thresholds = merged.computeIfAbsent(entry.getKey(), ignored -> new HashMap<>());
            thresholds.putAll(entry.getValue());
        }
        EnumMap<OpponentProfile, Map<String, Integer>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : merged.entrySet()) {
            copied.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }
        return Map.copyOf(copied);
    }

    private static Map<OpponentProfile, EnumMap<StrategyIntent, Integer>> mergeOpponentProfileIntentBiases(
            Map<OpponentProfile, EnumMap<StrategyIntent, Integer>> fallback,
            Map<OpponentProfile, EnumMap<StrategyIntent, Integer>> overrides) {
        EnumMap<OpponentProfile, EnumMap<StrategyIntent, Integer>> merged = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, EnumMap<StrategyIntent, Integer>> entry : fallback.entrySet()) {
            merged.put(entry.getKey(), new EnumMap<>(entry.getValue()));
        }
        for (Map.Entry<OpponentProfile, EnumMap<StrategyIntent, Integer>> entry : overrides.entrySet()) {
            EnumMap<StrategyIntent, Integer> biases = merged.computeIfAbsent(entry.getKey(),
                    ignored -> new EnumMap<>(StrategyIntent.class));
            biases.putAll(entry.getValue());
        }
        EnumMap<OpponentProfile, EnumMap<StrategyIntent, Integer>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, EnumMap<StrategyIntent, Integer>> entry : merged.entrySet()) {
            copied.put(entry.getKey(), new EnumMap<>(entry.getValue()));
        }
        return Map.copyOf(copied);
    }

    private static Map<OpponentProfile, Map<String, Integer>> mergeOpponentProfileRouteBiases(
            Map<OpponentProfile, Map<String, Integer>> fallback,
            Map<OpponentProfile, Map<String, Integer>> overrides) {
        EnumMap<OpponentProfile, Map<String, Integer>> merged = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : fallback.entrySet()) {
            merged.put(entry.getKey(), new HashMap<>(entry.getValue()));
        }
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : overrides.entrySet()) {
            Map<String, Integer> routeBiases = merged.computeIfAbsent(entry.getKey(), ignored -> new HashMap<>());
            routeBiases.putAll(entry.getValue());
        }
        EnumMap<OpponentProfile, Map<String, Integer>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : merged.entrySet()) {
            copied.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }
        return Map.copyOf(copied);
    }

    private static Map<OpponentProfile, Map<String, List<String>>> mergeOpponentProfileContestCards(
            Map<OpponentProfile, Map<String, List<String>>> fallback,
            Map<OpponentProfile, Map<String, List<String>>> overrides) {
        EnumMap<OpponentProfile, Map<String, List<String>>> merged = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, List<String>>> entry : fallback.entrySet()) {
            merged.put(entry.getKey(), new HashMap<>(copyContestCards(entry.getValue())));
        }
        for (Map.Entry<OpponentProfile, Map<String, List<String>>> entry : overrides.entrySet()) {
            Map<String, List<String>> cards = merged.computeIfAbsent(entry.getKey(), ignored -> new HashMap<>());
            cards.putAll(copyContestCards(entry.getValue()));
        }
        EnumMap<OpponentProfile, Map<String, List<String>>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, List<String>>> entry : merged.entrySet()) {
            copied.put(entry.getKey(), copyContestCards(entry.getValue()));
        }
        return Map.copyOf(copied);
    }

    private static Map<OpponentProfile, Map<String, Integer>> mergeOpponentProfileResourceValues(
            Map<OpponentProfile, Map<String, Integer>> fallback,
            Map<OpponentProfile, Map<String, Integer>> overrides) {
        EnumMap<OpponentProfile, Map<String, Integer>> merged = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : fallback.entrySet()) {
            merged.put(entry.getKey(), new HashMap<>(entry.getValue()));
        }
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : overrides.entrySet()) {
            Map<String, Integer> values = merged.computeIfAbsent(entry.getKey(), ignored -> new HashMap<>());
            values.putAll(entry.getValue());
        }
        EnumMap<OpponentProfile, Map<String, Integer>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : merged.entrySet()) {
            copied.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }
        return Map.copyOf(copied);
    }

    private static Map<OpponentProfile, Map<String, Integer>> mergeOpponentProfileTaskBonuses(
            Map<OpponentProfile, Map<String, Integer>> fallback,
            Map<OpponentProfile, Map<String, Integer>> overrides) {
        EnumMap<OpponentProfile, Map<String, Integer>> merged = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : fallback.entrySet()) {
            merged.put(entry.getKey(), new HashMap<>(entry.getValue()));
        }
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : overrides.entrySet()) {
            Map<String, Integer> bonuses = merged.computeIfAbsent(entry.getKey(), ignored -> new HashMap<>());
            bonuses.putAll(entry.getValue());
        }
        EnumMap<OpponentProfile, Map<String, Integer>> copied = new EnumMap<>(OpponentProfile.class);
        for (Map.Entry<OpponentProfile, Map<String, Integer>> entry : merged.entrySet()) {
            copied.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }
        return Map.copyOf(copied);
    }

    private static Map<String, JSONObject> mergeProfiles(Map<String, JSONObject> fallback,
                                                         Map<String, JSONObject> overrides) {
        Map<String, JSONObject> merged = new HashMap<>(copyProfiles(fallback));
        merged.putAll(copyProfiles(overrides));
        return merged;
    }

    private static String routeKey(String routeType, String weatherType) {
        return normalize(routeType) + "#" + normalize(weatherType);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeProfile(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() ? "winrate" : normalized;
    }

    private static String normalizeNameHint(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static int clampStrength(int value) {
        return Math.max(0, Math.min(100, value));
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
