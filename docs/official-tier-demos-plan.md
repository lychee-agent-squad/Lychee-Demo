# 5 个官方阶梯 Demo + L6 冠军样例计划

本文档定义从现有 20 个 `feature-validation-demos` 和 L5/L6 调优经验中收敛出 5 个官方阶梯 demo 的计划。5 个 demo 的目的不是覆盖所有规则细节，而是作为官方排行榜门槛分阶段牵引参赛选手对战和冲击排行榜：每一级都能稳定完赛，同时主动制造冲突、惩罚模板策略，逼选手逐步补齐策略能力。

`L6-champion-planner` 是额外迁入的冠军强化样例，不改变 L1-L5 的阶梯定位。它用于给选手展示 L5 之上的参赛级综合策略：多轮黑盒回归、任务燃料保留、窗口压制、宫门错峰、后程冲刺和稳定交付共同工作。

## 1. 设计目标

5 个官方阶梯 demo 要承担几件事：

1. **排行榜牵引**：让选手有清晰成长路线，从“能完赛”一路打到“能冲榜”。
2. **对战压力**：从 L1 开始就主动干扰选手，避免官方 demo 变成单机跑图样例。
3. **阶段教学**：每一级只暴露一批新的主要矛盾，帮助选手知道下一步该优化什么。
4. **反模板门槛**：默认选手会用 Claude Code、Codex 或类似工具快速生成可运行 bot，官方 demo 不能被朴素 AI 模板轻易打穿。

这 5 个 demo 不替代 20 个 feature validation demo：

- 20 个 demo 用来验证规则簇和边界行为。
- 5 个 demo 用来做官方排行榜阶梯、日常对战训练和选手冲榜参照。

### 1.1 当前实现校准结果

当前 `official-tier-demos/` 已按独立工程落地 L1-L5，并额外迁入 L6。默认强度按“先稳定完赛，再逐级加压”校准：

| Demo | NORMAL 默认强度 | D20 快检结果 |
|---|---|---|
| L1 `starter-blocker` | `maxTaskClaims=1`、`maxGuardAttempts=2`、`forcePassAfterRound=70` | L1 vs D20 为 486:488，D20 vs L1 为 488:486，保持有来有回 |
| L2 `resource-interceptor` | `maxTaskClaims=2`、`maxGuardAttempts=2`、`forcePassAfterRound=70` | L2 正反手样本均胜 D20，满足稳定打过 D20 的目标 |
| L3 `score-raider` | `maxTaskClaims=3`、`maxGuardAttempts=3`、`forcePassAfterRound=60` | L3 vs D20 为 498:457 |
| L4 `contest-controller` | `maxTaskClaims=3`、`maxGuardAttempts=3`、`forcePassAfterRound=60` | L4 vs D20 为 496:456 |
| L5 `leaderboard-champion` | `maxTaskClaims=3`、`maxGuardAttempts=3`、`forcePassAfterRound=60` | L5 vs D20 为 492:45，样本中 D20 未交付 |
| L6 `champion-planner` | 独立冠军强化策略表 `l6-champion-v1` | 迁入 `official-tier-demos/L6-champion-planner`，详细回归见其 `SELF_PLAY_SUMMARY.md` |

L3-L5 的 HIGH/PUNISHER 档位继续提高任务、设防和强闯压力，可用于后续榜单压测。反向长局验证曾在本机并发验证负载下触发 harness 墙钟超时，未作为强度结论。

### 1.1.1 前缀压制矩阵基线

补充要求：阶梯强度不能只满足相邻关系，还必须满足前缀压制关系，即 `L2 > L1`、`L3 > L2/L1`、`L4 > L3/L2/L1`、`L5 > L4/L3/L2/L1`。当前基线使用正反手各一场验证，且要求双方都正常完赛。

验证 run：

```text
/Users/wangminghai/projects/teamCompetition/feature-validation-runs/official-prefix-dominance-fast-final-20260619-075854
```

结果：20/20 通过，`failures=[]`。

| 对局 | 红方分 | 蓝方分 | 胜方 | 是否符合高阶压制 | 完赛 |
|---|---:|---:|---|---|---|
| L2 vs L1 | 497 | 459 | L2 | 是 | 双方完赛 |
| L1 vs L2 | 456 | 497 | L2 | 是 | 双方完赛 |
| L3 vs L1 | 530 | 456 | L3 | 是 | 双方完赛 |
| L1 vs L3 | 460 | 498 | L3 | 是 | 双方完赛 |
| L3 vs L2 | 543 | 497 | L3 | 是 | 双方完赛 |
| L2 vs L3 | 497 | 544 | L3 | 是 | 双方完赛 |
| L4 vs L1 | 544 | 457 | L4 | 是 | 双方完赛 |
| L1 vs L4 | 446 | 520 | L4 | 是 | 双方完赛 |
| L4 vs L2 | 542 | 495 | L4 | 是 | 双方完赛 |
| L2 vs L4 | 496 | 541 | L4 | 是 | 双方完赛 |
| L4 vs L3 | 525 | 486 | L4 | 是 | 双方完赛 |
| L3 vs L4 | 493 | 553 | L4 | 是 | 双方完赛 |
| L5 vs L1 | 545 | 460 | L5 | 是 | 双方完赛 |
| L1 vs L5 | 459 | 544 | L5 | 是 | 双方完赛 |
| L5 vs L2 | 544 | 495 | L5 | 是 | 双方完赛 |
| L2 vs L5 | 497 | 544 | L5 | 是 | 双方完赛 |
| L5 vs L3 | 552 | 492 | L5 | 是 | 双方完赛 |
| L3 vs L5 | 493 | 553 | L5 | 是 | 双方完赛 |
| L5 vs L4 | 508 | 413 | L5 | 是 | 双方完赛 |
| L4 vs L5 | 414 | 509 | L5 | 是 | 双方完赛 |

