package com.huawei.game.demo.official.l1;

import com.huawei.game.demo.official.l1.client.GameClientConfig;
import com.huawei.game.demo.official.l1.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class L1ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(L1ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return L1Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    L1FinishAgent l1FinishAgent(GameClientConfig config) {
        return new L1FinishAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l1Runner(GameClientConfig config, L1FinishAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}
