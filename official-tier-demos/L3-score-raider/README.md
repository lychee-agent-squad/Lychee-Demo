# L3 Score Raider

L3 是官方阶梯 demo 的任务抢分关。它继承 L2 的资源路线和阻挡能力，但默认会主动追求 3 个低风险任务，让选手意识到排行榜不是只看谁先交付，还要看任务、好果、鲜度和交付节奏的总分。

## 策略摘要

1. 稳定完赛，不为任务牺牲交付。
2. 默认最多领取 3 个低风险任务。
3. 当前节点任务优先于低价值资源。
4. 继续抢 `FAST_HORSE`、`SHORT_HORSE`、`ICE_BOX`。
5. 在任务处理点或宫门前关键点顺路设防。
6. 被拒绝或错过任务后回主线，不无限重试。

## 当前校准

默认 L3 对 D20 的快检结果：

| 对局 | L3 | D20 |
|---|---:|---:|
| L3 vs D20 | 498 | 457 |

L3 已经能在 D20 强模板上打出任务分和交付综合优势；反向长局样本因本机并发验证导致 harness 墙钟超时，未纳入强度结论。

## 运行

```bash
mvn package
java -jar target/l3-score-raider-1.0.0-SNAPSHOT.jar --smoke
```

连接本地服务端：

```bash
java -jar target/l3-score-raider-1.0.0-SNAPSHOT.jar \
  --backend-host=127.0.0.1 \
  --backend-port=30000 \
  --player-id=1 \
  --player-name=official-l3-score-raider
```

## 可调强度

```bash
OFFICIAL_L3_MAX_TASK_CLAIMS=3
OFFICIAL_L3_INTENSITY=HIGH
```

```bash
mvn test
```
