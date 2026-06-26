package com.huawei.game.client.l5.strategy;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l5.config.L5StrategyConfig;
import com.huawei.game.client.l5.model.ActionCommand;
import com.huawei.game.client.l5.model.GameSnapshot;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class L5StrategyDecisionTest {
    @Test
    void avoidsWaterTaskWhenHeavyRainForecastThreatensWaterRoute() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startWithWeatherAndRoadChoices());
        snapshot.updateInquire(inquireAtStartWithTwoTasks());

        L5StrategyConfig config = L5StrategyConfig.defaults();
        ActionCommand action = new L5Strategy(config).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("MOVE");
        assertThat(action.getTargetNodeId()).isEqualTo("S03");
    }

    @Test
    void startsRequiredDockProcessBeforeServerRejectsMovement() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateInquire(inquireAtBoardNode());

        ActionCommand action = new ProcessPlanner().plan(snapshot, snapshot.getSelf(), L5StrategyConfig.defaults());

        assertThat(action).isNotNull();
        assertThat(action.getAction()).isEqualTo("dock");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
    }

    @Test
    void claimsCurrentHorseBeforeLeavingForReachableHorseTask() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForHorseTaskRoute());
        snapshot.updateInquire(inquireAtHorseResourceBeforeHorseTask());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
        assertThat(action.getResourceType()).isEqualTo("SHORT_HORSE");
    }

    @Test
    void claimsLocalHorseBeforeLeavingDockEvenWhenHorseTaskHasNotRefreshed() {
        GameSnapshot snapshot = new GameSnapshot(1002);
        snapshot.updateStart(startForDockHorseRoute());
        snapshot.updateInquire(inquireAtDockHorseBeforeHorseTaskRefresh());

        ActionCommand action = new L5Strategy(L5StrategyConfig.defaults()).decide(snapshot);

        assertThat(action.getAction()).isEqualTo("CLAIM_RESOURCE");
        assertThat(action.getTargetNodeId()).isEqualTo("S04");
        assertThat(action.getResourceType()).isEqualTo("SHORT_HORSE");
    }

    private JSONObject startWithWeatherAndRoadChoices() {
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S01", null, null),
                node("S02", null, null),
                node("S03", null, null),
                node("S15", "GATE", "VERIFY")));
        start.put("edges", array(
                edge("S01", "S02", "WATER", 1),
                edge("S02", "S15", "WATER", 1),
                edge("S01", "S03", "ROAD", 1),
                edge("S03", "S15", "ROAD", 2)));
        return start;
    }

    private JSONObject inquireAtStartWithTwoTasks() {
        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 10);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S01", 30),
                player(2002, "blue", "IDLE", "S01", 30)));
        inquire.put("nodes", array(
                node("S01", null, null),
                node("S02", null, null),
                node("S03", null, null),
                node("S15", "GATE", "VERIFY")));
        inquire.put("tasks", array(
                task("T_WATER", "S02", "WATER"),
                task("T_ROAD", "S03", "ROAD")));
        JSONObject weather = new JSONObject(true);
        weather.put("active", new JSONArray());
        weather.put("forecast", array(weather("W1", "HEAVY_RAIN", "WATER", 20, 80)));
        inquire.put("weather", weather);
        return inquire;
    }

    private JSONObject inquireAtBoardNode() {
        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 43);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S04", 30),
                player(2002, "blue", "IDLE", "S03", 30)));
        inquire.put("nodes", array(node("S04", "DOCK", "BOARD")));
        return inquire;
    }

    private JSONObject startForHorseTaskRoute() {
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S04", "DOCK", "BOARD"),
                node("S05", "WATER_STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S04", "S05", "WATER", 1),
                edge("S05", "S09", "WATER", 1),
                edge("S09", "S14", "ROAD", 2),
                edge("S14", "S15", "ROAD", 1)));
        return start;
    }

    private JSONObject startForDockHorseRoute() {
        JSONObject start = new JSONObject(true);
        start.put("nodes", array(
                node("S02", "CHECKPOINT", null),
                node("S03", "PASS", null),
                node("S04", "DOCK", "BOARD"),
                node("S05", "WATER_STATION", null),
                node("S08", "MOUNTAIN_PASS", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        start.put("edges", array(
                edge("S04", "S02", "ROAD", 1),
                edge("S02", "S03", "ROAD", 1),
                edge("S04", "S05", "WATER", 1),
                edge("S05", "S09", "WATER", 1),
                edge("S04", "S08", "MOUNTAIN", 2),
                edge("S09", "S14", "ROAD", 2),
                edge("S14", "S15", "ROAD", 1)));
        return start;
    }

    private JSONObject inquireAtHorseResourceBeforeHorseTask() {
        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 100);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S04", 30),
                player(2002, "blue", "IDLE", "S07", 30)));
        JSONObject current = node("S04", "DOCK", "BOARD");
        JSONObject stock = new JSONObject(true);
        stock.put("SHORT_HORSE", 1);
        current.put("resourceStock", stock);
        inquire.put("nodes", array(
                current,
                node("S05", "WATER_STATION", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        JSONObject task = task("T_HORSE", "S09", "WATER");
        task.put("taskTemplateId", "T06");
        task.put("processType", "WIN_HORSE_WINDOW");
        task.put("expireRound", 320);
        inquire.put("tasks", array(task));
        return inquire;
    }

    private JSONObject inquireAtDockHorseBeforeHorseTaskRefresh() {
        JSONObject inquire = new JSONObject(true);
        inquire.put("round", 78);
        inquire.put("phase", "NORMAL");
        inquire.put("players", array(
                player(1002, "green", "IDLE", "S04", 30),
                player(2002, "blue", "IDLE", "S03", 30)));
        JSONObject current = node("S04", "DOCK", "BOARD");
        JSONObject stock = new JSONObject(true);
        stock.put("SHORT_HORSE", 1);
        current.put("resourceStock", stock);
        inquire.put("nodes", array(
                node("S02", "CHECKPOINT", null),
                node("S03", "PASS", null),
                current,
                node("S05", "WATER_STATION", null),
                node("S08", "MOUNTAIN_PASS", null),
                node("S09", "STATION", null),
                node("S14", "GATE", "VERIFY"),
                node("S15", "FINISH", null)));
        inquire.put("tasks", array(
                task("T_ROAD", "S03", "ROAD"),
                task("T_MOUNTAIN", "S08", "MOUNTAIN")));
        return inquire;
    }

    private JSONObject node(String nodeId, String nodeType, String processType) {
        JSONObject node = new JSONObject(true);
        node.put("nodeId", nodeId);
        if (nodeType != null) {
            node.put("nodeType", nodeType);
        }
        if (processType != null) {
            node.put("processType", processType);
        }
        return node;
    }

    private JSONObject edge(String from, String to, String routeType, int distance) {
        JSONObject edge = new JSONObject(true);
        edge.put("fromNode", from);
        edge.put("toNode", to);
        edge.put("routeType", routeType);
        edge.put("distance", distance);
        edge.put("bidirectional", true);
        return edge;
    }

    private JSONObject player(int playerId, String teamId, String state, String currentNodeId, int taskScore) {
        JSONObject player = new JSONObject(true);
        player.put("playerId", playerId);
        player.put("teamId", teamId);
        player.put("state", state);
        player.put("currentNodeId", currentNodeId);
        player.put("freshness", 100.0D);
        player.put("goodFruit", 100);
        player.put("taskScore", taskScore);
        return player;
    }

    private JSONObject task(String taskId, String nodeId, String routeBucket) {
        JSONObject task = new JSONObject(true);
        task.put("taskId", taskId);
        task.put("nodeId", nodeId);
        task.put("score", 30);
        task.put("routeBucket", routeBucket);
        task.put("active", true);
        task.put("ownerPlayerId", 0);
        task.put("expireRound", 200);
        return task;
    }

    private JSONObject weather(String weatherId, String type, String region, int startRound, int durationRound) {
        JSONObject weather = new JSONObject(true);
        weather.put("weatherId", weatherId);
        weather.put("type", type);
        weather.put("region", region);
        weather.put("startRound", startRound);
        weather.put("durationRound", durationRound);
        return weather;
    }

    private JSONArray array(Object... values) {
        JSONArray array = new JSONArray();
        for (Object value : values) {
            array.add(value);
        }
        return array;
    }
}
