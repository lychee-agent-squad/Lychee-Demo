# D19-rush-finisher：冲刺终结型

## 定位

D19 保留终局资源到 `RUSH_START` 后使用。RUSH 阶段会在主车队动作之外提交一次 `RUSH_SPEED` 或 `RUSH_PROTECT`，并通过 `rushTacticUsedLocally` 防止重复使用。

## 强应用规则

- `RUSH_START`
- `RUSH_SPEED`
- `RUSH_PROTECT`
- `BREAK_ORDER`
- `DELIVER_SUCCESS`

## 核心决策

```text
RUSH 前 -> 稳定推进，尽量不过度消耗好果
RUSH 后无马类 buff 且好果足够 -> RUSH_SPEED
已有马类 buff 或鲜度偏低 -> RUSH_PROTECT
急策被拒 -> 解除本地标记，下一帧重新判断
```

## 构建与运行

```bash
mvn package -f D19-rush-finisher/pom.xml
java -jar D19-rush-finisher/target/official-d19-rush-finisher-java-client.jar --player-id=19
```

## 推荐对战

| 对手 | 验证内容 |
|------|---------|
| D18-gate-pressure | 宫门压迫与终局急策互相抢节奏 |
| D02-safe-courier | 冲刺速度与保鲜交付的取舍 |