本轮为满足前缀压制矩阵补充的关键策略约束：

- L3 增加前方占用/即将进入处理点的绕行惩罚，避免跟在 L2 后面排队丢任务分。
- L4/L5 在同起点争首段时优先占据 S03 清洁支路，避免把 S03/S07 的保鲜路线让给低阶 demo。
- L4/L5 从 S03/S07 等清洁支路继续前进时惩罚倒退节点，避免回 S02 触发重复 `PROCESS_REQUIRED`。
- L4/L5 在当前节点已有对手同场时跳过当前资源争夺，避免窗口平局后反复触发 `WINDOW_DRAW_RETRY_LIMIT` 而无法完赛。

### 1.2 AI 生成型选手能力假设

后续难度设计不再假设选手从零手写客户端，而是假设中等水平选手可以用 AI 在短时间内生成具备以下能力的 bot：

```text
能完成 TCP/JSON 协议接入
能读取 start/inquire/scoreDetail
能做最短路或加权图搜索
能稳定完成 S14 验核和 S15 交付
能基于资源类型和任务分做简单贪心
能在失败后回主线
能用日志和 replay 让 AI 快速修复明显 bug
```

因此，官方阶梯 demo 的目标不是打败“不会跑图”的选手，而是逐级压制以下 AI 常见模板：

```text
直跑模板：只做 gate -> terminal
资源贪心模板：看到马/冰鉴就绕路
任务贪心模板：看到高分任务就追
单模块强模板：只会窗口、只会设卡、只会 rush
无对手模型模板：只优化己方总分，不预测对手下一步
无反制模板：被设卡、窗口平局、对象占用后只会重试或等待
```

每一级都必须至少针对一种 AI 模板产生稳定惩罚，而不只是演示一个规则点。

### 1.3 进一步拔高后的对手假设

难度继续上调后，官方 demo 要默认选手不只是“一次性生成代码”，而是会让 AI 帮他做 2-3 轮迭代：

```text
第一轮：生成可运行客户端、最短路、资源/任务贪心
第二轮：喂 replay 和日志，让 AI 修复非法动作、补回主线兜底
第三轮：根据官方 demo 对局结果，调参数、加特判、补对手模型
```

因此，官方 demo 不能只靠固定套路取胜。每一级都应该具备两个特征：

```text
对朴素模板有明显压制
对经过 AI 迭代的中强模板仍能制造新问题
```

这意味着 L1-L5 的难度要整体向现有 L4/L5/L6 靠拢：L1 是入门淘汰线，不是教程；L3 开始应能压制大多数单目标贪心 bot；L5 应成为官方守门员，逼选手做正反手稳定性、对手建模和多目标权衡。

## 2. 难度曲线

| 阶段 | Demo 名称 | 难度定位 | 核心压力 | 选手被迫学会 |
|---|---|---|---|---|
| L1 | `official-l1-starter-blocker` | 入门淘汰线 | 稳定完赛 + 关键路径设卡 + 直跑节奏识别 + 简单反破卡 | 不被顺路阻挡打断、会处理设卡、不能只会 gate -> terminal |
| L2 | `official-l2-resource-interceptor` | 资源否决与反贪心 | 抢马、抢冰鉴、资源窗口、资源 denial、诱饵识别、轻量路径封锁 | 资源估值、资源争夺、被抢后的止损、识别诱饵资源 |
| L3 | `official-l3-score-raider` | 分数经济压制 | 抢任务、抢清障/码头处理点、任务窗口、反任务贪心、里程碑卡位 | 任务收益、里程碑、路线经济、任务失败回流、总分而非单点贪心 |
| L4 | `official-l4-contest-controller` | 强对抗多线控制 | 窗口、小队、设卡、破关、多点干扰、领先/落后切换、反单模块强 bot | 多线决策、窗口牌、小队时序、攻防切换、反单模块强 bot |
| L5 | `official-l5-leaderboard-champion` | 官方守门员级冲榜标杆 | 综合强策略、终局急策、宫门错峰、领先保护、针对 D15/D19/D20/L6 与 AI 综合规划器 | 冲榜优化、终局节奏、对手建模、正反手稳定性、接近排行榜上游 |

