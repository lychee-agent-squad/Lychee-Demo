package com.huawei.game.demo.official.tier.l4.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LengthPrefixedJsonTest {
    @Test
    void prefixesEscapedJsonWithFiveDigitUtf8Length() {
        String framed = LengthPrefixedJson.frame("{\"name\":\"荔枝\"}");

        assertThat(framed.substring(0, 5)).isEqualTo("00023");
        assertThat(framed.substring(5)).isEqualTo("{\"name\":\"\\u8354\\u679d\"}");
    }
}
