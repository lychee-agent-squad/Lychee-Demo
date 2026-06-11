package com.huawei.game.client.l3.protocol;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ArenaProtocol {
    private final StringBuilder buffer = new StringBuilder();

    public static String frame(String messageName, Object messageData) {
        JSONObject outer = new JSONObject(true);
        outer.put("msg_name", messageName);
        outer.put("msg_data", messageData == null ? new JSONObject() : messageData);
        String body = stringToUnicode(JSON.toJSONString(outer, SerializerFeature.DisableCircularReferenceDetect));
        return String.format(Locale.ENGLISH, "%05d%s", body.length(), body);
    }

    public List<ArenaFrame> receive(String chunk) {
        if (chunk != null && !chunk.isEmpty()) {
            buffer.append(chunk);
        }
        List<ArenaFrame> frames = new ArrayList<>();
        while (buffer.length() >= 5) {
            int length = parseLength(buffer.substring(0, 5));
            if (buffer.length() < 5 + length) {
                break;
            }
            String bodyText = buffer.substring(5, 5 + length);
            buffer.delete(0, 5 + length);
            JSONObject body = JSON.parseObject(bodyText);
            frames.add(new ArenaFrame(body.getString("msg_name"), body, body.get("msg_data")));
        }
        return frames;
    }

    private int parseLength(String prefix) {
        try {
            return Integer.parseInt(prefix);
        } catch (NumberFormatException ex) {
            buffer.setLength(0);
            throw new IllegalArgumentException("Invalid frame length prefix: " + prefix, ex);
        }
    }

    private static String stringToUnicode(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        StringBuilder unicode = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);
            if (ch <= 127) {
                unicode.append(ch);
                continue;
            }
            String hex = Integer.toHexString(ch);
            unicode.append("\\u");
            for (int pad = hex.length(); pad < 4; pad++) {
                unicode.append('0');
            }
            unicode.append(hex);
        }
        return unicode.toString();
    }
}
