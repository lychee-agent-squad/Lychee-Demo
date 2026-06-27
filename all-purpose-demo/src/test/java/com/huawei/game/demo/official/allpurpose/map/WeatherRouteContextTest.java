package com.huawei.game.demo.official.allpurpose.map;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.allpurpose.strategy.AllPurposeStrategyTables;
import com.huawei.game.demo.official.allpurpose.strategy.OpponentProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class WeatherRouteContextTest {
    @Test
    void derivesPenalizedRouteTypesFromActiveAndForecastWeather() {
        JSONObject weather = JSON.parseObject("""
                {
                  "active": [
                    {"type": "HEAVY_RAIN", "region": "ROAD"}
                  ],
                  "forecast": [
                    {"type": "CLEAR", "region": "MOUNTAIN"}
                  ]
                }
                """);

        WeatherRouteContext context = WeatherRouteContext.from(weather, AllPurposeStrategyTables.loadDefault(),
                OpponentProfile.UNKNOWN);

        assertThat(context.penalizedRouteTypes()).containsExactlyInAnyOrder("WATER", "MOUNTAIN");
    }

    @Test
    void resolvesRouteBiasesAgainstWeatherAndCanonicalRoadTypes() throws Exception {
        Path tuningFile = Files.createTempFile("all-purpose-route-weather", ".json");
        Files.writeString(tuningFile, """
                {
                  "routeBiases": {
                    "ROAD#HEAVY_RAIN": 30,
                    "WATER#HEAVY_RAIN": 70,
                    "MOUNTAIN#MOUNTAIN_FOG": -20,
                    "BRANCH#CLEAR": 15
                  }
                }
                """);
        JSONObject weather = JSON.parseObject("""
                {
                  "active": [
                    {"type": "HEAVY_RAIN", "region": "ROAD"},
                    {"type": "MOUNTAIN_FOG", "region": "MOUNTAIN"}
                  ]
                }
                """);

        WeatherRouteContext context = WeatherRouteContext.from(weather,
                AllPurposeStrategyTables.load(tuningFile.toString(), "winrate", 100), OpponentProfile.UNKNOWN);

        assertThat(context.routeBiases()).containsEntry("ROAD", 30)
                .containsEntry("OFFICIAL_ROAD", 30)
                .containsEntry("PALACE_ROAD", 30)
                .containsEntry("WATER", 70)
                .containsEntry("MOUNTAIN", -20)
                .containsEntry("BRANCH", 15);
    }
}
