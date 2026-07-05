package com.huawei.game.client.l4;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l4.model.ActionCommand;
import com.huawei.game.client.l4.model.GameSnapshot;
import com.huawei.game.client.l4.protocol.ArenaFrame;
import com.huawei.game.client.l4.protocol.ArenaFrameDecoder;
import com.huawei.game.client.l4.protocol.ArenaProtocol;
import com.huawei.game.client.l4.strategy.ClientStrategy;
import io.netty.buffer.Unpooled;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.TimeUnit;

public class LycheeNettyClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(LycheeNettyClient.class);

    private final ClientOptions options;
    private final ClientStrategy strategy;

    public LycheeNettyClient(ClientOptions options, ClientStrategy strategy) {
        this.options = options;
        this.strategy = strategy;
    }

    public void runUntilClosed() throws InterruptedException {
        EventLoopGroup group = new NioEventLoopGroup();
        try {
            Bootstrap bootstrap = new Bootstrap();
            bootstrap.group(group)
                    .channel(NioSocketChannel.class)
                    .option(ChannelOption.TCP_NODELAY, true)
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel channel) {
                            channel.pipeline().addLast(new ArenaFrameDecoder());
                            channel.pipeline().addLast(new ClientHandler(options, strategy));
                        }
                    });

            int attempt = 1;
            while (true) {
                try {
                    LOGGER.info("Connecting L4 client {} to {}:{} (attempt {}/{})",
                            options.getPlayerId(), options.getHost(), options.getPort(),
                            attempt, retryLimitLabel());
                    ChannelFuture future = bootstrap.connect(options.getHost(), options.getPort()).sync();
                    future.channel().closeFuture().sync();
                    return;
                } catch (InterruptedException e) {
                    throw e;
                } catch (Exception e) {
                    if (!shouldRetryAfter(attempt)) {
                        LOGGER.error("L4 client could not connect to {}:{} after {} attempt(s). Start the arena server or check --host/--port.",
                                options.getHost(), options.getPort(), attempt);
                        return;
                    }
                    LOGGER.warn("L4 client connect attempt {}/{} failed: {}. Retrying in {} ms.",
                            attempt, retryLimitLabel(), rootMessage(e), options.getConnectRetryDelayMillis());
                    sleepBeforeRetry();
                    attempt++;
                }
            }
        } finally {
            group.shutdownGracefully(0, 5, TimeUnit.SECONDS).sync();
        }
    }

    private boolean shouldRetryAfter(int failedAttempts) {
        int maxAttempts = options.getConnectRetryAttempts();
        return maxAttempts <= 0 || failedAttempts < maxAttempts;
    }

    private String retryLimitLabel() {
        int maxAttempts = options.getConnectRetryAttempts();
        return maxAttempts <= 0 ? "unlimited" : String.valueOf(maxAttempts);
    }

    private void sleepBeforeRetry() throws InterruptedException {
        long delayMillis = options.getConnectRetryDelayMillis();
        if (delayMillis > 0) {
            Thread.sleep(delayMillis);
        }
    }

    private String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }

    private static class ClientHandler extends SimpleChannelInboundHandler<ArenaFrame> {
        private final ClientOptions options;
        private final ClientStrategy strategy;
        private final GameSnapshot snapshot;

        private ClientHandler(ClientOptions options, ClientStrategy strategy) {
            this.options = options;
            this.strategy = strategy;
            this.snapshot = new GameSnapshot(options.getPlayerId());
        }

        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            send(ctx, "registration", registrationPayload());
        }

        @Override
        protected void channelRead0(ChannelHandlerContext ctx, ArenaFrame frame) {
            handleFrame(ctx, frame);
        }

        private void handleFrame(ChannelHandlerContext ctx, ArenaFrame frame) {
            if ("start".equals(frame.getName())) {
                snapshot.updateStart(frame.getDataObject());
                LOGGER.info("Game started for L4 player {}, sending ready", options.getPlayerId());
                send(ctx, "ready", readyPayload());
            } else if ("inquire".equals(frame.getName())) {
                snapshot.updateInquire(frame.getDataObject());
                ActionCommand action = strategy.decide(snapshot);
                LOGGER.info("Round {} L4 action: {} {}", snapshot.getRound(), action.getAction(), action.getTargetNodeId());
                send(ctx, "action", action.toGameActions(snapshot.getMatchId(), options.getPlayerId(), snapshot.getRound()));
            } else if ("over".equals(frame.getName())) {
                JSONObject over = frame.getDataObject();
                LOGGER.info("Game over. winnerPlayerId={}, data={}", over.getIntValue("winnerPlayerId"), over.toJSONString());
                if (options.isPostOverHeartbeatOnce()) {
                    JSONObject heartbeat = new JSONObject(true);
                    heartbeat.put("matchId", snapshot.getMatchId());
                    heartbeat.put("playerId", options.getPlayerId());
                    heartbeat.put("round", snapshot.getRound());
                    heartbeat.put("actions", new com.alibaba.fastjson.JSONArray());
                    LOGGER.info("Send L4 post-over heartbeat once, round={}", snapshot.getRound());
                    ctx.writeAndFlush(Unpooled.wrappedBuffer(ArenaProtocol.frameBytes("action", heartbeat)))
                            .addListener(ignored -> ctx.close());
                    return;
                }
                ctx.close();
            } else if ("error".equals(frame.getName())) {
                LOGGER.warn("Server returned error: {}", frame.getDataObject().toJSONString());
            } else {
                LOGGER.debug("Ignored server frame: {}", frame.getName());
            }
        }

        private JSONObject registrationPayload() {
            JSONObject payload = new JSONObject(true);
            payload.put("playerId", options.getPlayerId());
            payload.put("playerName", options.getPlayerName());
            payload.put("version", options.getVersion());
            return payload;
        }

        private JSONObject readyPayload() {
            JSONObject payload = new JSONObject(true);
            payload.put("playerId", options.getPlayerId());
            payload.put("matchId", snapshot.getMatchId());
            payload.put("round", 1);
            return payload;
        }

        private void send(ChannelHandlerContext ctx, String name, JSONObject payload) {
            byte[] frame = ArenaProtocol.frameBytes(name, payload);
            if ("action".equals(name)) {
                LOGGER.info("Send L4 action payloadBytes={} actions={}",
                        Math.max(0, frame.length - 5), payload.getJSONArray("actions"));
            }
            ctx.writeAndFlush(Unpooled.wrappedBuffer(frame));
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            LOGGER.error("L4 client connection failed", cause);
            ctx.close();
        }
    }
}
