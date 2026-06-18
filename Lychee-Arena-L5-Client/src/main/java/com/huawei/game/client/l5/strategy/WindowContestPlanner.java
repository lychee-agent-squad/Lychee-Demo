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
        for (JSONObject contest : snapshot.getContests()) {
            if (contest.getBooleanValue("resolved")) {
                continue;
            }
            if (contest.getIntValue("redPlayerId") == self.getPlayerId()
                    || contest.getIntValue("bluePlayerId") == self.getPlayerId()
                    || contest.getIntValue("initiatorPlayerId") == self.getPlayerId()) {
                return contest;
            }
        }
        return null;
    }

    private String chooseAffordableCard(JSONObject contest, PlayerState self, L5StrategyConfig config,
                                        WindowObjectiveMemory windowMemory) {
        String counter = chooseCounterCardAgainstExpectedBlue(contest, self, config);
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

    private String chooseCounterCardAgainstExpectedBlue(JSONObject contest, PlayerState self, L5StrategyConfig config) {
        if (!"RED".equals(self.getTeamId())) {
            return null;
        }
        if (shouldUsePermitCardAgainstBlueFreshTribute(contest, self)) {
            return "YAN_DIE";
        }
        if (shouldUseSafeFreshTributeAgainstBlueAntiCounter(contest, self)) {
            return "XIAN_GONG";
        }
        List<String> blueCards = config.cardsFor(contest.getString("contestType"));
        if (blueCards.isEmpty()) {
            return null;
        }
        int blueOffset = Math.floorMod(Math.max(1, contest.getIntValue("roundIndex")), blueCards.size());
        String expectedBlueCard = blueCards.get(blueOffset);
        for (String counter : countersFor(expectedBlueCard)) {
            if (canPay(counter, self)) {
                return counter;
            }
        }
        return null;
    }

    private boolean shouldUsePermitCardAgainstBlueFreshTribute(JSONObject contest, PlayerState self) {
        if (!"RESOURCE".equals(contest.getString("contestType"))
                || !"S07".equals(contest.getString("targetNodeId"))
                || !"FAST_HORSE".equals(contest.getString("resourceType"))) {
            return false;
        }
        return canPay("YAN_DIE", self);
    }

    private boolean shouldUseSafeFreshTributeAgainstBlueAntiCounter(JSONObject contest, PlayerState self) {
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
        int teamOffset = "BLUE".equals(self.getTeamId()) ? 1 : 0;
        return Math.floorMod(drawCount + roundIndex - 1 + teamOffset, cardCount);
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
}
