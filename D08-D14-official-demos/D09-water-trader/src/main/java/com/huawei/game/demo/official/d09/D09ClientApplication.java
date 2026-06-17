package com.huawei.game.demo.official.d09;

import com.huawei.game.demo.official.d09.client.GameClientConfig;
import com.huawei.game.demo.official.d09.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D09ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D09ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D09Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D09WaterTraderAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D09WaterTraderAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D09WaterTraderAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

