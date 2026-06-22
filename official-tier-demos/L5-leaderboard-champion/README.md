# L5 Leaderboard Champion

L5 是官方阶梯 demo 的排行榜守门员。它默认启用稳定高压的综合策略：6 个低风险任务、最多 5 次关键设防、45 回合后作为止损阈值、更积极的资源路线。HIGH/PUNISHER 档位会进一步提高任务和设防上限。它的目的不是教学单个规则，而是给选手一个冲榜前必须认真对打的综合对手。

## 策略摘要

1. 稳定完赛是底线。
2. 默认拿 6 个低风险任务。
3. 默认最多 5 次设防。
4. 默认 45 回合后作为强闯止损阈值，HIGH/PUNISHER 更早止损。
5. 高价值资源优先，低价值资源过滤。
6. 通过资源、任务、守卫、处理点同时拉扯对手。

## 当前校准

默认 L5 对 D20 的快检结果：

| 对局 | L5 | D20 |
|---|---:|---:|
| L5 vs D20 | 492 | 45 |

该样本中 L5 稳定完赛并让 D20 未能交付；反向长局样本因本机并发验证导致 harness 墙钟超时，未纳入强度结论。

## 运行

```bash
mvn package
java -jar target/l5-leaderboard-champion-1.0.0-SNAPSHOT.jar --smoke
```

连接本地服务端：

```bash
java -jar target/l5-leaderboard-champion-1.0.0-SNAPSHOT.jar \
  --backend-host=127.0.0.1 \
  --backend-port=30000 \
  --player-id=1 \
  --player-name=official-l5-leaderboard-champion
```

## 可调强度

```bash
OFFICIAL_L5_MAX_GUARD_ATTEMPTS=6
OFFICIAL_L5_MAX_TASK_CLAIMS=7
OFFICIAL_L5_FORCE_PASS_AFTER_ROUND=40
```

```bash
mvn test
```
