package com.huawei.game.demo.official.d08;

import com.huawei.game.demo.official.d08.client.GameClientConfig;
import com.huawei.game.demo.official.d08.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D08ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D08ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D08Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D08ObstacleEngineerAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D08ObstacleEngineerAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D08ObstacleEngineerAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

