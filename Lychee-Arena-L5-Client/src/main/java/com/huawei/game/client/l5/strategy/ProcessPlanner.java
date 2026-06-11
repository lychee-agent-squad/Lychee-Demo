package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import com.huawei.game.client.l5.model.PlayerState;

import java.util.HashSet;
import java.util.Set;

class ProcessPlanner {
    private final Set<String> submittedProcesses = new HashSet<>();

    ActionCommand plan(GameSnapshot snapshot, PlayerState self, L5StrategyConfig config) {
        JSONObject node = snapshot.node(self.getCurrentNodeId());
        if (node == null) {
            return null;
        }
        String processType = node.getString("processType");
        if (processType == null || processType.trim().isEmpty()) {
            return null;
        }
        if ("VERIFY".equals(processType)) {
            return null;
        }
        String processKey = self.getCurrentNodeId() + ":" + processType;
        if (submittedProcesses.contains(processKey)) {
            return null;
        }
        if ("BOARD".equals(processType)) {
            submittedProcesses.add(processKey);
            return ActionCommand.dock(self.getCurrentNodeId());
        }
        if (config.dockProcessTypes.contains(processType) || config.normalProcessTypes.contains(processType)) {
            submittedProcesses.add(processKey);
            return ActionCommand.process(self.getCurrentNodeId());
        }
        return null;
    }
}
