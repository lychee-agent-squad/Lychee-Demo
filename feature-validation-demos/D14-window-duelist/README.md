# D14-window-duelist：窗口决斗型

## 定位

主动制造 RESOURCE/TASK 窗口，根据资源持有状态选择最高强度窗口牌，胜利后获取资源或任务权益。

## 规则侧重

- 同帧 `CLAIM_RESOURCE` / `CLAIM_TASK` 触发窗口
- 窗口三拍出牌（YAN_DIE / QIANG_XING / XIAN_GONG / BING_ZHENG / ABSTAIN）
- 牌型克制关系（循环）
- 出牌资源成本与冻结
- 胜方权益（继续处理目标）

## 核心决策

```
出牌优先级（根据己方资源）：
  有 PASS_TOKEN 或 OFFICIAL_PERMIT → YAN_DIE
  有 FAST_HORSE/SHORT_HORSE/移动buff → QIANG_XING
  freshness>=75 且 goodFruit>=3 → XIAN_GONG
  guardActionPoint>=1 → BING_ZHENG
  否则 → ABSTAIN

窗口结束后（无论胜负）→ 回主线 MOVE
同一对象本局最多争夺 2 次（防平局冷却锁死）
```

## 构建与运行

```bash
mvn package -f D14-window-duelist/pom.xml
java -jar D14-window-duelist/target/official-d14-window-duelist-java-client.jar --player-id=14
```

## 推荐对战

| 对手 | 验证内容 |
|------|---------|
| D15-draw-denier | 窗口决斗 vs 平局阻断，验证三拍系统完整流程 |
| D16-resource-contender | 双方主动争夺同一高价值资源 |
