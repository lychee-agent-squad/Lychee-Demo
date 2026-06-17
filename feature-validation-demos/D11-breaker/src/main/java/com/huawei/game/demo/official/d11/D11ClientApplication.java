package com.huawei.game.demo.official.d11;

import com.huawei.game.demo.official.d11.client.GameClientConfig;
import com.huawei.game.demo.official.d11.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D11ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D11ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D11Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D11BreakerAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D11BreakerAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D11BreakerAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

