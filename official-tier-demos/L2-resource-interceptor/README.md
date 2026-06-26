# L2 Resource Interceptor

L2 是官方阶梯 demo 的资源对抗关。它延续 L1 的完赛和顺路阻挡能力，但把主要压力放到资源点：选手如果只会最短路或看到资源就贪，L2 会用更稳的资源估值和资源否决把节奏抢回来。

## 策略摘要

1. 稳定完成 `PROCESS -> VERIFY_GATE -> DELIVER` 主线。
2. 避开可绕开的障碍路线，优先走资源收益更高的水路/主路。
3. 当前节点有 `FAST_HORSE`、`ICE_BOX`、`SHORT_HORSE` 时优先领取。
4. 马类资源拿到后尽早使用；`ICE_BOX` 只在鲜度较低时使用。
5. 默认最多领取 3 个低风险任务，用任务分把强度抬到更能压制生成型 demo 的区间。
6. 在 `S03/S07/S10/S11/S13/S14` 顺路设防，阻止资源贪心或直跑选手舒服过关。

## 当前校准

默认 L2 正反手对 D20 的快检结果：

| 对局 | L2 | D20 |
|---|---:|---:|
| L2 vs D20 | 491 | 45 |
| D20 vs L2 | 498 | 444 |

L2 的定位已经从“资源教学”上调为“稳定压过 D20 的资源对抗关”。

## 运行

```bash
mvn package
java -jar target/l2-resource-interceptor-1.0.0-SNAPSHOT.jar --smoke
```

连接本地服务端：

```bash
java -jar target/l2-resource-interceptor-1.0.0-SNAPSHOT.jar \
  --backend-host=127.0.0.1 \
  --backend-port=30000 \
  --player-id=1 \
  --player-name=official-l2-resource-interceptor
```

## 可调强度

```bash
OFFICIAL_L2_INTENSITY=HIGH
OFFICIAL_L2_MAX_GUARD_ATTEMPTS=4
OFFICIAL_L2_MAX_TASK_CLAIMS=4
```

命令行参数优先于环境变量。

```bash
java -jar target/l2-resource-interceptor-1.0.0-SNAPSHOT.jar --intensity=PUNISHER
```

## 测试

```bash
mvn test
```
