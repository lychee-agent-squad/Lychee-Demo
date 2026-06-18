# 20 个官方 Demo 生成规则

本文档定义 `Lychee-Demo` 后续生成 20 个官方 demo bot 的规则。目标不是写 20 个孤立规则单测，而是生成 20 个可以在正式地图中正常跑完、可以互相混战、并且各自侧重不同规则簇的官方参考客户端。

## 1. 总目标

20 个官方 demo 必须同时满足三类目标：

1. **可运行**：每个 demo 都能在地图中从 `start` 跑到 `over`，不能依赖手工改服务端状态。
2. **可混战**：任意两个 demo 都可以对战，不应因为策略目标不同导致长期卡死、失联或无法交付。
3. **可验证**：每个 demo 都有明确的规则侧重点，并能通过 replay、events、actionResults、scoreDetail 验证其行为。

官方 demo 的定位是“参赛选手可学习的完整 bot”，不是“白盒规则测试脚本”。协议异常、非法 JSON、长度前缀错误、故意断线等内容应放入服务端回归测试，不放入这 20 个地图 demo。

## 2. 统一生成原则

### 2.1 独立 demo 原则

20 个 demo 必须彼此独立。每个 demo 都应是一个可以单独构建、单独打包、单独运行的完整客户端，不依赖其他 demo 的源码或运行时状态。

推荐结构：

所有官方 feature validation demo 统一放在 `feature-validation-demos/` 下，目录名保持 `Dxx-slug`，每个子目录仍然是可独立构建和运行的 Maven 工程。

```text
feature-validation-demos/D01-sprinter/
  -> D01ClientApplication
  -> client/
       -> NettyGameClient
       -> GameClientConfig
  -> protocol/
       -> LengthPrefixedJsonFrameDecoder
       -> LengthPrefixedJsonFrameEncoder
       -> ProtocolMessages
       -> RoleActionCommand
  -> map/
       -> MapGraph
  -> strategy/
       -> D01SprinterAgent
  -> README.md
  -> demo-metadata.yaml

feature-validation-demos/D02-safe-courier/
  -> D02ClientApplication
  -> client/
  -> protocol/
  -> map/
  -> strategy/
  -> README.md
  -> demo-metadata.yaml
```

每个 demo 自己负责：

- 连接服务端，处理 `start / inquire / error / over`。
- 生成合法 `action` 消息，自动填充 `matchId / playerId / round`。
- 解析地图、节点、边、任务、资源、天气、窗口、玩家状态。
- 维护自己的本地记忆，例如已尝试目标、窗口冷却、规则触发记录。
- 实现自己的安全兜底，防止 demo 卡死。
- 暴露自己的构建和运行命令。

允许不同 demo 之间复制必要的协议、网络、地图和动作封装代码。官方 demo 的目标是让每个样例可以被参赛选手独立拷走、独立阅读、独立修改，而不是依赖一个隐藏公共框架。

但复制不代表随意漂移。所有 demo 的协议字段、错误处理、长度前缀、动作格式和基础安全兜底必须保持一致；如果修复协议层 bug，应同步修复 20 个 demo。

### 2.2 所有 demo 必须具备交付兜底

每个 demo 都必须内置以下兜底规则：

```text
已 DELIVERED -> 只提交 WAIT、DELIVER 或 actions: []；推荐 actions: []
RETIRED -> 不再提交策略动作，只等待 over 或退出客户端
COST_BANKRUPT / RESTING -> 只提交 WAIT 或 actions: []
PROCESSING / VERIFYING / FORCED_PASSING -> 提交 actions: [] 心跳，让当前读条或强制通行继续推进
CONTESTING -> 若参与窗口且本拍可出牌，提交 WINDOW_CARD；否则 actions: [] 等价 ABSTAIN
MOVING 且 nextNodeId 存在 -> 继续 MOVE nextNodeId；没有主动暂停意图时不要提交 WAIT
WAITING 且仍在路线边上 -> 提交 MOVE nextNodeId 继续前进，或 MOVE currentNodeId 原路返回
IDLE 且当前节点存在未完成必经 processType -> 优先提交 PROCESS；BOARD 节点可兼容 dock，但默认用 PROCESS
phase = NORMAL 且未 verified -> 规划到宫门前置路线，但不得提交 VERIFY_GATE
phase = RUSH 且未 verified -> 优先规划到宫门验核点并提交 VERIFY_GATE
已 verified -> 优先规划到终点并提交 DELIVER
目标规则超过 timeoutRound 未触发 -> 放弃目标，回主线交付
目标资源/任务/窗口失败 -> 记录失败，回主线或选择备用目标
```

`WAIT` 和 `actions: []` 不能混用成同一个语义：主动 `WAIT` 会让路线边上的车队悬停；`actions: []` 是有效心跳，移动中会按当前 `moveDirection` 继续推进，窗口出牌拍中等价 `ABSTAIN`，读条、验核、强制通行和休整中会维持当前状态。任何 demo 都不能因为抢不到资源、任务过期、窗口平局、被设卡、进入休整或天气变化而停止提交有效 action 包。

### 2.3 所有 demo 必须从地图数据推导目标

禁止在策略核心中只硬编码默认地图点位。允许在默认地图 demo 中使用 `S14 / S15` 作为兼容兜底，但优先级必须是：

