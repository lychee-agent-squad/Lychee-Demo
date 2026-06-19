package com.huawei.game.demo.official.tier.l5.client;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.huawei.game.demo.official.tier.l5.protocol.LengthPrefixedJsonFrameDecoder;
import com.huawei.game.demo.official.tier.l5.protocol.LengthPrefixedJsonFrameEncoder;
import com.huawei.game.demo.official.tier.l5.protocol.ProtocolMessages;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;

public final class NettyGameClient implements AutoCloseable {
    private final GameClientConfig config;
    private final DemoAgent agent;
    private final NioEventLoopGroup group = new NioEventLoopGroup(1);

    public NettyGameClient(GameClientConfig config, DemoAgent agent) {
        this.config = config;
        this.agent = agent;
    }

    public void runUntilClosed() throws InterruptedException {
        Bootstrap bootstrap = new Bootstrap()
                .group(group)
                .channel(NioSocketChannel.class)
                .option(ChannelOption.TCP_NODELAY, true)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel channel) {
                        channel.pipeline()
                                .addLast(new LengthPrefixedJsonFrameDecoder())
                                .addLast(new LengthPrefixedJsonFrameEncoder())
                                .addLast(new GameMessageHandler(config, agent));
                    }
                });

        ChannelFuture connectFuture = bootstrap.connect(config.backendHost(), config.backendPort()).sync();
        System.out.printf("Connected to %s:%d as playerId=%d%n",
                config.backendHost(), config.backendPort(), config.playerId());
        connectFuture.channel().closeFuture().sync();
    }

    @Override
    public void close() {
        group.shutdownGracefully();
    }

    private static final class GameMessageHandler extends SimpleChannelInboundHandler<String> {
        private final GameClientConfig config;
        private final DemoAgent agent;

        private GameMessageHandler(GameClientConfig config, DemoAgent agent) {
            this.config = config;
            this.agent = agent;
        }

        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            ctx.writeAndFlush(ProtocolMessages.registration(
                    config.playerId(),
                    config.playerName(),
                    config.version()));
        }

        @Override
        protected void channelRead0(ChannelHandlerContext ctx, String json) {
            JSONObject root = JSON.parseObject(json);
            String messageName = root.getString("msg_name");
            JSONObject data = root.getJSONObject("msg_data");
            if (data == null) {
                data = new JSONObject();
            }
            switch (messageName) {
                case "start" -> {
                    agent.onStart(data);
                    int startRound = data.getIntValue("round");
                    ctx.writeAndFlush(ProtocolMessages.ready(
                            config.playerId(),
                            data.getString("matchId"),
                            startRound > 0 ? startRound : 1));
                }
                case "inquire" -> {
                    String action = agent.onInquire(data);
                    System.out.println(actionSummary(action));
                    ctx.writeAndFlush(action);
                }
                case "error" -> {
                    agent.onError(data);
                    System.err.println("Server error: " + data);
                }
                case "over" -> {
                    agent.onOver(data);
                    System.out.println("Game over: " + data);
                    ctx.close();
                }
                default -> System.out.println("Ignored message: " + messageName);
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            cause.printStackTrace(System.err);
            ctx.close();
        }

        private String actionSummary(String actionJson) {
            JSONObject root = JSON.parseObject(actionJson);
            JSONObject data = root.getJSONObject("msg_data");
            JSONArray actions = data.getJSONArray("actions");
            JSONObject firstAction = actions == null || actions.isEmpty() ? new JSONObject() : actions.getJSONObject(0);
            return "Action matchId=" + data.getString("matchId")
                    + ", round=" + data.getIntValue("round")
                    + ", action=" + firstAction.getString("action")
                    + ", target=" + firstAction.getString("targetNodeId");
        }
    }
}
