package com.huawei.game.demo.official.tier.l0.protocol;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public final class LengthPrefixedJson {
    private static final int PREFIX_SIZE = 5;
    private static final int MAX_BODY_SIZE = 99_999;

    private LengthPrefixedJson() {
    }

    public static String read(InputStream input) throws IOException {
        byte[] prefix = readPrefix(input);
        if (prefix == null) {
            return null;
        }
        int bodySize = parseBodySize(prefix);
        byte[] body = readExactly(input, bodySize);
        return new String(body, StandardCharsets.UTF_8);
    }

    public static void write(OutputStream output, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        if (body.length > MAX_BODY_SIZE) {
            throw new IOException("JSON frame too large: " + body.length);
        }
        output.write(String.format("%05d", body.length).getBytes(StandardCharsets.US_ASCII));
        output.write(body);
        output.flush();
    }

    private static byte[] readPrefix(InputStream input) throws IOException {
        byte[] prefix = new byte[PREFIX_SIZE];
        int offset = 0;
        while (offset < PREFIX_SIZE) {
            int read = input.read(prefix, offset, PREFIX_SIZE - offset);
            if (read < 0) {
                if (offset == 0) {
                    return null;
                }
                throw new EOFException("connection closed while reading frame prefix");
            }
            offset += read;
        }
        return prefix;
    }

    private static int parseBodySize(byte[] prefix) throws IOException {
        int bodySize = 0;
        for (byte value : prefix) {
            if (value < '0' || value > '9') {
                throw new IOException("invalid length prefix");
            }
            bodySize = bodySize * 10 + value - '0';
        }
        if (bodySize > MAX_BODY_SIZE) {
            throw new IOException("invalid frame length: " + bodySize);
        }
        return bodySize;
    }

    private static byte[] readExactly(InputStream input, int size) throws IOException {
        byte[] buffer = new byte[size];
        int offset = 0;
        while (offset < size) {
            int read = input.read(buffer, offset, size - offset);
            if (read < 0) {
                throw new EOFException("connection closed while reading frame body");
            }
            offset += read;
        }
        return buffer;
    }
}
