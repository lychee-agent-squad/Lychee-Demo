package com.huawei.game.demo.official.d12;

import com.huawei.game.demo.official.d12.client.GameClientConfig;
import com.huawei.game.demo.official.d12.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D12ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D12ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D12Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D12ScoutControllerAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D12ScoutControllerAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D12ScoutControllerAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

