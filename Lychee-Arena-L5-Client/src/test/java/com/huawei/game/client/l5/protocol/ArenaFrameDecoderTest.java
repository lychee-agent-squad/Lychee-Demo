package com.huawei.game.client.l5.protocol;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.CharsetUtil;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class ArenaFrameDecoderTest {
    @Test
    void waitsForCompleteUtf8BodyWhenMultibyteCharacterIsSplitAcrossTcpChunks() {
        String nodeName = new String(new int[]{0x5cad, 0x5357, 0x679c, 0x56ed}, 0, 4);
        String body = "{\"msg_name\":\"inquire\",\"msg_data\":{\"nodeName\":\"" + nodeName + "\",\"round\":210}}";
        byte[] frameBytes = frameBytes(body);
        int splitIndex = splitInsideFirstMultibyteCharacter(body, nodeName);
        EmbeddedChannel channel = new EmbeddedChannel(new ArenaFrameDecoder());

        assertThat(channel.writeInbound(Unpooled.wrappedBuffer(Arrays.copyOfRange(frameBytes, 0, splitIndex))))
                .isFalse();
        Object partialFrame = channel.readInbound();
        assertThat(partialFrame).isNull();

        assertThat(channel.writeInbound(Unpooled.wrappedBuffer(Arrays.copyOfRange(frameBytes, splitIndex, frameBytes.length))))
                .isTrue();
        ArenaFrame frame = channel.readInbound();

        assertThat(frame.getName()).isEqualTo("inquire");
        assertThat(frame.getDataObject().getString("nodeName")).isEqualTo(nodeName);
        assertThat(frame.getDataObject().getIntValue("round")).isEqualTo(210);
        assertThat(channel.finish()).isFalse();
    }

    @Test
    void decodesMultipleFramesFromOneTcpChunk() {
        byte[] first = frameBytes("{\"msg_name\":\"start\",\"msg_data\":{\"matchId\":\"m1\"}}");
        byte[] second = frameBytes("{\"msg_name\":\"inquire\",\"msg_data\":{\"round\":2}}");
        byte[] combined = new byte[first.length + second.length];
        System.arraycopy(first, 0, combined, 0, first.length);
        System.arraycopy(second, 0, combined, first.length, second.length);
        EmbeddedChannel channel = new EmbeddedChannel(new ArenaFrameDecoder());

        assertThat(channel.writeInbound(Unpooled.wrappedBuffer(combined))).isTrue();

        assertThat(((ArenaFrame) channel.readInbound()).getName()).isEqualTo("start");
        assertThat(((ArenaFrame) channel.readInbound()).getName()).isEqualTo("inquire");
        assertThat(channel.finish()).isFalse();
    }

    private byte[] frameBytes(String body) {
        byte[] bodyBytes = body.getBytes(CharsetUtil.UTF_8);
        byte[] prefixBytes = String.format("%05d", bodyBytes.length).getBytes(CharsetUtil.US_ASCII);
        byte[] frame = new byte[prefixBytes.length + bodyBytes.length];
        System.arraycopy(prefixBytes, 0, frame, 0, prefixBytes.length);
        System.arraycopy(bodyBytes, 0, frame, prefixBytes.length, bodyBytes.length);
        return frame;
    }

    private int splitInsideFirstMultibyteCharacter(String body, String nodeName) {
        int charIndex = body.indexOf(nodeName);
        int bytesBefore = body.substring(0, charIndex).getBytes(CharsetUtil.UTF_8).length;
        return 5 + bytesBefore + 1;
    }
}
