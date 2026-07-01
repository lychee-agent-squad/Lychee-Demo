package com.huawei.game.demo.official.tier.l0.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import org.junit.jupiter.api.Test;

class LengthPrefixedJsonTest {
    @Test
    void writesFiveDigitUtf8LengthPrefix() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        LengthPrefixedJson.write(output, "{\"msg\":\"岭南\"}");

        String framed = output.toString("UTF-8");

        assertThat(framed).startsWith("00016");
        assertThat(framed.substring(5)).isEqualTo("{\"msg\":\"岭南\"}");
    }

    @Test
    void readsMultipleFramesFromOneStream() throws Exception {
        byte[] bytes = ("00002{}00011{\"ok\":true}").getBytes("UTF-8");
        ByteArrayInputStream input = new ByteArrayInputStream(bytes);

        assertThat(LengthPrefixedJson.read(input)).isEqualTo("{}");
        assertThat(LengthPrefixedJson.read(input)).isEqualTo("{\"ok\":true}");
    }
}
