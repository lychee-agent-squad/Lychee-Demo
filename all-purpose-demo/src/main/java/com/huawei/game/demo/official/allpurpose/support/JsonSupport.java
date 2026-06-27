package com.huawei.game.demo.official.allpurpose.support;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

public final class JsonSupport {
    private JsonSupport() {
    }

    public static String firstText(JSONObject object, String... keys) {
        if (object == null || keys == null) {
            return "";
        }
        for (String key : keys) {
            String value = object.getString(key);
            if (hasText(value)) {
                return value;
            }
        }
        return "";
    }

    public static boolean arrayContains(JSONArray values, String value) {
        if (values == null || !hasText(value)) {
            return false;
        }
        for (int i = 0; i < values.size(); i++) {
            if (value.equals(values.getString(i))) {
                return true;
            }
        }
        return false;
    }

    public static JSONObject payloadOrSelf(JSONObject entry) {
        if (entry == null) {
            return null;
        }
        JSONObject payload = entry.getJSONObject("payload");
        return payload == null ? entry : payload;
    }

    public static String safeText(String value) {
        return value == null ? "" : value;
    }

    public static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
