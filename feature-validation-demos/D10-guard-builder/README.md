# D10-guard-builder：设卡防守型

## 定位

在 S10 武关、S11 潼关驿等关键汇合节点布防，拖慢对手。设卡后立即回到交付主线，不耽误自身。

## 规则侧重

- `SET_GUARD`（设卡）
- 防守值与 extraGoodFruit 配置
- 设卡节点类型与 maxDefense 差异
- 护卫行动点（`guardActionPoint`）消耗
- 自然风化（每 30 轮 defense -1）

## 核心决策

```
设卡优先节点：S10 > S11 > S13 > S09
触发条件：!verified + 位于优先节点 + guardActionPoint>0 + goodFruit>=2 + 无己方设卡
extraGoodFruit = min(2, goodFruit-1)  // 尽量满防，保留 1 篓好果
设卡后立即 MOVE 继续推进
```

## 构建与运行

```bash
mvn package -f D10-guard-builder/pom.xml
java -jar D10-guard-builder/target/official-d10-guard-builder-java-client.jar --player-id=10
```

## 推荐对战

| 对手 | 验证内容 |
|------|---------|
| D11-breaker | 完整攻防对抗循环 |
| D01-sprinter | 设卡对纯冲线对手的阻滞效果 |