推荐目标胜率梯度从“温和教学”提升为“排行榜门槛”：

```text
L1 vs 直跑/朴素 AI 模板: 80%-90%
L2 vs L1: 78%-88%
L3 vs L2: 75%-85%
L4 vs L3: 72%-82%
L5 vs L4: 70%-82%
L5 vs D20 / L6 风格强 bot: 不追求稳定碾压，但必须能稳定完赛、保持接近分差，并在正反手中拿到可见胜场
```

不追求 100% 碾压。低一级 demo 应该有机会通过地图、天气、局部窗口或失误反制赢一小部分局，这样选手才会觉得“能追上”。但每一级都必须能稳定惩罚低一级的核心短板，尤其是 AI 生成型选手常见的贪心、重试、单目标优化和无对手模型。

## 3. 通用硬约束

每个官方阶梯 demo 都必须满足：

1. **独立工程**：每个 demo 独立 Maven 工程、独立 jar、独立 README、独立 metadata。
2. **稳定完赛**：所有主动冲突都不得破坏自身交付兜底。
3. **主动冲突**：每一级都至少有一种主动干扰选手的策略。
4. **可解释日志**：每次关键动作输出 reason，便于选手复盘。
5. **公开信息决策**：不能读取隐藏 seed、未来天气、未来任务或对手未提交动作。
6. **地图自适应**：优先读取 `start.map.gameplay.roles`，再 fallback 到默认 `S14/S15`。
7. **心跳正确**：移动/读条/休整中优先使用合法 action 包，不靠断连或超时触发系统等待。
8. **失败止损**：资源被抢、任务过期、窗口平局、`OBJECT_BUSY`、`TASK_PROTECTED` 等都要能回主线。
9. **反模板能力**：每一级都要明确针对至少一种 AI 常见模板，并在验收中证明能稳定惩罚它。
10. **正反手检验**：关键验收对局必须跑红蓝互换，避免只靠 playerId、红方顺序或偶然 seed 获胜。
11. **不靠 bug 获胜**：不得依赖断连、协议异常、重复非法动作、服务端已知顺序偏置或隐藏字段。
12. **冲突有上限**：主动干扰必须有退出条件，不能为了压制对手把自己拖进稳定 0:0。

通用安全兜底：

```text
DELIVERED -> actions: [] 或 WAIT
RETIRED -> 不再提交策略动作
MOVING -> 继续 MOVE nextNodeId
PROCESSING / VERIFYING / FORCED_PASSING / RESTING -> actions: [] 心跳
CONTESTING -> 能出牌就 WINDOW_CARD，否则 actions: []
未 verified -> 规划到 gate
已 verified -> 规划到 terminal
冲突目标超时 -> 放弃冲突，回交付主线
```

## 4. 能力来源映射

| 阶梯 demo | 主要继承能力 | 参考来源 |
|---|---|---|
| L1 `starter-blocker` | 稳定交付、动态建图、顺路设卡、直跑节奏识别 | D01、D03、D10、D13 |
| L2 `resource-interceptor` | 资源领取、冰鉴/马类使用、资源争夺、资源 denial、轻量设卡 | D02、D04、D05、D16、D10、L6 资源过滤经验 |
| L3 `score-raider` | 任务选择、任务里程碑、清障、水路/码头、任务窗口、任务失败回流 | D06、D07、D08、D09、D17、L6 任务优先级经验 |
| L4 `contest-controller` | 窗口牌、小队、设卡、破关、平局处理、多线干扰、领先/落后切换 | D10-D17、D15、D19 |
| L5 `leaderboard-champion` | 综合强策略、宫门压迫、RUSH、BREAK_ORDER、领先保护、正反手稳定性 | D18、D19、D20、L5/L6 自博弈经验 |
| L6 `champion-planner` | 参赛级综合策略、任务燃料保留、真实 route-cost、宫门错峰、过程退避、黑盒回归止损 | D01-D20 黑盒矩阵、L6 多轮自博弈与定向回归 |

## 5. 代码量预估

以下预估基于当前 demo 仓已有独立工程的规模，不统计 `target/` 和生成物。现有参考值大致为：

```text
当前 l1-finish: 约 1.3k 行
当前 l2-resource-route: 约 1.7k 行
当前 l3-combat-squad: 约 1.9k 行
当前 l4-competitive-planner: 约 2.1k 行
当前 l5-grandmaster-planner: 约 3.0k 行
当前 l6-champion-planner: 约 5.5k 行
```

由于新的五档难度继续上调，且每个 demo 都是独立工程、不共享代码底座，最终代码量应按“旧 L4-L6 级别”估算：

