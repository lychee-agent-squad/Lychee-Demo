package com.huawei.game.demo.official.l3;

import com.huawei.game.demo.official.l3.client.GameClientConfig;
import com.huawei.game.demo.official.l3.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class L3ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(L3ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return L3Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    L3CombatSquadAgent l3CombatSquadAgent(GameClientConfig config) {
        return new L3CombatSquadAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, L3CombatSquadAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

