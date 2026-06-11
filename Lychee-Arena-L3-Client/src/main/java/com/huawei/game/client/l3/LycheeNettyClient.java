package com.huawei.game.client.l3;

import com.alibaba.fastjson.JSONObject;
import com.huawei.game.client.l3.model.ActionCommand;
import com.huawei.game.client.l3.model.GameSnapshot;
import com.huawei.game.client.l3.protocol.ArenaFrame;
import com.huawei.game.client.l3.protocol.ArenaProtocol;
import com.huawei.game.client.l3.strategy.ClientStrategy;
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
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;
import io.netty.util.CharsetUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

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
                            channel.pipeline().addLast(new StringDecoder(CharsetUtil.UTF_8));
                            channel.pipeline().addLast(new StringEncoder(CharsetUtil.UTF_8));
                            channel.pipeline().addLast(new ClientHandler(options, strategy));
                        }
                    });
            LOGGER.info("Connecting L3 client {} to {}:{}", options.getPlayerId(), options.getHost(), options.getPort());
            ChannelFuture future = bootstrap.connect(options.getHost(), options.getPort()).sync();
            future.channel().closeFuture().sync();
        } finally {
            group.shutdownGracefully().sync();
        }
    }

    private static class ClientHandler extends SimpleChannelInboundHandler<String> {
        private final ClientOptions options;
        private final ClientStrategy strategy;
        private final ArenaProtocol protocol = new ArenaProtocol();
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
        protected void channelRead0(ChannelHandlerContext ctx, String msg) {
            List<ArenaFrame> frames = protocol.receive(msg);
            for (ArenaFrame frame : frames) {
                handleFrame(ctx, frame);
            }
        }

        private void handleFrame(ChannelHandlerContext ctx, ArenaFrame frame) {
            if ("start".equals(frame.getName())) {
                snapshot.updateStart(frame.getDataObject());
                LOGGER.info("Game started for L3 player {}, sending ready", options.getPlayerId());
                send(ctx, "ready", readyPayload());
            } else if ("inquire".equals(frame.getName())) {
                snapshot.updateInquire(frame.getDataObject());
                ActionCommand action = strategy.decide(snapshot);
                LOGGER.info("Round {} L3 action: {} {}", snapshot.getRound(), action.getAction(), action.getTargetNodeId());
                send(ctx, "action", action.toGameActions(snapshot.getMatchId(), options.getPlayerId(), snapshot.getRound()));
            } else if ("over".equals(frame.getName())) {
                JSONObject over = frame.getDataObject();
                LOGGER.info("Game over. winnerPlayerId={}, data={}", over.getIntValue("winnerPlayerId"), over.toJSONString());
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
            return payload;
        }

        private void send(ChannelHandlerContext ctx, String name, JSONObject payload) {
            ctx.writeAndFlush(ArenaProtocol.frame(name, payload));
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            LOGGER.error("L3 client connection failed", cause);
            ctx.close();
        }
    }
}