| 阶段 | 预计总代码量 | main Java | test Java | 配置/脚本/README | 主要新增复杂度 |
|---|---:|---:|---:|---:|---|
| L1 `starter-blocker` | 2.0k-2.6k 行 | 1.2k-1.6k | 0.5k-0.7k | 0.2k-0.3k | 动态建图、关键路径识别、设卡/反破卡、正反手测试 |
| L2 `resource-interceptor` | 2.8k-3.8k 行 | 1.8k-2.4k | 0.7k-1.0k | 0.3k-0.4k | 资源估值、资源 denial、诱饵过滤、资源窗口止损 |
| L3 `score-raider` | 3.8k-5.2k 行 | 2.5k-3.4k | 0.9k-1.3k | 0.4k-0.5k | 任务收益模型、里程碑规划、任务 denial、处理点争夺 |
| L4 `contest-controller` | 5.2k-7.2k 行 | 3.4k-4.8k | 1.3k-1.8k | 0.5k-0.6k | 对手类型识别、窗口牌策略、小队时序、设卡/破关/强闯组合 |
| L5 `leaderboard-champion` | 7.5k-10.0k 行 | 4.8k-6.4k | 1.9k-2.8k | 0.7k-0.9k | scoreDetail 差额决策、risk mode、D15/D19/D20/L6 对策、策略表 |
| L6 `champion-planner` | 实际约 7.3k 行 | 参赛级综合实现 | 定向回归测试 | README/metadata/策略表/启动脚本 | 作为 L5 之上的冠军样例，不纳入五级阶梯代码量目标 |

代码量不是越大越好，但如果要达到“AI 生成型选手不容易一把打穿”的门槛，L4/L5 不应继续停留在 2k-3k 行级别。低于上述规模也可以，但必须用更强的策略表、测试矩阵和复盘工具补足复杂度。

每个 demo 的建议文件结构：

```text
client/            TCP 连接、注册、ready、收发帧
protocol/          长度头、消息模型、动作构造
map/               地图建图、最短路、路线评分
world/             inquire/start 状态投影
strategy/          本级核心策略
strategy/tables/   可调权重、关键节点、风险阈值
tests/             协议、地图、策略单测和正反手回归
README.md          定位、运行方式、推荐对手、已知限制
demo-metadata.yaml 规则焦点、期望事件、推荐验收
```

## 6. L1: official-l1-starter-blocker

### 6.1 定位

L1 是入门 demo，但它不再是友好沙包。它要传递的第一条信息是：这不是单机竞速游戏。即使是第一级官方 bot，也会识别对手直跑节奏，在保证自己完赛的前提下提前占据关键路径并顺路阻挡对手。

L1 的目标对手不是手写新手，而是“AI 生成的直跑/稳交付模板”。如果一个选手只让 AI 生成 gate -> terminal 最短路，L1 应该能稳定制造时间税、设卡处理压力或路线改道压力。

### 6.2 行为优先级

```text
P0: 保证自己不退赛、不超时、不非法
P1: 完成宫门验核和终点交付
P2: 预测对手直跑路线上的关键汇合点
P3: 在顺路关键节点 SET_GUARD，优先阻断 gate 前后路径
P4: 被设卡时选择绕路、BREAK_GUARD 或 FORCED_PASS 的最简单可行策略
P5: 如果对手明显领先，允许一次轻量绕行设卡；如果自己交付风险上升，立即回主线
P6: 不主动任务、不主动复杂窗口、不主动远距离追人
```

### 6.3 主动冲突规则

L1 只做一种可解释冲突：关键路径设卡。它不追人、不刷任务，但会把设卡放在对直跑模板最难受的位置。

触发条件：

```text
当前节点是关键汇合点或对手可能经过点
当前节点没有己方/敌方有效设卡
己方 goodFruit 足够
距离 gate/terminal 仍有安全余量
本局设卡次数未超过上限
对手尚未通过该节点，或对手仍可能被该节点影响
```

建议关键点：

```text
S10 / S11 / S13 / S14
```

实现时应优先从地图和对手路线推导，默认图下才 fallback 到这些点。

轻量绕行设卡只允许在以下条件同时满足时触发：

```text
绕行成本 <= 预计可制造的对手时间税
己方仍可在安全回合内完成 VERIFY_GATE + DELIVER
本局还没有触发过绕行设卡
对手是直跑、低冲突或缺少 BREAK_GUARD 行为的模板
```

### 6.4 不做什么

- 不为了设卡绕大路。
- 不主动抢资源。
- 不主动做皇榜任务。
- 不主动制造窗口。
- 不使用复杂小队。
- 不连续设卡把自己拖进 0:0。

### 6.5 验收

关键事件：

```text
SET_GUARD
VERIFY_GATE_COMPLETE
DELIVER_SUCCESS
```

最低指标：

```text
对 D01-sprinter: 完赛率 100%
对 D01-sprinter / 直跑 AI 模板: 正反手综合胜率 80%-90%
对 D01-sprinter: 至少 80% 对局发生 SET_GUARD 或等价阻挡事件
对 L0/直跑选手: 明显制造路径或时间压力，且不能只靠红方顺序优势获胜
对 D11-breaker: 不能被破卡模板稳定反杀，至少保持可交付和接近分差
```

