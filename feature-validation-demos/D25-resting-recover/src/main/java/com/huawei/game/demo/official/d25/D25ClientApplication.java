package com.huawei.game.demo.official.d25;

import com.huawei.game.demo.official.d25.client.GameClientConfig;
import com.huawei.game.demo.official.d25.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class D25ClientApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(D25ClientApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return D25Config.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    D25RestingRecoverAgent l3CombatSquadAgent(GameClientConfig config) {
        return new D25RestingRecoverAgent(config.playerId());
    }

    @Bean
    CommandLineRunner l3Runner(GameClientConfig config, D25RestingRecoverAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}
