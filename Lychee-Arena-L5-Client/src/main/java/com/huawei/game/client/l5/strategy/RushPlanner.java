package com.huawei.game.client.l5.strategy;

import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

class RushPlanner {
    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (!isRushAvailable(snapshot, self, config)) {
            return null;
        }
        if (self.getFreshness() <= config.rushProtectFreshnessThreshold && self.getGoodFruit() >= 1) {
            return ActionCommand.rushProtect();
        }
        if (self.getGoodFruit() >= 2
                && self.getFreshness() >= config.rushSpeedFreshnessFloor
                && !self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED")) {
            return ActionCommand.rushSpeed();
        }
        return null;
    }

    ActionCommand planClosureBoost(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        if (!isRushAvailable(snapshot, self, config)) {
            return null;
        }
        if (shouldUseHighScoreClosureSpeed(self)) {
            return ActionCommand.rushSpeed();
        }
        if (shouldUseClosureProtect(self)) {
            return ActionCommand.rushProtect();
        }
        return null;
    }

    boolean shouldBindBreakOrder(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config, String bindAction) {
        if (!isRushAvailable(snapshot, self, config) || !self.isBreakOrderReady()) {
            return false;
        }
        if (!"BREAK_GUARD".equals(bindAction)
                && !"WINDOW_CARD".equals(bindAction)
                && !"VERIFY_GATE".equals(bindAction)) {
            return false;
        }
        return self.getGoodFruit() >= 1 || self.getBadFruit() >= 2;
    }

    private boolean shouldUseHighScoreClosureSpeed(PlayerState self) {
        return self.getTaskScore() >= 90
                && !self.isVerified()
                && self.getGoodFruit() >= 2
                && self.getFreshness() >= 60.0D
                && !self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED");
    }

    private boolean shouldUseClosureProtect(PlayerState self) {
        return self.getTaskScore() >= 50
                && !self.isVerified()
                && self.getGoodFruit() >= 1
                && self.getFreshness() <= 68.0D
                && !self.hasAnyBuff("RUSH_PROTECT");
    }

    private boolean isRushAvailable(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        return snapshot.isRushPhase() && self.getRushTacticUsedCount() == 0;
    }
}

