package com.huawei.game.demo.official.allpurpose.strategy;

public final class StrategyTuning {
    private static final int DEFAULT_RESOURCE_CONTROL_INTENT_BIAS = 16;
    private static final int DEFAULT_TASK_CAP_PUSH_INTENT_BIAS = 21;
    private static final int DEFAULT_FAST_DELIVERY_INTENT_BIAS = 22;
    private static final int DEFAULT_FRESH_DELIVERY_INTENT_BIAS = 20;
    private static final int DEFAULT_GUARD_PRESSURE_INTENT_BIAS = 14;
    private static final int DEFAULT_CONTEST_DOMINANCE_INTENT_BIAS = 18;
    private static final int DEFAULT_RUSH_COMEBACK_INTENT_BIAS = 28;
    private static final int DEFAULT_LEAD_PROTECT_INTENT_BIAS = 30;
    private static final int DEFAULT_BOUNTY_CHASE_INTENT_BIAS = 12;
    private static final int PROACTIVE_GUARD_TASK_LEAD_THRESHOLD = 60;

    private final AllPurposeStrategyTables strategyTables;

    public StrategyTuning(AllPurposeStrategyTables strategyTables) {
        this.strategyTables = strategyTables;
    }

    public int taskCapPushIntentAdjustment() {
        return taskCapPushIntentAdjustment(null);
    }

    public int taskCapPushIntentAdjustment(OpponentProfile opponentProfile) {
        return strategyTables.intentBiasFor(opponentProfile, StrategyIntent.TASK_CAP_PUSH)
                - DEFAULT_TASK_CAP_PUSH_INTENT_BIAS;
    }

    public int resourceControlIntentAdjustment() {
        return resourceControlIntentAdjustment(null);
    }

    public int resourceControlIntentAdjustment(OpponentProfile opponentProfile) {
        return strategyTables.intentBiasFor(opponentProfile, StrategyIntent.RESOURCE_CONTROL)
                - DEFAULT_RESOURCE_CONTROL_INTENT_BIAS;
    }

    public int fastDeliveryIntentAdjustment() {
        return strategyTables.intentBias(StrategyIntent.FAST_DELIVERY) - DEFAULT_FAST_DELIVERY_INTENT_BIAS;
    }

    public int freshDeliveryIntentAdjustment() {
        return strategyTables.intentBias(StrategyIntent.FRESH_DELIVERY) - DEFAULT_FRESH_DELIVERY_INTENT_BIAS;
    }

    public int guardPressureIntentAdjustment() {
        return guardPressureIntentAdjustment(null);
    }

    public int guardPressureIntentAdjustment(OpponentProfile opponentProfile) {
        return strategyTables.intentBiasFor(opponentProfile, StrategyIntent.GUARD_PRESSURE)
                - DEFAULT_GUARD_PRESSURE_INTENT_BIAS;
    }

    public int contestDominanceIntentAdjustment() {
        return contestDominanceIntentAdjustment(null);
    }

    public int contestDominanceIntentAdjustment(OpponentProfile opponentProfile) {
        return strategyTables.intentBiasFor(opponentProfile, StrategyIntent.CONTEST_DOMINANCE)
                - DEFAULT_CONTEST_DOMINANCE_INTENT_BIAS;
    }

    public int rushComebackIntentAdjustment() {
        return rushComebackIntentAdjustment(null);
    }

    public int rushComebackIntentAdjustment(OpponentProfile opponentProfile) {
        return strategyTables.intentBiasFor(opponentProfile, StrategyIntent.RUSH_COMEBACK)
                - DEFAULT_RUSH_COMEBACK_INTENT_BIAS;
    }

    public int leadProtectIntentAdjustment() {
        return leadProtectIntentAdjustment(null);
    }

    public int leadProtectIntentAdjustment(OpponentProfile opponentProfile) {
        return strategyTables.intentBiasFor(opponentProfile, StrategyIntent.LEAD_PROTECT)
                - DEFAULT_LEAD_PROTECT_INTENT_BIAS;
    }

    public int bountyChaseIntentAdjustment() {
        return bountyChaseIntentAdjustment(null);
    }

    public int bountyChaseIntentAdjustment(OpponentProfile opponentProfile) {
        return strategyTables.intentBiasFor(opponentProfile, StrategyIntent.BOUNTY_CHASE)
                - DEFAULT_BOUNTY_CHASE_INTENT_BIAS;
    }

    public int rushComebackAdjustedClockRound(boolean likelyBehind) {
        return rushComebackAdjustedClockRound(likelyBehind, null);
    }

    public int rushComebackAdjustedClockRound(boolean likelyBehind, OpponentProfile opponentProfile) {
        int base = strategyTables.threshold("rushDeliveryClockRound", 180);
        return likelyBehind ? Math.max(0, base - rushComebackIntentAdjustment(opponentProfile)) : base;
    }

    public int rushComebackAdjustedDistanceCost(boolean likelyBehind) {
        return rushComebackAdjustedDistanceCost(likelyBehind, null);
    }

    public int rushComebackAdjustedDistanceCost(boolean likelyBehind, OpponentProfile opponentProfile) {
        int base = strategyTables.threshold("rushDeliveryDistanceCost", 20);
        return likelyBehind ? Math.max(1, base - rushComebackIntentAdjustment(opponentProfile) / 6) : base;
    }

    public int bountyDetourBudget(OpponentProfile opponentProfile) {
        return Math.max(0, strategyTables.thresholdFor(opponentProfile, "bountyDetourBudget", 6)
                + bountyChaseIntentAdjustment(opponentProfile) / 4
                - Math.max(0, fastDeliveryIntentAdjustment() / 5));
    }

    public int guardPressureAdjustedThreshold(String thresholdName, int fallbackValue) {
        return guardPressureAdjustedThreshold(null, thresholdName, fallbackValue);
    }

    public int guardPressureAdjustedThreshold(OpponentProfile opponentProfile, String thresholdName,
                                              int fallbackValue) {
        return Math.max(0, strategyTables.threshold(thresholdName, fallbackValue)
                + guardPressureIntentAdjustment(opponentProfile) / 3);
    }

    public int guardPressureTempoSkipThreshold() {
        return guardPressureTempoSkipThreshold(null);
    }

    public int guardPressureTempoSkipThreshold(OpponentProfile opponentProfile) {
        return Math.max(0, strategyTables.threshold("proactiveGuardTaskLeadThreshold",
                PROACTIVE_GUARD_TASK_LEAD_THRESHOLD) + guardPressureIntentAdjustment(opponentProfile) / 2);
    }

    public double freshDeliveryAdjustedThreshold(String thresholdName, int fallbackValue) {
        double adjusted = strategyTables.threshold(thresholdName, fallbackValue)
                + freshDeliveryIntentAdjustment() / 5.0D;
        return Math.max(0.0D, Math.min(100.0D, adjusted));
    }

    public int resourceControlAdjustedValue(String resourceType) {
        return resourceControlAdjustedValue(resourceType, null);
    }

    public int resourceControlAdjustedValue(String resourceType, OpponentProfile opponentProfile) {
        return Math.max(0, strategyTables.resourceValueFor(opponentProfile, resourceType)
                + resourceControlIntentAdjustment(opponentProfile));
    }
}
