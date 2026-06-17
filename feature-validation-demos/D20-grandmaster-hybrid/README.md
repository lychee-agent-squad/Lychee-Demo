# D20-grandmaster-hybrid：综合高分型

## 定位

D20 是综合强 bot 样板，保留 D14 的资源、任务、设卡、破卡、小队和窗口逻辑，并加入 `grandmasterMode` 和终局急策。结束时记录 `SCORE_DETAIL` 供复盘。

## 强应用规则

- `SCORE_DETAIL`
- `WINDOW_CONTEST`
- `CLAIM_RESOURCE`
- `CLAIM_TASK`
- `RUSH_SPEED`
- `RUSH_PROTECT`

## 核心决策

```text
有窗口 -> grandmasterMode=WINDOW_CONTEST
进入 RUSH -> grandmasterMode=RUSH_FINISH，并提交终局急策
鲜度偏低 -> grandmasterMode=PROTECT_FRUIT
任务窗口期 -> grandmasterMode=TASK_SCORE
无特殊压力 -> BALANCED 主线推进
```

## 构建与运行

```bash
mvn package -f D20-grandmaster-hybrid/pom.xml
java -jar D20-grandmaster-hybrid/target/official-d20-grandmaster-hybrid-java-client.jar --player-id=20
```

## 推荐对战

| 对手 | 验证内容 |
|------|---------|
| D14-window-duelist | 综合策略中的窗口处理 |
| D18-gate-pressure | 宫门压力下的综合决策 |
| D19-rush-finisher | 终局急策选择和交付节奏 |