## 7. L2: official-l2-resource-interceptor

### 7.1 定位

L2 延续 L1 的阻挡风格，但把主战场从道路节点推进到资源点。它不是“自己拿资源”的教学 bot，而是资源否决 bot：选手想舒服拿马、拿冰鉴，L2 会抢；选手被 AI 贪心诱导去拿低价值资源，L2 会利用这个绕路窗口扩大交付或分数优势。

### 7.2 行为优先级

```text
P0: 保证交付兜底
P1: 抢高价值资源 FAST_HORSE / ICE_BOX / SHORT_HORSE
P2: 预判对手资源路线，优先否决会改变比赛节奏的资源
P3: 如果对手也靠近资源点，尝试同帧 CLAIM_RESOURCE 触发 RESOURCE_WINDOW
P4: 对低价值资源保持克制，利用对手贪心绕路时推进主线或设卡
P5: 拿到马类资源后择机使用，压缩时间
P6: 拿到 ICE_BOX 后在鲜度阈值附近使用，保持交付品质
P7: 顺路关键点继续 SET_GUARD，但设卡次数低于 L1 或更保守
```

### 7.3 主动冲突规则

资源拦截触发：

```text
资源点库存 > 0
资源类型在高价值列表
己方到达成本可接受
对手距离该资源点也较近，或资源价值足够高
不会错过 gate/terminal 最晚回主线时间
该资源能显著改变速度、鲜度或关键窗口胜负
```

资源争夺失败止损：

```text
ACTION_REJECTED / OBJECT_BUSY -> 记录对象，冷却 N 回合
WINDOW_DRAW -> 不连续死磕，回主线或换资源
窗口失败 -> 若资源点仍顺路可重试一次，否则放弃
```

资源 denial 触发：

```text
对手正在向高价值资源点移动
己方可以更早或同帧抵达
抢到资源后即使自己不用，也能显著降低对手路线收益
不会让己方错过任务/验核/交付安全线
```

### 7.4 不做什么

- 不追低价值 `INTEL`。
- 不为了资源牺牲交付。
- 不做任务刷分。
- 不做深度小队干扰。
- 不被低价值资源诱饵带离主线。

### 7.5 验收

关键事件：

```text
CLAIM_RESOURCE
RESOURCE_CLAIM_SUCCESS
WINDOW_CONTEST_START
ACTION_REJECTED / OBJECT_BUSY
RESOURCE_USE
DELIVER_SUCCESS
```

最低指标：

```text
对 L1: 正反手综合胜率 78%-88%
对 D04-resource-hunter: 能稳定产生资源争夺或资源拦截
对 D05-horse-tempo: 能抢夺或干扰马类节奏
对资源贪心 AI 模板: 能通过抢关键资源或放弃诱饵资源拉开分差
平均交付率 >= 90%，不能因为抢资源频繁未交付
```

## 8. L3: official-l3-score-raider

### 8.1 定位

L3 把选手从“交付优化”拉到“总分优化”，但它不只是自己刷任务。它会主动抢任务、抢处理点、抢清障和码头收益，并专门惩罚任务贪心模板：对手只看任务分、不看返主线成本时，L3 要么抢掉关键任务，要么利用对手绕路窗口建立交付和资源优势。

### 8.2 行为优先级

```text
P0: 保证交付兜底
P1: 追求 60/90/110 等任务分里程碑，同时维护交付安全线
P2: 优先抢高价值或即将影响里程碑的任务
P3: 预测对手任务目标，对对手正在靠近的任务尝试同帧 CLAIM_TASK，制造 TASK_WINDOW
P4: 对任务贪心对手执行 denial：抢关键任务、抢处理点、或转主线拉开时间/鲜度差
P5: 顺路处理 T04 清障、BOARD、WATER_TRANSFER、PASS_TRANSFER 等处理点
P6: 中后期强制回主线，避免任务贪心导致未交付
P7: 保留 L1/L2 的轻量设卡和资源拦截，但优先级低于任务经济
```

### 8.3 主动冲突规则

任务抢夺触发：

```text
任务 active 且未过期
任务分能推动里程碑或显著提高 deliveryFactor
己方到任务点成本可接受
对手也在任务点附近，或任务价值足够高
任务处理时间 + 返主线时间 < 安全阈值
任务失败后仍能切回次优任务或交付主线
```

处理点抢夺：

```text
码头 / 水路换运 / 清障点 / 宫前处理点具备收益
对手也可能争夺该处理点
失败后仍有回主线方案
```

反任务贪心策略：

```text
如果对手绕远追高分任务，L3 不盲目跟随
若能低成本抢到任务，则抢任务并触发窗口
若抢任务成本过高，则转而抢主线资源、设卡或提前验核
若对手任务路线会错过交付安全线，则不干预，直接扩大交付分差
```

### 8.4 不做什么

