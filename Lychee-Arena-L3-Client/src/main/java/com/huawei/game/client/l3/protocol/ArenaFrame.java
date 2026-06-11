package com.huawei.game.client.l3.protocol;

import com.alibaba.fastjson.JSONObject;

public class ArenaFrame {
    private final String name;
    private final JSONObject body;
    private final Object data;

    public ArenaFrame(String name, JSONObject body, Object data) {
        this.name = name;
        this.body = body;
        this.data = data;
    }

    public String getName() {
        return name;
    }

    public JSONObject getBody() {
        return body;
    }

    public Object getData() {
        return data;
    }

    public JSONObject getDataObject() {
        if (data instanceof JSONObject) {
            return (JSONObject) data;
        }
        if (data == null) {
            return new JSONObject();
        }
        return JSONObject.parseObject(JSONObject.toJSONString(data));
    }
}
