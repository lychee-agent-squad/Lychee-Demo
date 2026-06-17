# D02-safe-courier

独立 Java demo。它使用标准 TCP socket、UTF-8 JSON 和 5 位消息体字节长度前缀连接服务端。

构建：

```powershell
mvn -q package
```

运行：

```powershell
java -jar target/D02-safe-courier.jar --host 127.0.0.1 --port 30000 --player-id 2202 --log logs/d02.log
```

策略摘要：

- 缓存 `start.nodes` 和 `start.edges`，在节点图上做 Dijkstra。
- 对水路、山路和支路使用更保守权重，倾向走官道主线。
- 经过有 `ICE_BOX` 库存的当前节点时尝试 `CLAIM_RESOURCE`。
- 持有冰鉴且鲜度低于阈值时提交 `USE_RESOURCE`。
- 保留和 D01 相同的处理、验核、交付兜底。