1. 从 `start.map.gameplay.roles` 或服务端下发角色字段读取宫门、终点、安全区、冲刺排除区。
2. 从 `start.nodes` 的 `terminal`、`type = GATE`、`processType = VERIFY`、`processType` 和站点类型推导。
3. 从 `start.edges` 或每帧 `inquire.edges` 推导合法相邻节点、路线类型、逻辑距离和单双向。
4. 从 `inquire.nodes` 覆盖资源库存、设卡、障碍、探路标记、残留税等动态状态。
5. 从 `inquire.tasks / bounties / contests / weather / players` 覆盖任务、悬赏、窗口、天气和双方状态。
6. 最后才使用默认点位兜底。

`routePaths.points` 只用于前端画线、插值和 replay 展示，不参与移动耗时、强制通行、任务距离或 RUSH 接近判断。demo 的寻路必须在节点-路线图上完成，不做自由网格寻路。

这样 demo 才能适配后续地图变体。

### 2.4 每个 demo 都要有 metadata

每个 demo 应有一份机器可读 metadata，建议使用 YAML 或 JSON。

示例：

```yaml
demoId: D14-window-duelist
displayName: 窗口决斗型
persona: 主动制造窗口并争取胜利
focusRules:
  - WINDOW_CONTEST
  - WINDOW_CARD
  - RESOURCE_WINDOW
  - TASK_WINDOW
fallback:
  maxFocusRounds: 80
  afterFocusFailed: RETURN_TO_DELIVERY
recommendedOpponents:
  - D15-draw-denier
  - D16-resource-contender
expectedEvents:
  - WINDOW_CONTEST_START
  - WINDOW_CARD_REVEAL
  - WINDOW_CONTEST_END
expectedErrorCodes:
  - OBJECT_BUSY
expectedActionResults:
  - accepted=true
mustFinish: true
mustAvoid:
  - RETIRED
  - ACTION_TOO_LATE
```

metadata 至少包含：

- `demoId`
- `displayName`
- `persona`
- `artifactId`
- `mainClass`
- `runCommand`
- `focusRules`
- `recommendedOpponents`
- `expectedEvents`
- `expectedErrorCodes`
- `expectedActionResults`
- `fallback`
- `mustFinish`
- `knownLimitations`

其中 `expectedEvents` 必须使用附录 D.8 中服务端实际写入 `events[].type` 的枚举名，例如 `RESOURCE_CLAIM`、`VERIFY_GATE_COMPLETE`、`SCOUT_MARKER_ADD`。业务拒绝不要写成伪事件，应拆成 `expectedEvents: [ACTION_REJECTED]` 和 `expectedErrorCodes: [OBJECT_BUSY]`。

### 2.5 协议同步硬约束

所有 demo 的协议层必须与《通信协议》保持一致：

1. 使用 TCP 长连接、UTF-8 JSON 和固定 5 位消息体字节长度前缀；长度按 UTF-8 body 字节数计算，不按字符数、换行符或单次 socket read 判断边界。
2. 必须处理 TCP 粘包、分包、原始 UTF-8 中文和 Unicode 转义文本；收到未知公开字段或未知事件类型时记录日志但不得解析失败。
3. 消息流程固定为 `registration -> start -> ready -> inquire/action... -> over`，并同时处理服务端即时 `error` 与下一帧 `inquire.actionResults/events`。
4. `ready.matchId` 必须等于 `start.matchId`，`ready.round` 必须等于 `start.round`。
5. 收到 `inquire.round = N` 后必须提交 `action.round = N`，`action.msg_data` 必须包含 `matchId / round / playerId / actions`；没有主动动作时也发送 `actions: []` 作为心跳。
6. 决策建议在 800 ms 内完成，服务端默认按 1000 ms 截止；不能靠超时触发系统 WAIT。
7. `start` 是静态地图入口，必须缓存 `matchId`、`seedHash`、`players`、`map`、`nodes`、`edges`、`routePaths`、`resources`、`taskTemplates`；后续 `inquire` 不重复下发这些静态配置，只同步动态状态和 `edges`。
8. 实时协议只下发 `seedHash`，不下发完整 `seed`、完整未来天气、未刷新任务、敌方未提交动作或未来 replay 帧。demo 不能读取回放文件辅助实时决策。
9. 同一结算帧最多提交 1 个主车队动作、1 个小分队动作、1 个窗口出牌动作和 1 个终局急策动作；超出同类上限会触发 `INVALID_ACTION_CONFLICT`。
10. `BREAK_ORDER` 不能作为独立动作提交，只能通过 `rushTactic = "BREAK_ORDER"` 绑定到 `BREAK_GUARD` 或 `VERIFY_GATE`，且与 `RUSH_SPEED / RUSH_PROTECT` 共享每队整局 1 次终局急策机会。

### 2.6 规则同步硬约束

demo 的策略层必须按源设计文档约束生成：

