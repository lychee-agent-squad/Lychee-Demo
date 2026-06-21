package com.huawei.game.demo.official.tier.l5.strategy;

import com.huawei.game.demo.official.tier.l5.protocol.RoleActionCommand;
import java.util.List;

public record Decision(RoleActionCommand primaryAction, List<RoleActionCommand> actions, String reason) {
    public static Decision single(RoleActionCommand action, String reason) {
        return new Decision(action, List.of(action), reason);
    }
}
