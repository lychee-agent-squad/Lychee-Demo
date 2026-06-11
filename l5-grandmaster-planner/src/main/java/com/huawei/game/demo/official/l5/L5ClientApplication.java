package com.huawei.game.demo.official.l5;

import com.huawei.game.demo.official.l5.client.GameClientConfig;
import com.huawei.game.demo.official.l5.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class L5ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(L5ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return L5Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    L5GrandmasterPlannerAgent l5GrandmasterPlannerAgent(GameClientConfig config) {
        return new L5GrandmasterPlannerAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l5Runner(GameClientConfig config, L5GrandmasterPlannerAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}
