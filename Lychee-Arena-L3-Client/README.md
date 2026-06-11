# Lychee Arena L3 Client

独立 L3 对战客户端，使用 Java 8、Maven、Netty。该工程不属于服务端 Maven reactor，可单独打包和启动。

## Build

```powershell
mvn package
```

## Run

服务端默认端口是 `30000`。启动服务端后，单独启动 L3 客户端：

```powershell
java -jar target\lychee-arena-l3-client-1.0.0-SNAPSHOT.jar --host=127.0.0.1 --port=30000 --playerId=1001 --name=red-l3
```

如果客户端先于服务端启动，会默认按 2 秒间隔重试 30 次。可通过 `--connectRetryAttempts=60 --connectRetryDelayMillis=1000` 调整；`--connectRetryAttempts=0` 表示持续重试。

L3 策略以稳定完赛为目标：自动注册、准备、寻路到 `S14` 验核，再前往 `S15` 交付；移动中持续提交 `MOVE`，处理中提交 `WAIT` 推进处理。
