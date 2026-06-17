package com.huawei.game.demo.official.d17;

import com.huawei.game.demo.official.d17.client.GameClientConfig;
import com.huawei.game.demo.official.d17.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D17ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D17ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D17Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D17TaskContenderAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D17TaskContenderAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D17TaskContenderAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

