package com.huawei.game.demo.official.allpurpose;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class StartScriptTest {
    @Test
    void startScriptLaunchesPackagedJarWithServerArguments() throws Exception {
        Path projectDir = Path.of(System.getProperty("user.dir"));
        Path script = projectDir.resolve("start.sh");

        assertThat(script).isRegularFile();
        assertThat(Files.isExecutable(script)).isTrue();

        String content = Files.readString(script);
        assertThat(content).contains("all-purpose-demo-java-client.jar");
        assertThat(content).contains("DEFAULT_ALL_PURPOSE_PROFILE=\"winrate\"");
        assertThat(content).contains("DEFAULT_ALL_PURPOSE_STRENGTH=\"\"");
        assertThat(content).contains("DEFAULT_ALL_PURPOSE_CONFIG=\"\"");
        assertThat(content).contains("ALL_PURPOSE_PROFILE=\"${ALL_PURPOSE_PROFILE:-${DEFAULT_ALL_PURPOSE_PROFILE}}\"");
        assertThat(content).contains("export ALL_PURPOSE_PROFILE");
        assertThat(content).contains("export ALL_PURPOSE_STRENGTH");
        assertThat(content).contains("export ALL_PURPOSE_CONFIG");
        assertThat(content).contains("l0/l1/l2/l3/l4/l5/l6");
        assertThat(content).contains("\"${PLAYER_ID}\"");
        assertThat(content).contains("\"${HOST}\"");
        assertThat(content).contains("\"${PORT}\"");
        assertThat(content).doesNotContain("--player-id=");
        assertThat(content).doesNotContain("--backend-host=");
        assertThat(content).doesNotContain("--backend-port=");
    }

    @Test
    void windowsStartScriptLaunchesPackagedJarWithServerArguments() throws Exception {
        Path projectDir = Path.of(System.getProperty("user.dir"));
        Path script = projectDir.resolve("start.bat");

        assertThat(script).isRegularFile();

        String content = Files.readString(script);
        assertThat(content).contains("all-purpose-demo-java-client.jar");
        assertThat(content).contains("set \"DEFAULT_ALL_PURPOSE_PROFILE=winrate\"");
        assertThat(content).contains("set \"DEFAULT_ALL_PURPOSE_STRENGTH=\"");
        assertThat(content).contains("set \"DEFAULT_ALL_PURPOSE_CONFIG=\"");
        assertThat(content).contains("if \"%ALL_PURPOSE_PROFILE%\"==\"\" set \"ALL_PURPOSE_PROFILE=%DEFAULT_ALL_PURPOSE_PROFILE%\"");
        assertThat(content).contains("if \"%ALL_PURPOSE_STRENGTH%\"==\"\" set \"ALL_PURPOSE_STRENGTH=%DEFAULT_ALL_PURPOSE_STRENGTH%\"");
        assertThat(content).contains("if \"%ALL_PURPOSE_CONFIG%\"==\"\" set \"ALL_PURPOSE_CONFIG=%DEFAULT_ALL_PURPOSE_CONFIG%\"");
        assertThat(content).contains("l0/l1/l2/l3/l4/l5/l6");
        assertThat(content).contains("\"%PLAYER_ID%\"");
        assertThat(content).contains("\"%HOST%\"");
        assertThat(content).contains("\"%PORT%\"");
        assertThat(content).doesNotContain("--player-id=");
        assertThat(content).doesNotContain("--backend-host=");
        assertThat(content).doesNotContain("--backend-port=");
    }
}
