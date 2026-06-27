package com.huawei.game.client.l4.config;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

class L4StrategyConfigLoaderTest {
    @Test
    void usesLowercaseStrategyResourceNameThatExistsInsideTheJar() throws Exception {
        Field resourceName = L4StrategyConfigLoader.class.getDeclaredField("RESOURCE_NAME");
        resourceName.setAccessible(true);

        assertThat(resourceName.get(null)).isEqualTo("l4-strategy.json");
    }
}
