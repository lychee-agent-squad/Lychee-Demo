# D09-water-trader：水路换运型

## 定位

走水路快线（S01→S02→S04→S05→S09→...），在 S04 完成 BOARD、S05 完成 WATER_TRANSFER，暴雨时动态切回官道。

## 规则侧重

- `PROCESS`（BOARD / WATER_TRANSFER）
- 码头强制处理与窗口争夺
- 暴雨天气惩罚（水路速度 ×1.35，码头 +4s）
- 水路鲜度保鲜优势（0.04/s vs 官道 0.055/s）
- 动态路线切换

## 核心决策

```
检查 weather.active/forecast 是否有 HEAVY_RAIN：
  → 有暴雨 且 当前在 S04 之前 → 切回官道（S03 方向）
  → 无暴雨 → 走水路
到 S04 → PROCESS (BOARD)
到 S05 → PROCESS (WATER_TRANSFER)
  → 若触发窗口 → 出牌（优先 QIANG_XING / YAN_DIE）
  → 若被占超 3 次 → 回官道
后段 S09 起按官道主线推进
```

## 构建与运行

```bash
mvn package -f D09-water-trader/pom.xml
java -jar D09-water-trader/target/official-d09-water-trader-java-client.jar --player-id=9
```

## 推荐对战

| 对手 | 验证内容 |
|------|---------|
| D03-weather-router | 暴雨触发后两路的切线策略 |
| D14-window-duelist | 码头窗口争夺完整流程 |
