# D18-gate-pressure：宫门压迫型

## 定位

D18 中后段进入 `gatePressureMode`，减少资源和任务绕路，提前压到 S14 朱雀门。进入 RUSH 后立刻 `VERIFY_GATE`，资源足够时绑定 `BREAK_ORDER`。

## 强应用规则

- `VERIFY_GATE`
- `GATE_WINDOW`
- `BREAK_ORDER`
- `VERIFY_GATE_SUCCESS`

## 核心决策

```text
round>=100 或到达 S11/S13 -> 进入 gatePressureMode
S14 且未 RUSH -> WAIT 等待宫门开放
S14 且 RUSH -> VERIFY_GATE，好果或坏果满足其一则 rushTactic=BREAK_ORDER
验核成功 -> 立即移动到 S15 并 DELIVER
```

## 构建与运行

```bash
mvn package -f D18-gate-pressure/pom.xml
java -jar D18-gate-pressure/target/official-d18-gate-pressure-java-client.jar --player-id=18
```

## 推荐对战

| 对手 | 验证内容 |
|------|---------|
| D19-rush-finisher | 宫门压迫 vs 终局急策 |
| D01-sprinter | 快速交付 baseline 的宫门争夺压力 |
