# D20-grandmaster-hybrid：综合高分型

## 定位

D20 是综合强 bot 样板，保留 D14 的资源、任务、设卡、破卡、小队和窗口逻辑，并加入 `grandmasterMode` 和终局急策。当前版本更偏“高分压迫型”：少做后段低收益设卡，优先把 FAST_HORSE、ICE_BOX、当前高分任务和 RUSH_SPEED 转化为交付速度与鲜度收益。结束时记录 `SCORE_DETAIL` 供复盘。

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
进入 RUSH -> grandmasterMode=RUSH_FINISH，移动/等待帧才提交独立终局急策
鲜度偏低 -> grandmasterMode=PROTECT_FRUIT
任务窗口期 -> grandmasterMode=TASK_SCORE，当前位置任务优先于资源囤积
朱雀门 VERIFY_GATE -> 条件允许时把 BREAK_ORDER 绑定到验核动作
后段 S13 -> 不再主动设卡，避免牺牲交付节奏
低价值资源 -> 不抢 INTEL/通行类低收益库存，避免尾段 OBJECT_BUSY 后空等
被敌方 guard 拦截 -> 记录 blocked 节点，下一拍优先破关/强通
普通拒绝 -> 只短退避 1-2 回合，避免终局前长时间原地等待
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
