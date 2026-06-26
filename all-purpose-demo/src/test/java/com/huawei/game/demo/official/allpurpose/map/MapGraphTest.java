package com.huawei.game.demo.official.allpurpose.map;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MapGraphTest {
    @Test
    void usesLatestServerRouteCostMultipliers() {
        MapGraph graph = new MapGraph();
        graph.addEdges(JSON.parseArray("""
                [
                  {"fromNodeId":"A","toNodeId":"ROAD","routeType":"ROAD","distance":100},
                  {"fromNodeId":"A","toNodeId":"OFFICIAL","routeType":"OFFICIAL_ROAD","distance":100},
                  {"fromNodeId":"A","toNodeId":"WATER","routeType":"WATER","distance":100},
                  {"fromNodeId":"A","toNodeId":"MOUNTAIN","routeType":"MOUNTAIN","distance":100},
                  {"fromNodeId":"A","toNodeId":"BRANCH","routeType":"BRANCH","distance":100},
                  {"fromNodeId":"A","toNodeId":"PALACE","routeType":"PALACE_ROAD","distance":100}
                ]
                """));

        assertThat(graph.distance("A", "ROAD", Set.of())).hasValue(138);
        assertThat(graph.distance("A", "OFFICIAL", Set.of())).hasValue(138);
        assertThat(graph.distance("A", "WATER", Set.of())).hasValue(125);
        assertThat(graph.distance("A", "MOUNTAIN", Set.of())).hasValue(178);
        assertThat(graph.distance("A", "BRANCH", Set.of())).hasValue(155);
        assertThat(graph.distance("A", "PALACE", Set.of())).hasValue(138);
    }

    @Test
    void distanceAllowingBlockedKeepsDownstreamObstacleRoutesReachableWithPenalty() {
        MapGraph graph = new MapGraph();
        graph.addEdges(JSON.parseArray("""
                [
                  {"fromNodeId":"A","toNodeId":"B","routeType":"ROAD","distance":10},
                  {"fromNodeId":"B","toNodeId":"C","routeType":"ROAD","distance":10}
                ]
                """));
        graph.updateBlockedNodes(JSON.parseArray("""
                [
                  {"nodeId":"B","hasObstacle":true}
                ]
                """));

        OptionalInt distanceAllowingBlocked = graph.distanceAllowingBlocked("A", "C", Set.of());

        assertThat(graph.distance("A", "C", Set.of())).isEmpty();
        assertThat(distanceAllowingBlocked).isPresent();
        assertThat(distanceAllowingBlocked.getAsInt()).isGreaterThan(10_000);
    }
}
