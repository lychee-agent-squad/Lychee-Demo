package com.huawei.game.client.l5.protocol;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.CorruptedFrameException;
import io.netty.util.CharsetUtil;

import java.util.List;

public class ArenaFrameDecoder extends ByteToMessageDecoder {
    private static final int PREFIX_LENGTH = 5;
    private static final int MAX_BODY_LENGTH = 99999;

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
        while (in.readableBytes() >= PREFIX_LENGTH) {
            in.markReaderIndex();
            int bodyLength = readBodyLength(in);
            if (in.readableBytes() < bodyLength) {
                in.resetReaderIndex();
                return;
            }
            byte[] bodyBytes = new byte[bodyLength];
            in.readBytes(bodyBytes);
            String bodyText = new String(bodyBytes, CharsetUtil.UTF_8);
            JSONObject bodyObject = JSON.parseObject(bodyText);
            out.add(new ArenaFrame(bodyObject.getString("msg_name"), bodyObject, bodyObject.get("msg_data")));
        }
    }

    private int readBodyLength(ByteBuf in) {
        int length = 0;
        for (int i = 0; i < PREFIX_LENGTH; i++) {
            byte value = in.readByte();
            if (value < '0' || value > '9') {
                throw new CorruptedFrameException("Invalid frame length prefix.");
            }
            length = length * 10 + (value - '0');
        }
        if (length > MAX_BODY_LENGTH) {
            throw new CorruptedFrameException("Frame body too large: " + length);
        }
        return length;
    }
}
