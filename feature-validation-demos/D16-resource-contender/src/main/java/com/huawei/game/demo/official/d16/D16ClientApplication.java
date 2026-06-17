package com.huawei.game.demo.official.d16;

import com.huawei.game.demo.official.d16.client.GameClientConfig;
import com.huawei.game.demo.official.d16.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D16ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D16ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D16Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D16ResourceContenderAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D16ResourceContenderAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D16ResourceContenderAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

