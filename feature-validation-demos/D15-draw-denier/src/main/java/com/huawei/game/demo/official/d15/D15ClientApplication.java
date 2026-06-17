package com.huawei.game.demo.official.d15;

import com.huawei.game.demo.official.d15.client.GameClientConfig;
import com.huawei.game.demo.official.d15.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D15ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D15ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D15Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D15DrawDenierAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D15DrawDenierAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D15DrawDenierAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

