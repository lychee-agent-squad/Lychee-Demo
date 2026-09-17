package com.huawei.game.demo.official.d26;

import com.huawei.game.demo.official.d26.client.GameClientConfig;
import com.huawei.game.demo.official.d26.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D26ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D26ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D26Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D26MinimumProgressAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D26MinimumProgressAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D26MinimumProgressAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}
