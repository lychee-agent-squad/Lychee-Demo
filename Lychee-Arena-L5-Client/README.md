# Lychee Arena L5 Client

独立 L5 对战客户端，使用 Java 8、Maven、Netty。该工程不属于服务端 Maven reactor，可单独打包和启动。

## Build

```powershell
mvn package
```

## Run

服务端默认端口是 `30000`。启动服务端后，单独启动 L5 客户端：

```powershell
java -jar target\Lychee-Arena-L5-Client-1.0.0-SNAPSHOT.jar --host=127.0.0.1 --port=30000 --playerId=1002 --name=green-l5
```

如果客户端先于服务端启动，会默认按 2 秒间隔重试 30 次。可通过 `--connectRetryAttempts=60 --connectRetryDelayMillis=1000` 调整；`--connectRetryAttempts=0` 表示持续重试。

L5 在稳定完赛骨架上加入加权路线搜索、任务/资源/主线目标评分、临期低收益任务过滤和高价值资源绕路。对战汇报统一使用红方/绿方描述；服务端协议字段仍按 `RED` / `BLUE` 解析。
