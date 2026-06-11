package com.huawei.game.client.l4.strategy;

import com.huawei.game.client.l4.model.ActionCommand;
import com.huawei.game.client.l4.model.GameSnapshot;

public interface ClientStrategy {
    ActionCommand decide(GameSnapshot snapshot);
}
