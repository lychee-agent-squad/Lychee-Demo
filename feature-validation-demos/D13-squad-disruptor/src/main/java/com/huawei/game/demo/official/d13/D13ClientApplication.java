package com.huawei.game.demo.official.d13;

import com.huawei.game.demo.official.d13.client.GameClientConfig;
import com.huawei.game.demo.official.d13.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D13ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D13ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D13Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D13SquadDisruptorAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D13SquadDisruptorAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D13SquadDisruptorAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