1. `round` 是权威时间口径，`tick` 只作兼容调试；天气、任务、读条、RUSH 和 over 判断都按 `round`。
2. `phase = RUSH` 才允许 `VERIFY_GATE`、`RUSH_SPEED`、`RUSH_PROTECT` 和破关令绑定；第 390 帧前不会进入 RUSH，第 450 帧未结束时必定进入 RUSH。
3. S02、S04、S05、S11、S13 等必经处理点离站前必须先完成 `PROCESS`；S14 使用 `VERIFY_GATE`，普通 `PROCESS` 不可替代。
4. `DELIVER` 只能在终点节点、`verified = true`、`goodFruit > 0`、`freshness > 0` 且未交付时提交；`VERIFY_GATE` 完成后的 `verified` 从下一结算帧生效。
5. `CLAIM_TASK(taskId)` 是 T01、T02、T04、T06、T08 的统一任务得分动作；领取资源、`PROCESS` 或 `dock` 本身不发任务分。T04 可在目标障碍节点或相邻节点处理，成功后同步清障。
6. `BOAT_RIGHT` 只是公开标记资源，不能主动 `USE_RESOURCE`，也不是 T08、登船或水路换运的钥匙。
7. 资源库存以 `inquire.nodes[].resourceStock` 为准；资源后手争抢会创建 RESOURCE 窗口并中断原领取读条，同一资源触发过一次后手争抢后再抢才返回 `OBJECT_BUSY`。
8. 天气判断使用 `weather.active/forecast` 的 `startRound` 和 `activeRound`；酷暑只放大鲜度损耗，暴雨影响水路与码头，山雾影响山路成本和 `SQUAD_SCOUT` 延迟。
9. `INTEL` 只能给近距离目标添加己方探路标记，距离用站点坐标切比雪夫距离，当前上限 15；探路标记按同队同节点 FIFO 消耗，单次读条最多减 3 秒且不叠加。
10. 小分队人手初始为 8，派出后不返还；进入 RUSH 后不能新提交远程小分队战术，已在途小分队继续结算。
11. 窗口固定 3 拍，`WINDOW_CARD` 必须绑定 `contestId` 和 `card`；无可支付牌时提交 `ABSTAIN` 或 `actions: []`，不得猜测对手未公开动作。
12. 窗口平局不按 playerId、阵营、鲜度、好果或到包顺序破平；同对象连续平局达到上限后进入冷却，GATE 冷却 6 回合，其他对象冷却 18 回合。
13. 强制通行不是瞬移，总耗时为正常路线移动耗时加额外 timeTax；只强闯道路障碍不创建 PASS 窗口，强闯敌方设卡才创建 PASS 窗口。
14. 已交付后只允许 `WAIT`、`actions: []`、系统等待或重复 `DELIVER`；其他动作会产生 `POST_DELIVER_PENALTY`，但不生效。
15. `actionResults.accepted = true` 只表示动作包没有产生 `INVALID_ACTION`，不代表资源、任务、验核或处理已经成功；demo 必须结合 `events`、下一帧状态和 `errorCode` 判断收益是否生效。

## 3. 验收硬标准

### 3.1 单体运行标准

每个 demo 对 baseline 跑一局，必须满足：

- 能完成连接、注册、ready、收包、发包。
- 能正确处理 5 位 UTF-8 字节长度前缀、粘包和分包。
- 每个 `inquire` 后能在超时前提交 action。
- 每个 action 都带正确 `matchId / playerId / round / actions`，且 `round = inquire.round`。
- 空动作心跳使用 `actions: []`，不靠断连、超时或缺包触发系统等待。
- 不出现连续长期无意义 `WAIT`。
- 不因 60 秒失联退赛。
- 能跑到 `over`。
- 能同时处理即时 `error`、下一帧 `actionResults` 和 `events`。
- 业务拒绝要识别 `ACTION_REJECTED` 事件及其 `payload.errorCode`，不能只看 `accepted = true`。
- 优先要求 `delivered = true`；若未交付，必须在日志中说明失败原因。

建议硬指标：

```text
20/20 demo 可以跑到 over
20/20 demo 不出现协议错误
20/20 demo 不因失联 RETIRED
20/20 demo 无 ACTION_TOO_LATE / ROUND_MISMATCH / MATCH_ID_MISMATCH
20/20 demo 可解析未知公开字段和未知事件
18/20 demo 以上应完成交付
每个 demo 至少触发或尝试触发自己的 focusRules
```

### 3.2 混战运行标准

每个 demo 至少配置 2 个推荐对手。推荐对局必须能稳定跑完，并触发对应规则簇。

推荐配对：

```text
D01-sprinter vs D10-guard-builder
D02-safe-courier vs D19-rush-finisher
D03-weather-router vs D09-water-trader
D04-resource-hunter vs D16-resource-contender
D05-horse-tempo vs D19-rush-finisher
D06-task-opportunist vs D17-task-contender
D07-task-farmer vs D17-task-contender
D08-obstacle-engineer vs D13-squad-disruptor
D10-guard-builder vs D11-breaker
D14-window-duelist vs D15-draw-denier
D18-gate-pressure vs D19-rush-finisher
D20-grandmaster-hybrid vs 任意 demo
```

### 3.3 Replay 验收标准

每个 demo 至少沉淀一条 golden replay。golden replay 不一定要求总分逐分一致，但必须要求关键事件稳定出现。

每条 replay 应记录：

- 地图配置
- 服务端规则版本
- 随机 seed
- `seedHash`
- 红蓝双方 demoId
- 关键 action 序列
- 关键 events
- 关键 `ACTION_REJECTED` 的 `errorCode`
- 最终 `over`
- `scoreDetail` 解释

验收脚本检查 event 时必须使用服务端真实事件枚举。以下字符串不是 `events[].type`，不能作为 expectedEvents 直接断言：`RESOURCE_CLAIM_SUCCESS`、`RESOURCE_CLAIM_START`、`VERIFY_GATE_SUCCESS`、`PROCESS_START`、`SQUAD_ORDER`、`SCOUT_MARK_APPLIED`、`TASK_RETRO_COMPLETE`、`HORSE_BUFF_CONFLICT`。其中 `HORSE_BUFF_CONFLICT`、`OBJECT_BUSY` 等是错误码，应放入 `expectedErrorCodes`。

