package com.huawei.game.client.l3.strategy;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l3.model.ActionCommand;
import com.huawei.game.client.l3.model.GameSnapshot;
import com.huawei.game.client.l3.model.PlayerState;

public class L3Strategy implements ClientStrategy {
    private static final String GATE_NODE_ID = "S14";
    private static final String TERMINAL_NODE_ID = "S15";

    @Override
    public ActionCommand decide(GameSnapshot snapshot) {
        PlayerState self = snapshot.getSelf();
        if (self == null || self.isRetired() || self.isDelivered()) {
            return ActionCommand.waitAction();
        }
        if (self.isBusy()) {
            return ActionCommand.waitAction();
        }
        if (self.getNextNodeId() != null && !self.getNextNodeId().trim().isEmpty()) {
            return ActionCommand.move(self.getNextNodeId());
        }
        if (self.hasResource("ICE_BOX") && self.getFreshness() < 75.0D) {
            return ActionCommand.useResource("ICE_BOX");
        }
        if (!self.hasAnyBuff("FAST_HORSE", "SHORT_HORSE", "RUSH_SPEED")) {
            if (self.hasResource("FAST_HORSE")) {
                return ActionCommand.useResource("FAST_HORSE");
            }
            if (self.hasResource("SHORT_HORSE")) {
                return ActionCommand.useResource("SHORT_HORSE");
            }
        }
        if (GATE_NODE_ID.equals(self.getCurrentNodeId()) && !self.isVerified()) {
            return ActionCommand.verifyGate(GATE_NODE_ID);
        }
        if (TERMINAL_NODE_ID.equals(self.getCurrentNodeId()) && self.isVerified()) {
            return ActionCommand.deliver();
        }
        String target = self.isVerified() ? TERMINAL_NODE_ID : GATE_NODE_ID;
        String nextHop = snapshot.nextHop(self.getCurrentNodeId(), target);
        if (nextHop != null) {
            if (hasObstacle(snapshot, nextHop)) {
                return ActionCommand.clear(nextHop);
            }
            return ActionCommand.move(nextHop);
        }
        return ActionCommand.waitAction();
    }

    private boolean hasObstacle(GameSnapshot snapshot, String nodeId) {
        JSONObject node = snapshot.getNodes().get(nodeId);
        return node != null && node.getBooleanValue("hasObstacle");
    }
}
