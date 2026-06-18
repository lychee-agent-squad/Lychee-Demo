# D17-task-contender：任务争夺型

## 定位

D17 优先处理当前节点任务，并主动向高价值活跃任务移动，目标是触发 `TASK_WINDOW`，验证任务争夺、保护处理和任务过期。

## 强应用规则

- `CLAIM_TASK`
- `TASK_WINDOW`
- `TASK_CONTEST_WIN`
- `TASK_PROTECTION_START`
- `TASK_EXPIRE`

## 核心决策

```text
当前节点有活跃任务 -> 立即 CLAIM_TASK
相邻节点是清障任务且被障碍占用 -> 从邻点 CLAIM_TASK，避免 MOVE 撞障碍
被障碍占用的普通任务目标 -> 跳过该任务，回主线或找其他任务
附近任务未过期且收益可接受 -> 主动绕行
任务被拒/过期 -> 记录 taskContestTargets 和 abandonedTasks
无法处理任务 -> 回 VERIFY_GATE / DELIVER 主线
```

## 构建与运行

```bash
mvn package -f D17-task-contender/pom.xml
java -jar D17-task-contender/target/official-d17-task-contender-java-client.jar --player-id=17
```

## 推荐对战

| 对手 | 验证内容 |
|------|---------|
| D07-task-farmer | 高价值任务争夺 |
| D15-draw-denier | TASK_WINDOW 平局、休整与冷却 |