## 4. 20 个 Demo 生成清单

### 4.1 总览表

| # | demoId | 独立工程目录 | 混战定位 | 主要规则侧重 | 推荐混战对象 | 跑图底线 |
|---:|---|---|---|---|---|---|
| 1 | D01-sprinter | `D01-sprinter/` | 冲线型 baseline | MOVE、VERIFY_GATE、DELIVER、用时分 | D10、D20 | 必须完成交付 |
| 2 | D02-safe-courier | `D02-safe-courier/` | 稳健保鲜型 | 鲜度、坏果、ICE_BOX、交付品质分 | D05、D19 | 优先完成高品质交付 |
| 3 | D03-weather-router | `D03-weather-router/` | 天气路线型 | 天气预告、天气生效、路线成本、动态重规划 | D09、D02 | 必须根据天气调整路线 |
| 4 | D04-resource-hunter | `D04-resource-hunter/` | 资源猎手型 | CLAIM_RESOURCE、库存、资源读条、OBJECT_BUSY | D16、D14 | 抢不到资源也要回主线 |
| 5 | D05-horse-tempo | `D05-horse-tempo/` | 马速节奏型 | FAST_HORSE、SHORT_HORSE、buff、移动推进 | D01、D19 | 使用马后继续交付 |
| 6 | D06-task-opportunist | `D06-task-opportunist/` | 顺路任务型 | CLAIM_TASK、processRound、expireRound、基础任务分 | D07、D17 | 只做低风险任务 |
| 7 | D07-task-farmer | `D07-task-farmer/` | 任务刷分型 | 任务刷新、任务上限、里程碑、任务封顶 | D17、D20 | 最晚回主线 |
| 8 | D08-obstacle-engineer | `D08-obstacle-engineer/` | 清障工程型 | CLEAR、T04、障碍阻挡、残留通行税 | D13、D01 | 清障后继续推进 |
| 9 | D09-water-trader | `D09-water-trader/` | 水路换运型 | PROCESS、dock、BOARD、WATER_TRANSFER、水路天气 | D03、D14 | 水路失败后回主线 |
| 10 | D10-guard-builder | `D10-guard-builder/` | 设卡防守型 | SET_GUARD、防守值、生效延迟、关键节点控制 | D11、D01 | 设卡不能耽误自身交付 |
| 11 | D11-breaker | `D11-breaker/` | 破关强攻型 | BREAK_GUARD、FORCED_PASS、PASS 窗口、悬赏 | D10、D19 | 破关失败后继续交付 |
| 12 | D12-scout-controller | `D12-scout-controller/` | 侦查控制型 | SQUAD_SCOUT、探路标记、处理减免、标记过期 | D06、D08 | 不重复侦查无效目标 |
| 13 | D13-squad-disruptor | `D13-squad-disruptor/` | 小队干扰型 | SQUAD_CLEAR、REINFORCE、WEAKEN、延迟落地 | D10、D08 | 小队失败不阻塞主车 |
| 14 | D14-window-duelist | `D14-window-duelist/` | 窗口决斗型 | RESOURCE/TASK 窗口、窗口牌、出牌成本、胜方权益 | D15、D16 | 窗口结束后回主线 |
| 15 | D15-draw-denier | `D15-draw-denier/` | 平局阻断型 | DRAW、RESTING、冷却、重复平局抑制 | D14、D17 | 不为平局牺牲交付 |
| 16 | D16-resource-contender | `D16-resource-contender/` | 资源争夺型 | 同帧 CLAIM_RESOURCE、资源窗口、库存锁定、OBJECT_BUSY | D04、D14 | 争夺失败后换目标 |
| 17 | D17-task-contender | `D17-task-contender/` | 任务争夺型 | TASK 窗口、任务冻结、保护处理、任务过期 | D07、D15 | 任务失败后回主线 |
| 18 | D18-gate-pressure | `D18-gate-pressure/` | 宫门压迫型 | VERIFY_GATE、GATE 窗口、T09、验核生效延迟 | D19、D01 | 验核后立即交付 |
| 19 | D19-rush-finisher | `D19-rush-finisher/` | 冲刺终结型 | RUSH_START、RUSH_SPEED、RUSH_PROTECT、BREAK_ORDER | D18、D02 | 急策只用一次 |
| 20 | D20-grandmaster-hybrid | `D20-grandmaster-hybrid/` | 综合高分型 | 全规则综合、scoreDetail、封顶、over、混战压力 | 任意 demo | 作为强 bot 稳定完赛 |

### 4.2 详细生成规则

### D01-sprinter：冲线型

**定位**：最快完成 S14 验核与 S15 交付。

**侧重规则簇**：

- `MOVE`
- `VERIFY_GATE`
- `DELIVER`
- 移动中续航
- 用时分

**生成规则**：

- 不主动绕路抢资源。
- 不主动做任务。
- 遇到障碍时只处理主线必经障碍。
- 已验核后立即转向终点。
- 已交付后只 `WAIT`。

**原因**：这是所有 demo 的 baseline，用来证明最小交付链路可跑通。

**推荐对手**：

- D10-guard-builder
- D20-grandmaster-hybrid

