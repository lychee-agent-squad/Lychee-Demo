package com.huawei.game.demo.official.l6;

import com.huawei.game.demo.official.l6.client.GameClientConfig;
import com.huawei.game.demo.official.l6.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class L6ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(L6ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return L6Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    L6ChampionPlannerAgent l6ChampionPlannerAgent(GameClientConfig config) {
        return new L6ChampionPlannerAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l6Runner(GameClientConfig config, L6ChampionPlannerAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}
