package com.huawei.game.demo.official.d20;

import com.huawei.game.demo.official.d20.client.GameClientConfig;
import com.huawei.game.demo.official.d20.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D20ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D20ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D20Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D20GrandmasterHybridAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D20GrandmasterHybridAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D20GrandmasterHybridAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

