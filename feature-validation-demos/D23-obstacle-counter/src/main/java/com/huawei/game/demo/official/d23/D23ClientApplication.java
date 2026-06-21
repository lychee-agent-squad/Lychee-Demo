package com.huawei.game.demo.official.d23;

import com.huawei.game.demo.official.d23.client.GameClientConfig;
import com.huawei.game.demo.official.d23.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D23ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D23ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D23Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D23ObstacleCounterAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D23ObstacleCounterAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D23ObstacleCounterAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}
