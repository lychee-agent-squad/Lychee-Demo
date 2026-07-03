package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

import java.util.List;

class WindowContestPlanner {
    private final RushPlanner rushPlanner;

    WindowContestPlanner(RushPlanner rushPlanner) {
        this.rushPlanner = rushPlanner;
    }

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config,
                       WindowObjectiveMemory windowMemory) {
        JSONObject contest = activeContestForSelf(snapshot, self);
        if (contest == null) {
            return null;
        }
        String card = chooseAffordableCard(contest, self, config, windowMemory);
        if (card == null) {
            card = "ABSTAIN";
        }
        ActionCommand action = ActionCommand.windowCard(contest.getString("contestId"), card);
        if (!"ABSTAIN".equals(card)
                && config.highValueContestTypes.contains(contest.getString("contestType"))
                && rushPlanner.shouldBindBreakOrder(snapshot, self, config, "WINDOW_CARD")) {
            action.withRushTactic("BREAK_ORDER");
        }
        return action;
    }

    boolean hasActiveContest(GameSnapshot snapshot, PlayerState self) {
        return activeContestForSelf(snapshot, self) != null;
    }

    private JSONObject activeContestForSelf(GameSnapshot snapshot, PlayerState self) {
        JSONObject best = null;
        int bestPriority = Integer.MIN_VALUE;
        for (JSONObject contest : snapshot.getContests()) {
            if (!isPlayableContest(contest)) {
                continue;
            }
            if (contest.getIntValue("redPlayerId") == self.getPlayerId()
                    || contest.getIntValue("bluePlayerId") == self.getPlayerId()
                    || contest.getIntValue("initiatorPlayerId") == self.getPlayerId()) {
                int priority = contestPriority(contest);
                if (best == null || priority > bestPriority) {
                    best = contest;
                    bestPriority = priority;
                }
            }
        }
        return best;
    }

    private int contestPriority(JSONObject contest) {
        String type = contest == null ? "" : contest.getString("contestType");
        if ("GATE".equals(type) || "PASS".equals(type)) {
            return 100;
        }
        if ("TASK".equals(type)) {
            return 90;
        }
        if ("DOCK".equals(type)) {
            return 80;
        }
        if ("RESOURCE".equals(type)) {
            return "FAST_HORSE".equals(contest.getString("resourceType")) ? 75 : 60;
        }
        if ("OBSTACLE".equals(type)) {
            return 55;
        }
        return 10;
    }

    private boolean isPlayableContest(JSONObject contest) {
        if (contest == null || contest.getBooleanValue("resolved")) {
            return false;
        }
        String contestId = upper(contest.getString("contestId"));
        if (contestId.startsWith("SUPPRESSED:")) {
            return false;
        }
        String status = upper(contest.getString("status"));
        if ("SUPPRESSED".equals(status)
                || "RESOLVED".equals(status)
                || "ENDED".equals(status)
                || "COMPLETED".equals(status)
                || "DRAW".equals(status)) {
            return false;
        }
        String winner = upper(contest.getString("winnerTeamId"));
        return winner.isEmpty() || "NONE".equals(winner) || "PENDING".equals(winner);
    }

    private String chooseAffordableCard(JSONObject contest, PlayerState self, L5StrategyConfig config,
                                        WindowObjectiveMemory windowMemory) {
        String counter = chooseCounterCardAgainstExpectedOpponent(contest, self, config, windowMemory);
        if (counter != null) {
            return counter;
        }
        List<String> cards = config.cardsFor(contest.getString("contestType"));
        int offset = rotatedOffset(contest, self, cards.size(), windowMemory);
        for (int i = 0; i < cards.size(); i++) {
            String card = cards.get((offset + i) % cards.size());
            if (canPay(card, self)) {
                return card;
            }
        }
        return null;
    }

    private String chooseCounterCardAgainstExpectedOpponent(JSONObject contest, PlayerState self,
                                                            L5StrategyConfig config,
                                                            WindowObjectiveMemory windowMemory) {
        if ("DOCK".equals(contest.getString("contestType")) && canPay("XIAN_GONG", self)) {
            return "XIAN_GONG";
        }
        if (shouldUsePermitCardForFastHorseContest(contest, self)) {
            return "YAN_DIE";
        }
        if (shouldUseSafeFreshTributeAgainstAntiCounter(contest, self)) {
            return "XIAN_GONG";
        }
        List<String> expectedCards = config.cardsFor(contest.getString("contestType"));
        if (expectedCards.isEmpty()) {
            return null;
        }
        int drawCount = windowMemory == null ? 0 : windowMemory.drawCount(contest);
        int opponentOffset = Math.floorMod(Math.max(1, contest.getIntValue("roundIndex")) + drawCount,
                expectedCards.size());
        String expectedOpponentCard = expectedCards.get(opponentOffset);
        for (String counter : countersFor(expectedOpponentCard)) {
            if (canPay(counter, self)) {
                return counter;
            }
        }
        return null;
    }

    private boolean shouldUsePermitCardForFastHorseContest(JSONObject contest, PlayerState self) {
        if (!"RESOURCE".equals(contest.getString("contestType"))
                || !"FAST_HORSE".equals(contest.getString("resourceType"))) {
            return false;
        }
        return canPay("YAN_DIE", self);
    }

    private boolean shouldUseSafeFreshTributeAgainstAntiCounter(JSONObject contest, PlayerState self) {
        String contestType = contest.getString("contestType");
        if (!"TASK".equals(contestType) && !"RESOURCE".equals(contestType)) {
            return false;
        }
        if (!canPay("XIAN_GONG", self)) {
            return false;
        }
        return !canPay("YAN_DIE", self) && !canPay("QIANG_XING", self);
    }

    private String[] countersFor(String card) {
        if ("BING_ZHENG".equals(card)) {
            return new String[]{"XIAN_GONG"};
        }
        if ("XIAN_GONG".equals(card)) {
            return new String[]{"QIANG_XING", "YAN_DIE"};
        }
        if ("QIANG_XING".equals(card)) {
            return new String[]{"YAN_DIE", "BING_ZHENG"};
        }
        if ("YAN_DIE".equals(card)) {
            return new String[]{"BING_ZHENG"};
        }
        return new String[0];
    }

    private int rotatedOffset(JSONObject contest, PlayerState self, int cardCount, WindowObjectiveMemory windowMemory) {
        if (cardCount <= 0) {
            return 0;
        }
        int drawCount = windowMemory == null ? 0 : windowMemory.drawCount(contest);
        int roundIndex = Math.max(1, contest.getIntValue("roundIndex"));
        return Math.floorMod(drawCount + roundIndex - 1, cardCount);
    }

    private boolean canPay(String card, PlayerState self) {
        if ("YAN_DIE".equals(card)) {
            return self.hasResource("PASS_TOKEN") || self.hasResource("OFFICIAL_PERMIT");
        }
        if ("QIANG_XING".equals(card)) {
            return self.hasResource("FAST_HORSE")
                    || self.hasResource("SHORT_HORSE")
                    || self.hasAnyBuff("RUSH_SPEED", "FAST_HORSE", "SHORT_HORSE");
        }
        if ("XIAN_GONG".equals(card)) {
            return self.getFreshness() >= 80.0D && self.getGoodFruit() >= 1;
        }
        if ("BING_ZHENG".equals(card)) {
            return self.getGuardActionPoint() >= 1;
        }
        return false;
    }

    private String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase();
    }
}

