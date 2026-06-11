package com.huawei.game.client.l5.strategy;

import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;

public interface ClientStrategy {
    ActionCommand decide(GameSnapshot snapshot);
}
