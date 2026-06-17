package com.huawei.game.demo.official.d19;

import com.huawei.game.demo.official.d19.client.GameClientConfig;
import com.huawei.game.demo.official.d19.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D19ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D19ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D19Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D19RushFinisherAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D19RushFinisherAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D19RushFinisherAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

