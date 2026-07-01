package com.huawei.game.demo.official.tier.l0;

import com.huawei.game.demo.official.tier.l0.protocol.LengthPrefixedJson;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.Socket;

public final class SocketGameConnection implements GameConnection {
    private final Socket socket;

    private SocketGameConnection(Socket socket) {
        this.socket = socket;
    }

    public static SocketGameConnection connect(String host, int port) throws IOException {
        return new SocketGameConnection(new Socket(host, port));
    }

    @Override
    public String read() {
        try {
            return LengthPrefixedJson.read(socket.getInputStream());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public void write(String json) {
        try {
            LengthPrefixedJson.write(socket.getOutputStream(), json);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public void close() {
        try {
            socket.close();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
