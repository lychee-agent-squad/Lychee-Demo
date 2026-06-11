package com.huawei.game.client.l3.strategy;

import com.huawei.game.client.l3.model.ActionCommand;
import com.huawei.game.client.l3.model.GameSnapshot;

public interface ClientStrategy {
    ActionCommand decide(GameSnapshot snapshot);
}
