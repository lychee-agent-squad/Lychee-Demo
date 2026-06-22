package com.huawei.game.client.l4.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l4.config.L4StrategyConfig;
import com.huawei.game.client.l4.config.L4StrategyConfigLoader;
import com.huawei.game.client.l4.model.ActionCommand;
import com.huawei.game.client.l4.model.GameSnapshot;
import com.huawei.game.client.l4.model.PlayerState;

public class L4Strategy implements ClientStrategy {
    private static final String CONTEST_NODE_ID = "S09";
    private static final String CONTEST_RESOURCE = "FAST_HORSE";
    private static final int CONTEST_START_ROUND = 180;
    private static final int CONTEST_END_ROUND = 300;

    private final L4StrategyConfig config;
    private final RushPlanner rushPlanner = new RushPlanner();
    private final ResourcePlanner resourcePlanner = new ResourcePlanner();
    private final TaskPlanner taskPlanner = new TaskPlanner();
    private final ProcessPlanner processPlanner = new ProcessPlanner();
    private final GuardPlanner guardPlanner = new GuardPlanner(rushPlanner);
    private final RoutePlanner routePlanner = new RoutePlanner(taskPlanner);
    private final SquadPlanner squadPlanner = new SquadPlanner();
    private final WindowContestPlanner windowContestPlanner = new WindowContestPlanner(rushPlanner);
    private final WindowObjectiveMemory windowMemory = new WindowObjectiveMemory();
    private final MainConvoyPlanner mainConvoyPlanner = new MainConvoyPlanner(
            resourcePlanner, taskPlanner, processPlanner, rushPlanner, guardPlanner, routePlanner);

    public L4Strategy() {
        this(L4StrategyConfigLoader.loadDefault());
    }

    public L4Strategy(L4StrategyConfig config) {
        this.config = config == null ? L4StrategyConfig.defaults() : config;
    }

    @Override
    public ActionCommand decide(GameSnapshot snapshot) {
        PlayerState self = snapshot.getSelf();
        if (self == null || self.isRetired() || self.isDelivered()) {
            return ActionCommand.waitAction();
        }
        windowMemory.observe(snapshot);

        ActionCommand windowAction = windowContestPlanner.plan(snapshot, self, config, windowMemory);
        ActionCommand contestAction = windowAction == null ? planS09ResourceContest(snapshot, self) : null;
        ActionCommand mainAction = windowAction == null
                ? contestAction == null ? mainConvoyPlanner.plan(snapshot, self, config, windowMemory) : contestAction
                : ActionCommand.waitAction();
        ActionCommand squadAction = windowAction == null && contestAction == null
                ? squadPlanner.plan(snapshot, self, config)
                : null;

        if (squadAction != null) {
            mainAction.withSupplemental(squadAction);
        }
        if (windowAction != null) {
            mainAction.withSupplemental(windowAction);
        }
        return mainAction;
    }

    private ActionCommand planS09ResourceContest(GameSnapshot snapshot, PlayerState self) {
        if (!shouldCoordinateS09Contest(snapshot, self)) {
            return null;
        }
        PlayerState opponent = snapshot.getOpponent();
        if (CONTEST_NODE_ID.equals(opponent.getCurrentNodeId())) {
            return ActionCommand.claimResource(CONTEST_NODE_ID, CONTEST_RESOURCE);
        }
        if (CONTEST_NODE_ID.equals(opponent.getNextNodeId())) {
            return ActionCommand.waitAction();
        }
        return null;
    }

    private boolean shouldCoordinateS09Contest(GameSnapshot snapshot, PlayerState self) {
        if (snapshot.getRound() < CONTEST_START_ROUND || snapshot.getRound() > CONTEST_END_ROUND) {
            return false;
        }
        if (self.isBusy() || self.isVerified() || self.isDelivered() || self.isRetired()) {
            return false;
        }
        if (!CONTEST_NODE_ID.equals(self.getCurrentNodeId()) || self.hasResource(CONTEST_RESOURCE)) {
            return false;
        }
        if (windowMemory.shouldAvoidResource(CONTEST_NODE_ID, CONTEST_RESOURCE)) {
            return false;
        }
        PlayerState opponent = snapshot.getOpponent();
        if (opponent == null || opponent.isBusy() || opponent.isDelivered() || opponent.isRetired()) {
            return false;
        }
        JSONObject node = snapshot.node(CONTEST_NODE_ID);
        JSONObject stock = node == null ? null : node.getJSONObject("resourceStock");
        return stock != null && stock.getIntValue(CONTEST_RESOURCE) > 0;
    }
}
