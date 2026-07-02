package com.huawei.game.client.l4.strategy;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l4.config.L4StrategyConfig;
import com.huawei.game.client.l4.model.GameSnapshot;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RoutePlannerOptimizationTest {
    @Test
    void keepsForwardTaskTargetAfterDiscountMilestoneUntilConfiguredTaskGoal() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(start(
                nodes("S09", "S10", "S14", "S15"),
                edges(edge("S09", "S10", "ROAD", 10),
                        edge("S10", "S14", "ROAD", 10),
                        edge("S14", "S15", "ROAD", 10))));
        snapshot.updateInquire(inquire("S09", 90,
                tasks(task("T_FORWARD", "S10", 30, "ROAD")),
                nodes("S09", "S10", "S14", "S15")));

        L4StrategyConfig config = tunedConfig();
        String target = new RoutePlanner(new TaskPlanner()).chooseTarget(
                snapshot, snapshot.getSelf(), config, new WindowObjectiveMemory());

        assertThat(target).isEqualTo("S10");
    }

    @Test
    void prefersLowDetourRouteTaskOverStaticRoadBucketBias() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        snapshot.updateStart(start(
                nodes("S01", "S02", "S03", "S14", "S15"),
                edges(edge("S01", "S02", "WATER", 10),
                        edge("S02", "S14", "WATER", 10),
                        edge("S01", "S03", "ROAD", 150),
                        edge("S03", "S14", "ROAD", 150),
                        edge("S14", "S15", "ROAD", 10))));
        snapshot.updateInquire(inquire("S01", 0,
                tasks(task("T_WATER_DIRECT", "S02", 30, "WATER"),
                        task("T_ROAD_DETOUR", "S03", 30, "ROAD")),
                nodes("S01", "S02", "S03", "S14", "S15")));

        L4StrategyConfig config = tunedConfig();
        String target = new RoutePlanner(new TaskPlanner()).chooseTarget(
                snapshot, snapshot.getSelf(), config, new WindowObjectiveMemory());

        assertThat(target).isEqualTo("S02");
    }

    @Test
    void valuesHorseResourceByRemainingDeliveryRouteSavings() {
        GameSnapshot snapshot = new GameSnapshot(2002);
        JSONObject horseNode = node("S_HORSE");
        JSONObject stock = new JSONObject(true);
        stock.put("FAST_HORSE", 1);
        horseNode.put("resourceStock", stock);
        JSONObject start = start(
                array(node("S01"), horseNode, gate(), finish()),
                edges(edge("S01", "S14", "ROAD", 600),
                        edge("S01", "S_HORSE", "ROAD", 100),
                        edge("S_HORSE", "S14", "ROAD", 600),
                        edge("S14", "S15", "ROAD", 10)));
        start.put("durationRound", 1600);
        snapshot.updateStart(start);
        JSONObject inquire = inquire("S01", 0,
                tasks(),
                array(node("S01"), horseNode, gate(), finish()));
        inquire.put("durationRound", 1600);
        snapshot.updateInquire(inquire);

        L4StrategyConfig config = tunedConfig();
        String target = new RoutePlanner(new TaskPlanner()).chooseTarget(
                snapshot, snapshot.getSelf(), config, new WindowObjectiveMemory());

        assertThat(target).isEqualTo("S_HORSE");
    }

    private L4StrategyConfig tunedConfig() {
        L4StrategyConfig config = L4StrategyConfig.defaults();
        config.gateNodeId = "S14";
        config.terminalNodeId = "S15";
        config.minTaskScoreBeforeDeliveryClosure = 60;
        config.targetTaskScoreBeforeDelivery = 180;
        config.maxObjectiveDetourCost = 700;
        return config;
    }

    private JSONObject start(JSONArray nodes, JSONArray edges) {
        JSONObject start = new JSONObject(true);
        start.put("matchId", "match_optimization");
        start.put("durationRound", 600);
        start.put("nodes", nodes);
        start.put("edges", edges);
        return start;
    }

    private JSONObject inquire(String currentNodeId, int taskScore, JSONArray tasks, JSONArray nodes) {
        JSONObject inquire = new JSONObject(true);
        inquire.put("matchId", "match_optimization");
        inquire.put("round", 120);
        inquire.put("durationRound", 600);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(player(currentNodeId, taskScore)));
        inquire.put("tasks", tasks);
        inquire.put("nodes", nodes);
        return inquire;
    }

    private JSONObject player(String currentNodeId, int taskScore) {
        JSONObject player = new JSONObject(true);
        player.put("playerId", 2002);
        player.put("teamId", "BLUE");
        player.put("state", "IDLE");
        player.put("currentNodeId", currentNodeId);
        player.put("verified", false);
        player.put("delivered", false);
        player.put("freshness", 100.0D);
        player.put("goodFruit", 100);
        player.put("badFruit", 0);
        player.put("taskScore", taskScore);
        player.put("resources", new JSONObject(true));
        player.put("buffs", new JSONArray());
        return player;
    }

    private JSONObject task(String taskId, String nodeId, int score, String routeBucket) {
        JSONObject task = new JSONObject(true);
        task.put("taskId", taskId);
        task.put("nodeId", nodeId);
        task.put("score", score);
        task.put("routeBucket", routeBucket);
        task.put("active", true);
        task.put("completed", false);
        task.put("failed", false);
        task.put("ownerPlayerId", 0);
        task.put("expireRound", 500);
        return task;
    }

    private JSONArray nodes(String... nodeIds) {
        JSONArray nodes = new JSONArray();
        for (String nodeId : nodeIds) {
            if ("S14".equals(nodeId)) {
                nodes.add(gate());
            } else if ("S15".equals(nodeId)) {
                nodes.add(finish());
            } else {
                nodes.add(node(nodeId));
            }
        }
        return nodes;
    }

    private JSONObject node(String nodeId) {
        JSONObject node = new JSONObject(true);
        node.put("nodeId", nodeId);
        return node;
    }

    private JSONObject gate() {
        JSONObject node = node("S14");
        node.put("nodeType", "GATE");
        node.put("processType", "VERIFY");
        node.put("processRound", 6);
        return node;
    }

    private JSONObject finish() {
        JSONObject node = node("S15");
        node.put("nodeType", "FINISH");
        node.put("terminal", true);
        return node;
    }

    private JSONObject edge(String from, String to, String routeType, int distance) {
        JSONObject edge = new JSONObject(true);
        edge.put("edgeId", from + "_" + to);
        edge.put("fromNode", from);
        edge.put("toNode", to);
        edge.put("routeType", routeType);
        edge.put("distance", distance);
        edge.put("bidirectional", true);
        return edge;
    }

    private JSONArray edges(JSONObject... edges) {
        return array((Object[]) edges);
    }

    private JSONArray tasks(JSONObject... tasks) {
        return array((Object[]) tasks);
    }

    private JSONArray array(Object... values) {
        JSONArray array = new JSONArray();
        for (Object value : values) {
            array.add(value);
        }
        return array;
    }
}