- 不在低价值任务上无限纠缠。
- 不为任务窗口牺牲交付。
- 不做 L4 级别的多小队组合。
- 不被高分但远距离任务诱导离开交付安全线。

### 8.5 验收

关键事件：

```text
CLAIM_TASK
TASK_COMPLETE
TASK_WINDOW
TASK_PROTECTION_START
OBSTACLE_CLEAR
PROCESS_COMPLETE
DELIVER_SUCCESS
```

最低指标：

```text
对 L2: 正反手综合胜率 75%-85%
平均 taskScore 高于 L2
至少部分对局触发任务争夺或处理点冲突
对 D07-task-farmer / D17-task-contender: 能形成任务争夺，而不是被动让分
对任务贪心 AI 模板: 能通过抢任务或利用其绕路窗口建立总分优势
完赛率 >= 88%，任务收益不能以未交付为代价
```

## 9. L4: official-l4-contest-controller

### 9.1 定位

L4 是真正的 PvP 控制 bot。它不只是在某个规则点制造冲突，而是会结合窗口、小队、设卡、破关、资源/任务争夺来控制局面。它的主要目标是打掉“单模块强 bot”：只会资源、只会任务、只会窗口、只会设卡或只会 rush 的选手，都应该被 L4 的多线切换压制。

### 9.2 行为优先级

```text
P0: 保证交付兜底
P1: 识别领先/落后状态
P2: 识别对手主策略类型：直跑、资源、任务、窗口、设卡、rush
P3: 领先时拖慢对手：设卡、窗口阻断、小队削弱
P4: 落后时抢分追赶：任务窗口、资源窗口、破关悬赏、码头处理
P5: 主动制造 RESOURCE / TASK / DOCK / PASS / GATE 窗口
P6: 根据资源状态、contestType、领先/落后状态选择窗口牌
P7: 小队提前清障、削弱敌方设卡、增援己方设卡
P8: 中后期降低冲突，锁定交付
```

### 9.3 主动冲突规则

窗口策略：

```text
优先参与高价值 RESOURCE / TASK / GATE / DOCK 窗口
根据 contestType、资源库存、guardActionPoint、鲜度和好果选择窗口牌
窗口平局后进入对象冷却，避免重复触发 WINDOW_DRAW_RETRY_LIMIT
对窗口专家不盲目对拍，必要时放弃窗口并抢主线收益
```

小队策略：

```text
主车不必停下时，提前 SQUAD_CLEAR 主线障碍
对手设卡在我方路线前方时，SQUAD_WEAKEN
己方关键设卡已存在且对手接近时，SQUAD_REINFORCE
目标失效后不重复派同类小队
```

攻防策略：

```text
己方顺路关键节点 SET_GUARD
遇敌方设卡先评估 BREAK_GUARD，资源不足或时间紧时 FORCED_PASS
PASS 窗口中优先保证通过，而不是单纯省资源
```

反单模块策略：

```text
对资源 bot: 抢关键资源或提前设卡其资源回主线路径
对任务 bot: 抢里程碑任务或在其任务返程路径设卡
对窗口 bot: 只打高价值窗口，低价值窗口直接离场
对设卡 bot: 提前派 SQUAD_WEAKEN / BREAK_GUARD，不在关口前反复 WAIT
对 rush bot: 提前保护鲜度和宫门节奏，避免终局被单点反超
```

### 9.4 不做什么

- 不做深度搜索或全局 minimax。
- 不牺牲交付去打无意义窗口。
- 不为了平局阻断长期休整。
- 不让单一控制链条把比赛拖成稳定 0:0。

### 9.5 验收

关键事件：

```text
WINDOW_CONTEST_START
WINDOW_CARD_REVEAL
WINDOW_CONTEST_END
SQUAD_CLEAR / SQUAD_WEAKEN / SQUAD_REINFORCE
SET_GUARD
GUARD_BREAK
FORCED_PASS_START
DELIVER_SUCCESS
```

最低指标：

```text
对 L3: 正反手综合胜率 72%-82%
对 D14/D15/D16/D17: 能稳定处理窗口和争夺
至少 88% 对局能完赛
对 D10/D11/D13/D15/D17: 至少覆盖设卡、破关、小队、窗口四类冲突中的三类
对单模块强 AI 模板: 不能被单一规则点稳定压制
```

## 10. L5: official-l5-leaderboard-champion

### 10.1 定位

L5 是官方冲榜标杆，不是友好的教学 bot。它要明显强于 L4，综合利用资源、任务、窗口、终局急策和宫门节奏，为排行榜提供持续追赶目标。它的对手不是普通样例，而是能用 AI 生成并反复调优的参赛级 bot；因此 L5 必须吸收 D20 与 L6 的强策略经验，成为准参赛级 benchmark。

### 10.2 行为优先级

