package com.huawei.game.demo.official.l2;

import com.huawei.game.demo.official.l2.client.GameClientConfig;
import com.huawei.game.demo.official.l2.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class L2ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(L2ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return L2Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    L2ResourceRouteAgent l2ResourceRouteAgent(GameClientConfig config) {
        return new L2ResourceRouteAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l2Runner(GameClientConfig config, L2ResourceRouteAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

