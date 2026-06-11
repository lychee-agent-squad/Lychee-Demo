# Lychee Arena L4 Client

独立 L4 对战客户端，使用 Java 8、Maven、Netty。该工程不属于服务端 Maven reactor，可单独打包和启动。

## Build

```powershell
mvn package
```

## Run

服务端默认端口是 `30000`。启动服务端后，单独启动 L4 客户端：

```powershell
java -jar target\lychee-arena-l4-client-1.0.0-SNAPSHOT.jar --host=127.0.0.1 --port=30000 --playerId=2002 --name=blue-l4
```

如果客户端先于服务端启动，会默认按 2 秒间隔重试 30 次。可通过 `--connectRetryAttempts=60 --connectRetryDelayMillis=1000` 调整；`--connectRetryAttempts=0` 表示持续重试。

L4 在稳定完赛骨架上加入资源优先级、任务抢占、冰鉴保鲜、马匹加速和后期 `BREAK_ORDER` 绑定验核策略。
