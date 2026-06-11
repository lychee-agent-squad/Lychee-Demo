package com.huawei.game.demo.official.l4;

import com.huawei.game.demo.official.l4.client.GameClientConfig;
import com.huawei.game.demo.official.l4.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class L4ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(L4ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return L4Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    L4CompetitivePlannerAgent l4CompetitivePlannerAgent(GameClientConfig config) {
        return new L4CompetitivePlannerAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l4Runner(GameClientConfig config, L4CompetitivePlannerAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}