**预期事件**：

- `VERIFY_GATE_COMPLETE`
- `DELIVER_SUCCESS`

### D02-safe-courier：稳健保鲜型

**定位**：优先保护好果和鲜度，宁愿慢一点也要稳交付。

**侧重规则簇**：

- 鲜度损耗
- 好果转坏果
- `ICE_BOX`
- 天气损耗
- 交付品质分

**生成规则**：

- 鲜度低于阈值时优先使用 `ICE_BOX`。
- 天气不利时优先选择风险更低路线。
- 不主动发起高风险窗口。
- 任务和资源只在不明显影响交付时处理。

**原因**：验证最终鲜度、好果数和交付品质分，而不是只看速度。

**推荐对手**：

- D05-horse-tempo
- D19-rush-finisher

**预期事件**：

- `RESOURCE_USE`
- `GOOD_TO_BAD`
- `DELIVER_SUCCESS`

### D03-weather-router：天气路线型

**定位**：根据天气预告和生效天气动态调整路线。

**侧重规则簇**：

- 天气预告
- 天气生效
- 路线类型成本倍率
- 水路/山路/官道切换
- 天气结束后的路线恢复

**生成规则**：

- 读取 `weather.forecast` 和 `weather.active`。
- 对受惩罚路线类型提高代价。
- 允许绕路，但必须设置最大绕路预算。
- 天气风险解除后恢复正常最短路。

**原因**：天气是策略输入，不是展示效果。该 demo 用来证明客户端会根据天气重规划。

**推荐对手**：

- D09-water-trader
- D02-safe-courier

**预期事件**：

- `MOVE_PROGRESS`

**预期状态断言**：

- `weather.forecast[]` 出现已进入预告期的天气。
- `weather.active[]` 出现按 `startRound <= round < startRound + activeRound` 生效的天气。
- 路线选择随 `HEAVY_RAIN / MOUNTAIN_FOG / HOT` 的影响调整。

### D04-resource-hunter：资源猎手型

**定位**：主动绕路获取高价值资源，再回交付主线。

**侧重规则簇**：

- 资源库存公开
- `CLAIM_RESOURCE`
- 资源读条
- 资源入库
- `OBJECT_BUSY`

**生成规则**：

- 根据资源价值和绕路成本选择资源点。
- 到达资源点后领取最有价值资源。
- 如果资源被抢或 busy，放弃当前资源并回主线。
- 不为了低价值资源牺牲交付。

**原因**：资源是大多数策略的基础收益来源，也是窗口争夺的入口。

**推荐对手**：

- D16-resource-contender
- D14-window-duelist

**预期事件**：

- `RESOURCE_CLAIM`
- `ACTION_REJECTED`

**预期错误码**：

- `OBJECT_BUSY`

### D05-horse-tempo：马速节奏型

**定位**：围绕马类资源建立速度优势。

**侧重规则簇**：

- `FAST_HORSE`
- `SHORT_HORSE`
- 移动推进量
- buff 剩余时间
- 马类 buff 覆盖或冲突

**生成规则**：

- 优先争夺马类资源。
- 在长边或终段前使用马类资源。
- 避免无意义覆盖已有移动 buff。
- 若遇到冲突错误，记录并回退主线。

**原因**：速度类资源直接影响移动物理，必须有官方策略示范。

**推荐对手**：

- D01-sprinter
- D19-rush-finisher

**预期事件**：

- `RESOURCE_CLAIM`
- `RESOURCE_USE`
- `BUFF_OVERWRITE`

**预期错误码**：

- `HORSE_BUFF_CONFLICT`

### D06-task-opportunist：顺路任务型

**定位**：只做顺路、低风险、不过期的任务。

**侧重规则簇**：

- `CLAIM_TASK`
- `processRound`
- `expireRound`
- 任务完成
- 基础任务分

**生成规则**：

- 只处理当前位置或轻微绕路的任务。
- 任务剩余时间不足时放弃。
- 正在处理任务时等待结算。
- 任务失败后回交付主线。

**原因**：这是选手最容易学习和复用的任务策略。

**推荐对手**：

- D07-task-farmer
- D17-task-contender

**预期事件**：

- `PROCESS_PROGRESS`
- `TASK_COMPLETE`

### D07-task-farmer：任务刷分型

**定位**：主动追求任务分和里程碑奖励。

**侧重规则簇**：

- 任务刷新
- 活跃任务上限
- 任务得分
- 任务里程碑
- 任务分封顶

**生成规则**：

- 主动选择高价值任务路线。
- 追求 60/90/110 分等里程碑阈值。
- 设置最晚回主线时间。
- 如果任务争夺风险过高，切回交付。

**原因**：验证任务分不是简单加分，而是有阈值、封顶和交付联动。

**推荐对手**：

- D17-task-contender
- D20-grandmaster-hybrid

**预期事件**：

- `TASK_COMPLETE`
- `TASK_REFRESH`
- `DELIVER_SUCCESS`

### D08-obstacle-engineer：清障工程型

**定位**：主动处理障碍，降低己方路线成本。

**侧重规则簇**：

- `CLEAR`
- T04 清障任务
- 障碍阻挡
- 残留通行税
- 主车清障和小队清障的关系

**生成规则**：

- 优先清理主线必经障碍。
- 若 T04 可完成，尝试通过主车清障拿分。
- 清障后继续推进，不反复操作同一障碍。
- 记录残留税对对手或己方路径的影响。

