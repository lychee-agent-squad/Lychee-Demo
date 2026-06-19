# L4 Contest Controller

L4 是官方阶梯 demo 的多点控制关。它在 L3 的任务和资源经济之上，提高默认设防次数和强闯时机，用关键节点、处理点和守卫组合制造持续冲突。

## 策略摘要

1. 默认领取 3 个低风险任务。
2. 默认最多 3 次设防。
3. 更早允许 `FORCED_PASS`，减少被守卫拖死的概率。
4. 通过资源、处理点、守卫三类对象制造多点压力。
5. 如果冲突失败，立即回主线完赛。

## 当前校准

默认 L4 对 D20 的快检结果：

| 对局 | L4 | D20 |
|---|---:|---:|
| L4 vs D20 | 496 | 456 |

L4 的 NORMAL 默认值保留稳定完赛优先级；HIGH/PUNISHER 档位再提高任务和设防上限，用于更高压的官方榜单测试。

## 运行

```bash
mvn package
java -jar target/l4-contest-controller-1.0.0-SNAPSHOT.jar --smoke
```

连接本地服务端：

```bash
java -jar target/l4-contest-controller-1.0.0-SNAPSHOT.jar \
  --backend-host=127.0.0.1 \
  --backend-port=30000 \
  --player-id=1 \
  --player-name=official-l4-contest-controller
```

## 可调强度

```bash
OFFICIAL_L4_MAX_GUARD_ATTEMPTS=3
OFFICIAL_L4_MAX_TASK_CLAIMS=3
OFFICIAL_L4_FORCE_PASS_AFTER_ROUND=60
```

```bash
mvn test
```
