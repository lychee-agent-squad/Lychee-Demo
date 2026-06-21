package com.huawei.game.demo.official.d22;

import com.huawei.game.demo.official.d22.client.GameClientConfig;
import com.huawei.game.demo.official.d22.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D22ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D22ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D22Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D22GuardCounterAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D22GuardCounterAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D22GuardCounterAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}