**原因**：障碍横跨路线、任务、分数和小队，是规则组合点。

**推荐对手**：

- D13-squad-disruptor
- D01-sprinter

**预期事件**：

- `OBSTACLE_CLEAR`
- `OBSTACLE_RESIDUAL_TAX`
- `TASK_COMPLETE`

### D09-water-trader：水路换运型

**定位**：走水路路线，争取码头与换运收益。

**侧重规则簇**：

- `PROCESS`
- `dock` 兼容
- `BOARD`
- `WATER_TRANSFER`
- 水路天气惩罚
- 船班窗口

**生成规则**：

- 优先选择水路或水路转线。
- 到码头节点后使用正式 `PROCESS`，兼容时可测试 `dock`。
- 暴雨时降低水路优先级。
- 船班争夺失败后回主线。

**原因**：码头和水路动作层级较复杂，需要官方 bot 固化写法。

**推荐对手**：

- D03-weather-router
- D14-window-duelist

**预期事件**：

- `PROCESS_PROGRESS`
- `PROCESS_COMPLETE`
- `DOCK_CONTEST_WIN`

**预期状态断言**：

- `weather.active[]` 中出现影响水路或码头的 `HEAVY_RAIN` 时降低水路优先级。

### D10-guard-builder：设卡防守型

**定位**：在关键节点设卡，拖慢对手。

**侧重规则簇**：

- `SET_GUARD`
- 防守值
- 设卡生效延迟
- 护卫行动点
- 关键节点控制

**生成规则**：

- 只在关键汇合点设卡。
- 设卡不能阻断自身交付主线。
- 资源不足或节点已有设卡时不重复提交。
- 设卡后立即回到交付或任务主线。

**原因**：设卡是主动对抗的基础策略。

**推荐对手**：

- D11-breaker
- D01-sprinter

**预期事件**：

- `GUARD_SET`
- `MOVE_PROGRESS`
- `NODE_ENTER`

### D11-breaker：破关强攻型

**定位**：针对对手设卡，选择破关或强行通行。

**侧重规则簇**：

- `BREAK_GUARD`
- `FORCED_PASS`
- PASS 窗口
- 攻坚成功/失败
- 破关悬赏

**生成规则**：

- 检测下一跳敌方设卡。
- 若资源足够，优先 `BREAK_GUARD`。
- 若资源不足但时间紧，使用 `FORCED_PASS`。
- 攻坚失败或休整结束后继续交付。

**原因**：破关策略可以和设卡 demo 形成稳定对抗。

**推荐对手**：

- D10-guard-builder
- D19-rush-finisher

**预期事件**：

- `GUARD_BREAK`
- `PASS_CONTEST_WIN`
- `PASS_CONTEST_DEFENDED`

### D12-scout-controller：侦查控制型

**定位**：通过小分队侦查关键节点，降低后续处理成本。

**侧重规则簇**：

- `SQUAD_SCOUT`
- 探路标记
- 处理时间减免
- 标记消耗
- 标记过期

**生成规则**：

- 优先侦查主线前方关键节点。
- 不重复侦查已有有效标记节点。
- 主车经过标记节点时优先触发适用处理动作。
- 若标记过期或目标失效，继续主线。

**原因**：侦查规则不是立即收益，必须通过完整路径才能看出价值。

**推荐对手**：

- D06-task-opportunist
- D08-obstacle-engineer

**预期事件**：

- `SQUAD_SCOUT`
- `SCOUT_MARKER_ADD`
- `SCOUT_MARKER_APPLY`
- `SCOUT_MARKER_CONSUME`
- `TASK_COMPLETE` 或 `PROCESS_COMPLETE`

### D13-squad-disruptor：小队干扰型

**定位**：使用小分队清障、削弱、增援，制造异步战术影响。

**侧重规则簇**：

- `SQUAD_CLEAR`
- `SQUAD_REINFORCE`
- `SQUAD_WEAKEN`
- 延迟落地
- 目标失效
- 同帧结算顺序

**生成规则**：

- 若主线有障碍，优先提前 `SQUAD_CLEAR`。
- 若对方设卡，尝试 `SQUAD_WEAKEN`。
- 若己方设卡存在，尝试 `SQUAD_REINFORCE`。
- 小分队动作失败时不重复同一无效目标。

**原因**：小分队是异步系统，最需要混战场景验证。

**推荐对手**：

- D10-guard-builder
- D08-obstacle-engineer

**预期事件**：

- `SQUAD_DISPATCH`
- `SQUAD_FAILED`
- `OBSTACLE_CLEAR`

### D14-window-duelist：窗口决斗型

**定位**：主动制造窗口争夺，并尝试通过出牌获胜。

**侧重规则簇**：

- RESOURCE 窗口
- TASK 窗口
- 三拍窗口
- 窗口牌克制
- 出牌成本
- 胜方权益

**生成规则**：

- 优先靠近对方也可能争抢的资源或任务。
- 窗口中根据资源和鲜度选择可支付的强牌。
- 若无可支付牌，提交 `ABSTAIN` 或回避窗口。
- 窗口结束后无论胜负都回主线。

**原因**：窗口是核心博弈系统，该 demo 给出正向争胜模板。

**推荐对手**：

- D15-draw-denier
- D16-resource-contender

**预期事件**：

- `WINDOW_CONTEST_START`
- `WINDOW_CARD_REVEAL`
- `WINDOW_CONTEST_END`

