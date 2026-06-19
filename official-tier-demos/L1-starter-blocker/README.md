# L1 Starter Blocker

L1 是官方阶梯 demo 的第一关。它不是沙包，也不是 D20 杀手，而是一个能和 D20 打得有来有回的入门强敌：稳定完赛、会走经济路线、会拿一个低风险任务，并且会在关键路径主动阻挡。

## 策略摘要

1. 稳定完成 `PROCESS -> VERIFY_GATE -> DELIVER`。
2. 避开可绕开的障碍路线。
3. 只领取高价值资源：`FAST_HORSE`、`SHORT_HORSE`、`ICE_BOX`。
4. 马类资源尽早使用；冰鉴在鲜度较低时使用。
5. 默认最多领取 1 个低风险任务，保持与 D20 接近而不是碾压。
6. 在 `S10/S11/S13/S14` 顺路设防，制造通行成本。

## 当前校准

默认 L1 正反手对 D20 的快检结果：

| 对局 | L1 | D20 |
|---|---:|---:|
| L1 vs D20 | 486 | 488 |
| D20 vs L1 | 486 | 488 |

这说明 L1 已经进入“有来有回”的区间：D20 小赢，但 L1 有更早交付和主动阻挡能力。

## 运行

```bash
mvn package
java -jar target/l1-starter-blocker-1.0.0-SNAPSHOT.jar --smoke
```

连接本地服务端：

```bash
java -jar target/l1-starter-blocker-1.0.0-SNAPSHOT.jar \
  --backend-host=127.0.0.1 \
  --backend-port=30000 \
  --player-id=1 \
  --player-name=official-l1-starter-blocker
```

## 可调强度

```bash
OFFICIAL_L1_INTENSITY=HIGH
OFFICIAL_L1_MAX_GUARD_ATTEMPTS=3
OFFICIAL_L1_MAX_TASK_CLAIMS=2
```

命令行参数优先于环境变量。

```bash
java -jar target/l1-starter-blocker-1.0.0-SNAPSHOT.jar --intensity=PUNISHER
```

## 测试

```bash
mvn test
```
