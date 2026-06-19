package com.huawei.game.demo.official.tier.l4.map;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class MapGraphTest {
    @Test
    void choosesNextHopByWeightedDistance() {
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S01", "S02", 5);
        graph.addBidirectionalEdge("S02", "S14", 5);
        graph.addBidirectionalEdge("S01", "S03", 3);
        graph.addBidirectionalEdge("S03", "S14", 20);

        assertThat(graph.nextHop("S01", "S14", Map.of())).contains("S02");
    }

    @Test
    void canApplyDynamicNodePenaltyToAvoidBlockedRoutes() {
        MapGraph graph = new MapGraph();
        graph.addBidirectionalEdge("S01", "S02", 5);
        graph.addBidirectionalEdge("S02", "S14", 5);
        graph.addBidirectionalEdge("S01", "S03", 8);
        graph.addBidirectionalEdge("S03", "S14", 8);

        assertThat(graph.nextHop("S01", "S14", Map.of("S02", 30))).contains("S03");
    }
}