### D15-draw-denier：平局阻断型

**定位**：通过窗口平局阻断对方获得关键权益。

**侧重规则簇**：

- `DRAW`
- 三拍同分
- 双方休整
- 重复平局冷却
- `WINDOW_DRAW_RETRY_LIMIT`

**生成规则**：

- 在窗口中倾向复制或预测对方出牌，制造平局。
- 平局后记录对象冷却，不立即重复争夺。
- 达到重复平局上限后改走主线。
- 不为了平局牺牲最终交付。

**原因**：窗口平局是明确规则，且能防止实现方用顺序偷偷判胜。

**推荐对手**：

- D14-window-duelist
- D17-task-contender

**预期事件**：

- `WINDOW_CONTEST_DRAW`
- `WINDOW_CONTEST_REPEAT_SUPPRESSED`

**预期状态断言**：

- 平局后双方进入 `RESTING`，且休整期间只提交 `WAIT` 或 `actions: []`。

### D16-resource-contender：资源争夺型

**定位**：专门和对手争同一高价值资源。

**侧重规则簇**：

- 同帧 `CLAIM_RESOURCE`
- RESOURCE 窗口
- 资源库存锁定
- 胜方领取
- 后手 `OBJECT_BUSY`

**生成规则**：

- 观察对方位置和目标资源，选择可同帧抵达或同帧领取的资源点。
- 若触发窗口，按窗口策略出牌。
- 若变成后手 busy，记录并寻找下一个资源。
- 争夺失败后回交付主线。

**原因**：资源争夺是最常见的玩家交互，应有专门 bot。

**推荐对手**：

- D04-resource-hunter
- D14-window-duelist

**预期事件**：

- `WINDOW_CONTEST_START`
- `RESOURCE_CLAIM`
- `ACTION_REJECTED`

**预期错误码**：

- `OBJECT_BUSY`

### D17-task-contender：任务争夺型

**定位**：围绕高价值任务和对手争夺处理权。

**侧重规则簇**：

- TASK 窗口
- 任务过期冻结
- 胜方保护
- 保护期成功/失败
- 任务失败

**生成规则**：

- 选择高价值活跃任务作为目标。
- 若对手也在同任务附近，尝试同帧争夺。
- 窗口胜利后继续保护处理。
- 窗口平局或保护失败后回主线。

**原因**：任务争夺比资源争夺多了过期和保护，是高复杂度规则。

**推荐对手**：

- D07-task-farmer
- D15-draw-denier

**预期事件**：

- `TASK_CONTEST_WIN`
- `TASK_PROTECTION_START`
- `TASK_EXPIRE`

### D18-gate-pressure：宫门压迫型

**定位**：终段压宫门，争验核节奏。

**侧重规则簇**：

- `VERIFY_GATE`
- GATE 窗口
- 验核下一帧生效
- T09 宫门催运
- 宫门争夺胜负

**生成规则**：

- 中前期保持可交付节奏。
- 后期贴近宫门，尝试与对手形成同帧验核。
- 验核成功后立即转向终点。
- 如果宫门窗口失败，休整后重试或回主线。

**原因**：宫门是终局分水岭，对战时非常容易影响胜负。

**推荐对手**：

- D19-rush-finisher
- D01-sprinter

**预期事件**：

- `GATE_CONTEST_WIN`
- `VERIFY_GATE_COMPLETE`
- `DELIVER_SUCCESS`

### D19-rush-finisher：冲刺终结型

**定位**：保留资源到宫宴冲刺阶段，终局爆发完成交付。

**侧重规则簇**：

- 宫宴冲刺触发
- `RUSH_SPEED`
- `RUSH_PROTECT`
- `BREAK_ORDER`
- 急策一次上限
- T09 追溯

**生成规则**：

- 中前期不过度消耗终局关键资源。
- 冲刺阶段根据距离和鲜度选择急策。
- 已用急策后不重复提交。
- 终段若遇设卡，可在合法动作上绑定 `BREAK_ORDER`。

**原因**：终局急策是胜负逆转点，也是规则歧义较多的区域。

**推荐对手**：

- D18-gate-pressure
- D02-safe-courier

**预期事件**：

- `RUSH_START`
- `RUSH_TACTIC_USE`
- `DELIVER_SUCCESS`

### D20-grandmaster-hybrid：综合高分型

**定位**：综合使用资源、任务、路线、窗口、小队和冲刺，作为官方强 bot。

**侧重规则簇**：

- 全规则综合
- 分数最大化
- `scoreDetail`
- 任务/悬赏封顶
- over 胜负
- 混战压力测试

**生成规则**：

- 基于当前局势动态权衡速度、任务、资源和对抗。
- 领先时保守交付，落后时增加任务和窗口争夺。
- 所有高风险动作必须有回主线阈值。
- 已交付后只 `WAIT`，避免交付后惩罚。

**原因**：该 demo 是选手参考的最高阶样板，也是服务端混战压力测试对象。

**推荐对手**：

- 任意 demo

**预期事件**：

- `DELIVER_SUCCESS`
- `TASK_COMPLETE`
- `RESOURCE_CLAIM`
- `WINDOW_CONTEST_START`
- `RUSH_START`

## 5. 代码生成约束

生成或实现这 20 个 demo 时，应遵守以下约束：