```text
P0: 保证高完赛率
P1: 动态判断领先/落后
P2: 根据 scoreDetail 判断当前短板：任务、鲜度、好果、时间、交付倍率
P3: 领先时减少无谓冲突，保护好果和交付
P4: 小幅落后时提高风险，抢任务、抢窗口、抢宫门
P5: 明显落后时切换追分模式，优先高价值任务、GATE/PASS 窗口和 rush 组合
P6: 终局使用 RUSH_SPEED / RUSH_PROTECT / BREAK_ORDER
P7: 宫门阶段使用错峰验核 + BREAK_ORDER 绑定 VERIFY_GATE
P8: 必要时放弃低价值冲突，锁定总分
P9: 赛后可用 scoreDetail 解释得分结构
```

### 10.3 强策略来源

优先吸收现有 L5/L6 调优经验：

```text
宫门同步争夺不一定最优
错峰一拍后绑定 BREAK_ORDER 到 VERIFY_GATE 可能获得更好总分
领先时不必继续打窗口
落后时应主动争 GATE / TASK / RESOURCE 高价值窗口
高价值当前任务优先级可以高于当前资源
低价值 INTEL/BOAT 类资源不能让主线失速
更早使用 ICE_BOX 保护分数上限，不等鲜度危险才补救
RUSH_SPEED 阈值要提前到终局前的关键长边，而不是只在终点前使用
```

### 10.4 主动冲突规则

```text
领先: 控制路径、保护资源、避免送罚分
小幅落后: 抢任务和资源，争窗口
明显落后: 增加 GATE / TASK / PASS 风险动作
终局距离紧: RUSH_SPEED
终局鲜度低: RUSH_PROTECT
宫门读条关键帧: BREAK_ORDER 绑定 VERIFY_GATE
```

反强 bot 策略：

```text
对 D15 窗口阻断: 不连续死磕低价值窗口，优先交付倍率和关键任务
对 D19 rush: 提前保护鲜度和终局长边速度，避免被后段单点爆发反超
对 D20 综合: 在任务分、鲜度和时间分之间做 scoreDetail 差额决策
对 L6 风格: 减少低价值资源动作，优先高价值当前任务和主线速度
对 AI 搜索 bot: 通过可解释但多变的 risk mode 让固定权重难以稳定压制
```

### 10.5 不做什么

- 不读取隐藏信息。
- 不做过重搜索导致超时。
- 不为了演示规则而牺牲冲榜强度。
- 不把 L5 设计成只会虐低级 demo；必须对 D20/L6 风格保留真实竞争力。

### 10.6 验收

关键事件：

```text
RUSH_START
RUSH_TACTIC_USE
BREAK_ORDER_BIND
VERIFY_GATE_COMPLETE
DELIVER_SUCCESS
TASK_COMPLETE
WINDOW_CONTEST_START
```

最低指标：

```text
对 L4: 正反手综合胜率 70%-82%
对 D20-grandmaster-hybrid: 正反手至少接近分差，目标胜率不低于 50%
对 l6-champion-planner: 作为 benchmark 目标，至少能在正反手中稳定完赛、保留接近分差，并拿到可见胜场
对 D15/D19: 不能被窗口阻断或 rush 爆发稳定打崩
对 L1-L3: 稳定高胜率
完赛率 >= 95%
```

## 11. 实施阶段

### Phase 1: 规格冻结

产物：

```text
docs/official-tier-demos-plan.md
```

工作内容：

- 确认 5 个 demo 的定位。
- 确认 L1-L5 的难度曲线。
- 确认每个 demo 的行为边界和不做什么。
- 确认验收矩阵和指标。
- 确认每级要压制的 AI 模板类型和正反手验收口径。

### Phase 2: 工程骨架

推荐目录：

```text
official-tier-demos/
  L1-starter-blocker/
  L2-resource-interceptor/
  L3-score-raider/
  L4-contest-controller/
  L5-leaderboard-champion/
```

每个目录包含：

```text
pom.xml
README.md
demo-metadata.yaml
src/main/java/...
src/test/java/...
```

### Phase 3: L1-L2 实现

目标：

- L1 能稳定完赛、识别直跑节奏并关键路径设卡。
- L2 能稳定完赛、制造资源冲突，并能惩罚资源贪心模板。

验证：

```text
L1 vs D01-sprinter
L1 vs D11-breaker
L1 vs 直跑 AI 模板
L2 vs L1
L2 vs D04-resource-hunter
L2 vs D05-horse-tempo
L2 vs 资源贪心 AI 模板
```

### Phase 4: L3 实现

目标：

- L3 能抢任务、抢处理点、稳定回主线，并惩罚任务贪心模板。
- L3 的平均任务分显著高于 L2。

验证：

```text
L3 vs L2
L3 vs D06-task-opportunist
L3 vs D07-task-farmer
L3 vs D17-task-contender
L3 vs D09-water-trader
L3 vs 任务贪心 AI 模板
```

### Phase 5: L4 实现

目标：

- L4 能综合处理窗口、小队、设卡、破关。
- L4 能明显压制只会资源、任务、窗口、设卡或 rush 的单模块 bot。

验证：

