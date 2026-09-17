package com.huawei.game.demo.official.d24;

import com.huawei.game.demo.official.d24.client.GameClientConfig;
import com.huawei.game.demo.official.d24.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D24ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D24ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D24Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D24BusyAvoiderAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D24BusyAvoiderAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D24BusyAvoiderAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}