1. **工程独立**：每个 demo 都必须能独立构建、独立打包、独立运行，不依赖其他 demo 的源码。
2. **先安全后个性**：先保证交付，再追求规则侧重点。
3. **所有动作可解释**：每次动作都应输出 reason 日志。
4. **失败也要可解释**：资源被抢、任务过期、窗口失败、busy、invalid 都要记录。
5. **避免隐藏知识**：不能读取服务端未公开 seed、未来天气、未来任务或对手未提交动作。
6. **不要依赖唯一地图**：默认地图可作为兜底，但策略应优先读取地图配置。
7. **不要追求每局都触发所有规则**：每个 demo 有侧重点，规则覆盖通过推荐配对完成。
8. **复制要一致**：如果多个 demo 复制了协议、Netty、JSON、MapGraph 或动作封装代码，协议行为必须保持一致；修复基础 bug 时必须同步到全部 demo。
9. **协议封装统一**：所有 demo 都必须生成或复制同一套 5 位长度前缀编解码、UTF-8 body 计长、粘包分包处理和未知字段容忍逻辑。
10. **状态机先行**：策略入口先按 `players[].state`、`delivered`、`retired`、`verified`、`phase`、`currentProcess`、`contests` 判定可提交动作，再进入个性策略。
11. **每帧动作分类**：动作构造器必须显式区分主车队、小分队、窗口出牌、终局急策 4 类，禁止同类动作超过 1 个。
12. **地图缓存明确**：`start` 静态数据建 `MapGraph`，每帧用 `inquire.edges` 和 `inquire.nodes` 动态覆盖；`routePaths` 只能用于日志、README 或 replay 可视化说明。
13. **必经处理优先**：当前节点存在必经 `processType` 且本次停靠未完成时，策略不得直接离站；先提交 `PROCESS`，宫门用 `VERIFY_GATE`，BOARD 节点只把 `dock` 当兼容别名。
14. **事件与错误分层**：`events[].type`、`actionResults.result`、`payload.errorCode` 和即时 `error.msg_data.errorCode` 必须分开建模，不能用字符串拼接混在同一字段。
15. **任务动作统一**：所有普通皇榜任务得分都通过 `CLAIM_TASK(taskId)` 触发；生成器不得用 `PROCESS`、`CLAIM_RESOURCE`、`dock` 或 `BOAT_RIGHT` 替代 T06/T08/T04 得分动作。
16. **终局急策守门**：`RUSH_SPEED / RUSH_PROTECT / BREAK_ORDER` 只在 `phase = RUSH` 且 `rushTacticUsedCount` 未达上限时尝试；已有马类 buff 时不得空放 `RUSH_SPEED`。
17. **窗口安全出牌**：窗口策略必须先检查自己是否为 `contests[].participants`，再根据可支付成本选择 `YAN_DIE / QIANG_XING / XIAN_GONG / BING_ZHENG / ABSTAIN`；不可支付时显式弃权。
18. **golden replay 可复验**：每个 demo 的 README 或 metadata 必须写清 golden replay 要检查的 `events`、`errorCodes`、状态字段、关键 action 序列和最终 `scoreDetail`。

## 6. 推荐开发顺序

第一阶段：基础可运行 demo。

```text
D01-sprinter
D02-safe-courier
D03-weather-router
D04-resource-hunter
D06-task-opportunist
```

第二阶段：地图收益和对抗基础。

```text
D05-horse-tempo
D07-task-farmer
D08-obstacle-engineer
D09-water-trader
D10-guard-builder
D11-breaker
```

第三阶段：小队、窗口和争夺。

```text
D12-scout-controller
D13-squad-disruptor
D14-window-duelist
D15-draw-denier
D16-resource-contender
D17-task-contender
```

第四阶段：终局和综合强 bot。

```text
D18-gate-pressure
D19-rush-finisher
D20-grandmaster-hybrid
```

每一阶段完成后都应运行单体冒烟和推荐配对混战，不要等 20 个全部写完才验证。

## 7. 完成定义

20 个官方 demo 全部完成时，应满足：

```text
20/20 demo 可独立构建
20/20 demo 可独立启动连接服务端
20/20 demo 单体可跑到 over
20/20 demo 无协议错误
20/20 demo 无失联退赛
20/20 demo 无 `ACTION_TOO_LATE / ROUND_MISMATCH / MATCH_ID_MISMATCH`
20/20 demo 不因未知字段、未知事件或业务拒绝崩溃
18/20 demo 以上可完成交付
20/20 demo 有 metadata
20/20 demo 有 README 或文档说明
20/20 demo 至少有 1 条 golden replay
每个核心规则簇至少被 2 个推荐对局覆盖
D20 可作为综合强 bot 与任意 demo 对战
```

核心规则簇包括：

- 协议生命周期
- 5 位长度前缀与 UTF-8 字节计长
- start 静态缓存与 inquire 动态覆盖
- 地图寻路
- 移动与 WAIT
- `actions: []` 心跳
- 必经 PROCESS 与 PROCESS_REQUIRED
- 天气与鲜度
- 好果转坏果与 COST_BANKRUPT
- 资源领取与使用
- OBJECT_BUSY 与业务拒绝
- 皇榜任务
- 障碍清理
- 码头与水路
- 设卡与破关
- 强制通行与 PASS 窗口
- 小分队
- 探路标记 FIFO
- 窗口争夺
- 窗口平局
- 宫门验核
- 宫宴冲刺
- 终局急策共享次数
- 终局计分
