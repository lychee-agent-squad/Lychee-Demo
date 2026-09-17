package com.huawei.game.demo.official.allpurpose.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

class JsonSupportTest {
    @Test
    void returnsFirstNonBlankTextByKeyOrder() {
        JSONObject object = JSON.parseObject("""
                {
                  "first": "",
                  "second": "blue",
                  "third": "red"
                }
                """);

        assertThat(JsonSupport.firstText(object, "first", "second", "third")).isEqualTo("blue");
        assertThat(JsonSupport.firstText(object, "missing")).isEmpty();
    }

    @Test
    void treatsPayloadAsOptionalEventWrapper() {
        JSONObject wrapped = JSON.parseObject("""
                {
                  "payload": {
                    "action": "MOVE"
                  }
                }
                """);
        JSONObject plain = JSON.parseObject("""
                {
                  "action": "WAIT"
                }
                """);

        assertThat(JsonSupport.payloadOrSelf(wrapped).getString("action")).isEqualTo("MOVE");
        assertThat(JsonSupport.payloadOrSelf(plain).getString("action")).isEqualTo("WAIT");
        assertThat(JsonSupport.payloadOrSelf(null)).isNull();
    }
}
