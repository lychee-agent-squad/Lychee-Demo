package com.huawei.game.demo.official.d10;

import com.huawei.game.demo.official.d10.client.GameClientConfig;
import com.huawei.game.demo.official.d10.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D10ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D10ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D10Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D10GuardBuilderAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D10GuardBuilderAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D10GuardBuilderAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

