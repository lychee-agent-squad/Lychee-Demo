package com.huawei.game.client.l5.strategy;

import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.config.L5StrategyConfigLoader;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

public class L5Strategy implements ClientStrategy {
    private final L5StrategyConfig config;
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

    public L5Strategy() {
        this(L5StrategyConfigLoader.loadDefault());
    }

    public L5Strategy(L5StrategyConfig config) {
        this.config = config == null ? L5StrategyConfig.defaults() : config;
    }

    @Override
    public ActionCommand decide(GameSnapshot snapshot) {
        PlayerState self = snapshot.getSelf();
        if (self == null || self.isRetired() || self.isDelivered()) {
            return ActionCommand.waitAction();
        }
        windowMemory.observe(snapshot);

        ActionCommand windowAction = windowContestPlanner.plan(snapshot, self, config, windowMemory);
        ActionCommand mainAction = windowAction == null
                ? mainConvoyPlanner.plan(snapshot, self, config, windowMemory)
                : ActionCommand.waitAction();
        ActionCommand squadAction = windowAction == null ? squadPlanner.plan(snapshot, self, config) : null;

        if (squadAction != null) {
            mainAction.withSupplemental(squadAction);
        }
        if (windowAction != null) {
            mainAction.withSupplemental(windowAction);
        }
        return mainAction;
    }
}
