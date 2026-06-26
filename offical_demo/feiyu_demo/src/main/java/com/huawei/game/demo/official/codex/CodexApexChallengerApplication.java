package com.huawei.game.demo.official.codex;

import com.huawei.game.demo.official.codex.client.GameClientConfig;
import com.huawei.game.demo.official.codex.client.NettyGameClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class CodexApexChallengerApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(CodexApexChallengerApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args);
    }

    @Bean
    GameClientConfig gameClientConfig(org.springframework.boot.ApplicationArguments arguments) {
        return CodexApexConfig.fromArgs(arguments.getSourceArgs(), System.getenv());
    }

    @Bean
    CodexApexChallengerAgent codexApexChallengerAgent(GameClientConfig config) {
        return new CodexApexChallengerAgent(config.playerId());
    }

    @Bean
    CommandLineRunner codexRunner(GameClientConfig config, CodexApexChallengerAgent agent) {
        return ignored -> {
            try (NettyGameClient client = new NettyGameClient(config, agent)) {
                client.runUntilClosed();
            }
        };
    }
}
