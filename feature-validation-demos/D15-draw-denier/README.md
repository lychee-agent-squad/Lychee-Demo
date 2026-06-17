# D15-draw-denier：平局阻断型

## 定位

D15 主动加入资源、任务或宫门窗口，目标不是单纯赢下窗口，而是尽量制造 `WINDOW_CONTEST_DRAW`，让双方进入 `RESTING` 或触发重复平局抑制，拖慢对手关键权益。

## 强应用规则

- `WINDOW_CARD`
- `WINDOW_CONTEST_DRAW`
- `WINDOW_CONTEST_REPEAT_SUPPRESSED`
- `RESTING`

## 核心决策

```text
遇到窗口 -> 优先出对手常用强牌 BING_ZHENG / XIAN_GONG
第二拍仍同分 -> 主动切换 XIAN_GONG / YAN_DIE / QIANG_XING 破除同构锁步
发生 WINDOW_CONTEST_DRAW -> 记录 drawCooldownUntilRound
重复平局被抑制 -> 回主线交付，不继续撞冷却
无窗口或成本不足 -> 按 VERIFY_GATE / DELIVER 主线推进
```

## 构建与运行

```bash
mvn package -f D15-draw-denier/pom.xml
java -jar D15-draw-denier/target/official-d15-draw-denier-java-client.jar --player-id=15
```

## 推荐对战

| 对手 | 验证内容 |
|------|---------|
| D14-window-duelist | 正常争胜窗口 vs 平局阻断 |
| D17-task-contender | TASK_WINDOW 中的平局、休整和回主线 |
