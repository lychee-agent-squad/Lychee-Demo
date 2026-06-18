# D01-sprinter

独立 Java demo。它使用标准 TCP socket、UTF-8 JSON 和 5 位消息体字节长度前缀连接服务端。

构建：

```powershell
mvn -q package
```

运行：

```powershell
java -jar target/D01-sprinter.jar --host 127.0.0.1 --port 30000 --player-id 1101 --log logs/d01.log
```

策略摘要：

- 缓存 `start.nodes` 和 `start.edges`，在节点图上做 Dijkstra。
- 在 `PROCESSING / VERIFYING / FORCED_PASSING / RESTING` 状态发送 `actions: []` 心跳。
- 到必经处理点先提交 `PROCESS`。
- 到宫门后等 `phase = RUSH` 再提交 `VERIFY_GATE`。
- 已验核后进入终点并提交 `DELIVER`。