```text
L4 vs L3
L4 vs D10-guard-builder
L4 vs D11-breaker
L4 vs D14-window-duelist
L4 vs D15-draw-denier
L4 vs D16-resource-contender
L4 vs D17-task-contender
L4 vs 单模块强 AI 模板
```

### Phase 6: L5 实现

目标：

- L5 作为官方冲榜标杆。
- 吸收 L5/L6 自博弈中的强策略。
- 对 L4 有稳定优势。
- 对 D15/D19/D20/L6 风格强 bot 保留真实竞争力。

验证：

```text
L5 vs L4
L5 vs D18-gate-pressure
L5 vs D19-rush-finisher
L5 vs D20-grandmaster-hybrid
L5 vs l6-champion-planner（如果该模块确认进入正式范围）
L5 vs AI 生成综合规划器模板
```

### Phase 7: 发布整理

产物：

```text
official-tier-demos/README.md
official-tier-demos/run-tier-smoke.sh
official-tier-demos/run-tier-ladder.sh
official-tier-demos/results/
```

发布前检查：

```text
5/5 独立构建通过
5/5 单体可跑到 over
5/5 不退赛
5/5 metadata 完整
5/5 README 包含策略说明、运行命令、推荐对手
L2 > L1, L3 > L2, L4 > L3, L5 > L4 的梯度基本成立
每一级正反手结果不能明显依赖红蓝方或 playerId 顺序
每一级都至少压制一个指定 AI 模板
```

## 12. 分层验证矩阵

不要用 400 场全量矩阵作为日常开发标准。阶梯 demo 的验证分三层：

### 12.1 快速冒烟

```text
L1 vs D01
L1 vs 直跑 AI 模板
L2 vs L1
L3 vs L2
L4 vs L3
L5 vs L4
```

### 12.2 核心规则压力

```text
L1 vs D11-breaker
L1 vs D10-guard-builder
L2 vs D04-resource-hunter
L2 vs D05-horse-tempo
L2 vs D16-resource-contender
L3 vs D07-task-farmer
L3 vs D17-task-contender
L3 vs D06-task-opportunist
L4 vs D14-window-duelist
L4 vs D15-draw-denier
L4 vs D13-squad-disruptor
L5 vs D18-gate-pressure
L5 vs D19-rush-finisher
L5 vs D20-grandmaster-hybrid
L5 vs l6-champion-planner
```

### 12.3 发布前扩展矩阵

```text
5 个 official-tier demo 两两对战
5 个 official-tier demo 分别对 20 个 feature-validation demo 的推荐子集
L5 对所有 20 个 feature-validation demo
L1-L5 分别对直跑、资源贪心、任务贪心、单模块强、综合规划 5 类 AI 模板
关键对局全部红蓝互换
```

## 13. 指标与报告

每次验证至少记录：

```text
matchId
redDemo
blueDemo
winner
redDelivered / blueDelivered
redTotalScore / blueTotalScore
deliverRound
taskScore
bountyScore
goodFruitScore
freshnessScore
timeScore
penalty
keyEvents
failureReason
```

建议报告格式：

| 指标 | 含义 |
|---|---|
| 完赛率 | demo 是否稳定跑到 over |
| 交付率 | demo 是否完成 DELIVER |
| 平均总分 | 冲榜能力 |
| 平均任务分 | 是否真正做了分数经济 |
| 平均交付轮次 | 速度 |
| 主动冲突率 | 是否真正给选手压力 |
| 关键事件覆盖 | 是否触发该级别核心机制 |
| 非法动作率 | 是否存在协议或策略 bug |
| 模板压制率 | 是否稳定惩罚本级目标 AI 模板 |
| 正反手稳定性 | 换红蓝方后结果是否仍接近预期 |
| 低信息对局率 | 是否产生过多 0:0、单边 0 分或无推进回合 |

主动冲突率可按事件粗略估算：

```text
SET_GUARD
CLAIM_RESOURCE 与 RESOURCE_WINDOW
CLAIM_TASK 与 TASK_WINDOW
WINDOW_CONTEST_START
SQUAD_*
BREAK_GUARD
FORCED_PASS
GATE_CONTEST_WIN
```

## 14. 实现优先级建议

建议先做 L1 和 L2，而不是一口气开 5 个，但 L1/L2 也必须按高压门槛实现，不能做成弱教学样例：

1. L1 能确定“完赛 + 关键路径设卡 + 惩罚直跑模板”的基调。
2. L2 能确定“资源否决 + 反资源贪心 + 交付兜底”的基调。
3. L3-L5 再逐级拔高。

第一批代码验收只要求：

```text
L1 独立构建、可跑、会关键路径设卡、能交付
L1 对 D01 / 直跑 AI 模板有稳定压力，且正反手都成立
L2 独立构建、可跑、会抢关键资源、会放弃诱饵资源、能交付
L2 对 L1 有明显优势，且对资源贪心模板有稳定惩罚
```

等 L1/L2 行为确认后，再展开 L3/L4/L5。
