package com.huawei.game.demo.official.d14.strategy;

import com.huawei.game.demo.official.d14.protocol.RoleActionCommand;
import com.huawei.game.demo.official.d14.world.Memory;
import com.huawei.game.demo.official.d14.world.World;
import java.util.ArrayList;
import java.util.List;

/** 每个 demo 的策略大脑只需实现这个接口；公共安全行为由 SafetyNet 兜底。 */
public interface Strategy {
    /** 在 SafetyNet 没有强制动作时，决定本回合主动作。 */
    RoleActionCommand chooseMain(World world, Memory memory);

    /** 同一回合的附加动作（窗口出牌、小队派遣等）。默认无。 */
    default List<RoleActionCommand> extras(World world, Memory memory, RoleActionCommand main) {
        return new ArrayList<>();
    }
}
