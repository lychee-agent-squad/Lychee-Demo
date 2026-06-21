package com.huawei.game.demo.official.d21;

import com.huawei.game.demo.official.d21.client.GameClientConfig;
import com.huawei.game.demo.official.d21.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D21ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D21ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D21Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D21RepeatStoplossAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D21RepeatStoplossAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D21RepeatStoplossAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}
