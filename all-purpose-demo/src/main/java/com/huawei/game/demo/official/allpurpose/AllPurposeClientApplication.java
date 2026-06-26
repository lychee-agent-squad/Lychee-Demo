package com.huawei.game.demo.official.allpurpose;

import com.huawei.game.demo.official.allpurpose.client.GameClientConfig;
import com.huawei.game.demo.official.allpurpose.client.NettyGameClient;
import com.huawei.game.demo.official.allpurpose.strategy.AllPurposeStrategyTables;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class AllPurposeClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(AllPurposeClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    AllPurposeConfig.RuntimeConfig runtimeConfig(org.springframework.boot.ApplicationArguments arguments) {
        return AllPurposeConfig.runtimeFromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    GameClientConfig gameClientConfig(AllPurposeConfig.RuntimeConfig runtimeConfig) {
        return runtimeConfig.client();
    }

    @Bean
    AllPurposeStrategyTables allPurposeStrategyTables(AllPurposeConfig.RuntimeConfig runtimeConfig) {
        return AllPurposeStrategyTables.load(runtimeConfig.configPath(), runtimeConfig.profile(),
                runtimeConfig.requestedStrength(), runtimeConfig.strengthOverrideProvided());
    }

    @Bean
    AllPurposeDemoAgent allPurposeDemoAgent(GameClientConfig config, AllPurposeStrategyTables strategyTables) {
        return new AllPurposeDemoAgent(config.playerId(), strategyTables);
    }

    @Bean
    CommandLineRunner allPurposeRunner(GameClientConfig config, AllPurposeDemoAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}
