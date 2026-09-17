# 全能型 Demo 设计文档

本文描述 `all-purpose-demo` 的当前实现架构、策略模型、运行时数据流和扩展方式。它面向公开项目阅读者、后续维护者和希望基于该 Demo 调参/二次开发的参赛者。

全能型 Demo 不是 L0-L6 阶梯 Demo 的代码合集，也不是针对某个固定地图或固定对手写死的脚本。它的定位是一个可调参的强策略参赛程序：同一套 Java 决策器读取地图、天气、任务、资源、设卡、窗口、小分队、Rush 等实时信息，再通过 JSON profile 和阈值矩阵切换行为强度。

## 设计目标

- 稳定参赛：完成 TCP 连接、注册、ready、inquire/action、over 全生命周期。
- 地图自适应：从服务端下发的 map/nodes/edges 中建立图，不依赖固定节点编号；默认节点只作为兼容兜底。
- 策略可调参：优先通过 `ALL_PURPOSE_PROFILE`、`ALL_PURPOSE_STRENGTH` 和策略 JSON overlay 调参，而不是修改 Java 代码。
- 强度可分层：同一套规划器支持从保活、稳定交付、资源任务，到全规则对抗和冠军强档。
- 对抗可解释：每回合动作由明确的优先级和阈值触发，日志中能看到 intent、opponentProfile、action reason。
- 公开可维护：协议、地图、策略、战术、恢复记忆尽量分层；新增规则时不破坏稳定交付底线。

非目标：

- 不复制官方 L0-L6 Demo 的源码。
- 不依赖对手名称做正式比赛决策；名称提示只适合作为本地验证的冷启动弱信号，真正对局中应以可见行为信号为准。
- 不把地图路线、资源点、任务点写死到业务逻辑中。

## 目录结构

```text
all-purpose-demo/
├── README.md
├── start.sh
├── start.bat
├── src/main/java/com/huawei/game/demo/official/allpurpose/
│   ├── AllPurposeClientApplication.java
│   ├── AllPurposeConfig.java
│   ├── AllPurposeDemoAgent.java
│   ├── client/
│   ├── map/
│   ├── protocol/
│   ├── selfplay/
│   ├── strategy/
│   └── support/
├── src/main/resources/strategy/all-purpose-winrate.json
└── docs/
    ├── all-purpose-demo-design.md
    └── diagrams/
```

图文件同时提供 SVG 和 PNG。Markdown 中优先引用 SVG，PNG 可用于发布页、演示材料或不支持 SVG 的平台。

| 图 | SVG | PNG |
| --- | --- | --- |
| 总体架构 | `diagrams/all-purpose-architecture.svg` | `diagrams/all-purpose-architecture.png` |
| 启动注册时序 | `diagrams/all-purpose-startup-sequence.svg` | `diagrams/all-purpose-startup-sequence.png` |
| 每回合决策时序 | `diagrams/all-purpose-inquire-sequence.svg` | `diagrams/all-purpose-inquire-sequence.png` |
| 决策优先级流程 | `diagrams/all-purpose-decision-flow.svg` | `diagrams/all-purpose-decision-flow.png` |

## 总体架构

![All-Purpose Demo Architecture](diagrams/all-purpose-architecture.svg)

系统分为三层：

- Runtime Boundary：比赛服务端、启动脚本、环境变量、策略 JSON、回放和日志。
- Client Shell：Spring Boot 启动、Netty TCP 客户端、长度前缀 JSON 编解码、协议 envelope 和动作构造器。
- Agent Core：全能型策略主体，包括地图寻路、策略表、对手画像、主决策流水线、战术模块、恢复记忆和离线自博弈工具。

关键原则是“服务端状态权威，客户端只做一拍动作决策”。Demo 不维护一套独立游戏世界，而是在每次 `inquire` 中读取服务端下发的真实状态，再把本地记忆作为辅助信息，例如已处理站点、失败动作、窗口出牌模式、PROCESS 冲突退避等。

## 启动与注册

![Startup and Registration Sequence](diagrams/all-purpose-startup-sequence.svg)

启动入口同时支持 Unix 和 Windows：

```bash
target/start.sh <playerId> <backendHost> <backendPort>
```

```bat
target\start.bat <playerId> <backendHost> <backendPort>
```

服务端只需要传三项位置参数：`playerId`、服务端 IP、服务端端口。策略参数由脚本默认值或环境变量控制：

```text
ALL_PURPOSE_PROFILE
ALL_PURPOSE_STRENGTH
ALL_PURPOSE_CONFIG
```

配置解析顺序：

1. 读取位置参数或 `--player-id/--backend-host/--backend-port`。
2. 读取 `ALL_PURPOSE_*` 或对应命令行参数。
3. 加载打包内置的 `strategy/all-purpose-winrate.json`。
4. 如果 `ALL_PURPOSE_CONFIG` 存在，按 overlay 方式覆盖内置策略表。
5. 根据 `ALL_PURPOSE_PROFILE` 解析语义 profile。
6. 只有显式提供 `ALL_PURPOSE_STRENGTH` 时才覆盖 profile 自带强度。

连接建立后，`NettyGameClient` 自动发送 `registration`；收到 `start` 后调用 `AllPurposeDemoAgent.onStart` 初始化地图图结构和比赛记忆，再发送 `ready`。

## 每回合决策时序

![Per-Round Inquire Decision Sequence](diagrams/all-purpose-inquire-sequence.svg)

每个 `inquire` 回合只做一次完整决策：

1. `NettyGameClient` 解包服务端 JSON，并把 `msg_data` 交给 `AllPurposeDemoAgent`。
2. Agent 调用 `refreshRoundMemory`，更新地图边、障碍、地图角色、处理站点、窗口事件、失败动作和退避状态。
3. 读取己方 `playerState`，选择 `StrategyIntent`，识别对手画像。
4. 基于天气和 profile route bias 构造 `WeatherRouteContext`，更新 `MapGraph` 的动态寻路权重。
5. `chooseMainAction` 产出主车队动作。
6. 如果 profile 和 strength 允许，再附加窗口牌和小分队动作。
7. `ProtocolMessages.action` 包装成服务端协议要求的 `action` envelope。
8. 服务端在下一回合通过 `events` 和 `actionResults` 反馈结算结果。

动作结构上，Demo 遵守“一个主车队动作 + 可选窗口动作 + 可选小分队动作”的约束。已交付、移动中、处理中、争夺中、休整中等状态会优先被生命周期门控拦截，避免发送服务端必然拒绝的动作。

## 决策优先级

![Decision Flow and Fallback Ladder](diagrams/all-purpose-decision-flow.svg)

主决策是一条保守的 fallback ladder。越靠上越接近规则安全边界，越靠下越偏机会收益。

1. 生命周期门控：已交付则 `WAIT`；移动中继续向 `nextNodeId` 移动；忙碌状态等待服务端结算。
2. 站点边界：强制处理站点先 `PROCESS`；到达验核点先 `VERIFY_GATE`；验核后到终点 `DELIVER`。
3. 紧急策略：终局速度/保鲜 Rush、关键点主动设卡。
4. 本地得分：当前位置可领取任务、当前位置高价值资源。
5. 冲突响应：敌方 guard、道路障碍、破关悬赏、强制通行。
6. 远端绕路：任务链、任务竞速、资源争夺。
7. 稳定交付：没有更优机会时，使用 Dijkstra 走向验核点或终点。

这条优先级的核心是“任何贪分和对抗都必须能回退到交付路线”。如果任务、资源、设卡或破关的估值不足，就不会牺牲基础交付节奏。

## 核心模块

### Client Shell

`AllPurposeClientApplication` 负责组装运行时对象：

- `AllPurposeConfig.RuntimeConfig`：解析 player、host、port、profile、strength、configPath。
- `AllPurposeStrategyTables`：加载内置策略表和可选 overlay。
- `AllPurposeDemoAgent`：持有 playerId 和策略表。
- `NettyGameClient`：建立 TCP 连接并驱动消息循环。

`start.sh` 和 `start.bat` 的职责是为比赛服务端提供稳定入口。两者都把服务端传入的三个位置参数透传给 Java jar，同时允许用脚本顶部默认值或环境变量切换策略 profile。

### Protocol Layer

协议层包含三类职责：

- `LengthPrefixedJsonFrameDecoder` / `LengthPrefixedJsonFrameEncoder`：处理长度前缀 JSON 帧。
- `ProtocolMessages`：构造 `registration`、`ready`、`action` envelope。
- `RoleActionCommand`：提供类型化动作 builder，例如 `moveTo`、`claimTask`、`setGuard`、`windowCard`、`rushSpeed`。

业务层不直接拼接裸 JSON 字符串，避免字段遗漏、拼写错误和动作格式漂移。

### Map & Route Engine

`MapGraph` 从 `start.map.edges` 或兼容字段 `edges` 初始化图，并在每回合接收 `inquire.edges` 的增量边信息。核心寻路算法是 Dijkstra：

- route type 会映射成接近服务端移动 tick 的成本倍率。
- 天气命中的路线类型会被加倍惩罚。
- `routeBiases` 支持按 profile 或对手画像偏好/惩罚路线。
- 普通寻路会跳过障碍节点；必要时 `nextHopAllowingBlocked` 给障碍极高惩罚，用于 CLEAR/FORCED_PASS fallback。

当前路线倍率：

| Route Type | 成本倾向 |
| --- | ---: |
| `ROAD` / `OFFICIAL_ROAD` / `PALACE_ROAD` | 1.38 |
| `WATER` | 1.25 |
| `MOUNTAIN` | 1.78 |
| `BRANCH` | 1.55 |

`WeatherRouteContext` 读取 `weather.active` 和 `weather.forecast`，输出两类信号：

- `penalizedRouteTypes`：服务端天气造成的路线惩罚。
- `routeBiases`：策略表根据天气、路线类型和对手画像给出的偏好。

### Map Role Discovery

正式地图会变化，因此 Agent 会优先从地图节点角色中识别：

- 验核点。
- 宫前处理点。
- 终点。
- 关键关隘/设卡点。
- PROCESS 站点。
- 侦查优先节点。

代码中仍保留少量 `S10/S11/S13/S14/S15` 兜底值，只用于旧地图或测试数据缺少角色字段时保证可运行。正常比赛地图应由服务端下发角色信息驱动。

### Strategy Engine

`AllPurposeStrategyTables` 是全能型 Demo 的调参核心。它管理：

- `objective`：胜率、得分、交付率、规则覆盖等权重。
- `modules`：task/resource/guard/window/squad/rush 等模块开关。
- `thresholds`：任务、资源、Rush、设卡、破关、小队、画像等阈值。
- `routeBiases`：路线和天气维度的成本偏置。
- `taskBonuses`：任务类型额外估值。
- `resourceValues`：资源估值。
- `contestCards`：窗口三拍出牌策略。
- `profiles`：语义 profile 和继承关系。
- `opponentProfile*`：按对手画像覆盖阈值、意图、路线、窗口牌和资源/任务估值。

`StrategyTuning` 在 Agent 和策略表之间提供一层语义化访问，把 intent bias 转换成可直接用于阈值调整的数值，避免在主决策里到处写重复计算。

### Profile Model

内置 profile 是同一套规划器的参数矩阵：

| Profile | 行为定位 |
| --- | --- |
| `idle-connection` / `l0` | 注册 ready 后只保活 `WAIT` |
| `baseline-delivery` / `l1` | 稳定移动、PROCESS、验核、交付 |
| `resource-runner` / `l2` | 加入资源和天气处理 |
| `task-racer` / `l3` | 加入任务和基础窗口 |
| `contest-controller` / `l4` | 加入设卡、破关、强通、小分队 |
| `full-rules-runner` / `l5` | 全规则但比冠军档保守 |
| `advanced-full-rules` / `l6` | 高阶全规则，默认不是 100 强度 |
| `winrate` | 默认冠军强档，追求胜率 |

`l0..l6` 是兼容别名，不代表 Java 里有对应硬编码分支。新增风格时推荐在 JSON 里写：

```json
{
  "profiles": {
    "custom-task-racer": {
      "extends": "task-racer",
      "strength": 58,
      "thresholds": {
        "xianGongFreshness": 88
      }
    }
  }
}
```

### Opponent Profiling

`OpponentProfile` 把对手识别为若干行为画像：

- `PASSIVE_FINISHER`
- `RESOURCE_ROUTE`
- `TASK_RACER`
- `WATER_TASK_RACER`
- `COMBAT_CONTROLLER`
- `ADVANCED_FULL_RULES`
- `CHAMPION`
- `UNKNOWN`

识别信号来自可见对局状态，例如任务分、资源库存、小队使用、guard 行动点、Rush 使用、是否走水路等。策略表可以针对某个画像覆盖 intent、路线偏置、窗口牌、资源估值和任务估值。

公开比赛中不应依赖对手名称。若本地验证配置了名称 hint，它只应作为弱冷启动信号；强行为证据必须优先。

### Main Decision Pipeline

`AllPurposeDemoAgent.chooseMainAction` 是主车队动作裁决器。它不是一次性打分所有动作，而是按风险从低到高逐层尝试：

- 生命周期和 busy 状态。
- 当前位置合法动作。
- 交付边界动作。
- Rush 和主动设卡。
- 当前位置任务/资源。
- 敌方 guard、悬赏、障碍。
- 任务绕路。
- 资源绕路。
- 默认交付路线。

这种结构的好处是可解释、易调参、出错时影响范围有限。缺点是类体仍然较大，后续可以把每类策略拆成独立 module，但当前已把策略表、路线天气、JSON 工具等公共逻辑拆出。

### Resource Module

资源模块处理：

- 当前节点资源领取。
- 远端高价值资源绕路。
- `ICE_BOX` 保鲜。
- 马类移动 buff 使用。
- `INTEL` 探路目标选择。
- 窗口燃料类资源保留。
- CLAIM_TASK 前置资源预算。

资源是否值得拿由 `resourceValues`、`remoteResourceMinValue`、`resourceDetour*`、当前鲜度、是否已验核、是否进入 finish-only 模式共同决定。

### Task Module

任务模块处理：

- 当前低风险任务领取。
- 远端任务绕路。
- 水路任务链。
- 后处理任务链。
- 任务竞速压力。
- 对手是否明显先完成任务。
- 任务分达到目标后的降权。

任务估值不是只看任务分，还会扣除到达成本、处理成本、过期风险、资源门槛和对手领先风险。水路任务链和冠军型对手会触发更激进的争抢预算。

### Guard & Anti-Guard Module

设卡模块处理：

- 关键关点主动设卡。
- 任务点拦截设卡。
- 领先后跳过主动设卡，避免牺牲交付节奏。
- 敌方 guard 的 `BREAK_GUARD`。
- `FORCED_PASS` 作为破关收益不足或时间紧迫时的 fallback。
- 破关悬赏路线。

关键设计是先判断对手是否已经越过关点，避免在无效位置空设卡。若地图没有固定下游集合，则通过图距离比较对手和关点到目标的剩余成本。

### Window Contest Module

窗口模块处理服务端下发的 `contests`：

- 根据 `contestType` 和 `roundIndex` 选择配置牌序。
- 根据资源和鲜度检查是否能出牌。
- 对特定画像启用反镜像窗口策略。
- 记忆 `WINDOW_CARD_REVEAL`，识别对手重复模式。
- 某些窗口可绑定破令验核节奏。

窗口动作作为附加动作发送，不应挤占主车队动作。

### Squad Module

小分队模块处理：

- `SQUAD_SCOUT`：探路优先节点。
- `SQUAD_CLEAR`：清理路线前方障碍。
- `SQUAD_REINFORCE`：己方低防 guard 且对手逼近时支援。
- `SQUAD_WEAKEN`：路线前方敌方 guard 削弱。

模块会记录已派出的订单，避免同一节点重复消耗小分队。

### Rush Module

Rush 模块在后期或局势压力下触发：

- `RUSH_SPEED`：缩短移动或交付节奏。
- `RUSH_PROTECT`：鲜度低且进入关键阶段时保鲜。
- 领先保护：更早收束到验核/交付。
- 落后追赶：更早打开 Rush 触发线。

Rush 不是无条件开启，受 `rushDeliveryClockRound`、`rushDeliveryDistanceCost`、`rushProtectFreshness`、领先/落后分差等参数控制。

### Recovery Memory

恢复记忆用于让 Agent 不在同一个错误上反复撞墙：

- PROCESS 冲突后按回合退避。
- CLAIM_RESOURCE 失败后记录 abandoned claim。
- CLAIM_TASK 资源不足时区分可恢复和不可恢复。
- MOVE 被 guard 阻挡后记录 blocked guard。
- guard 被清除后从阻挡集合移除。
- 窗口揭牌后记录对手模式。

这些状态只辅助下一拍决策，服务端仍然是唯一权威状态源。

## 配置与调参边界

推荐调参顺序：

1. 先选择 profile，例如 `winrate`、`task-racer`、`contest-controller`。
2. 再调 strength，决定模块粗粒度启用范围。
3. 再用外部 JSON overlay 调 thresholds、intentBiases、resourceValues、taskBonuses。
4. 最后针对对手画像调 `opponentProfile*` 覆盖。

强度门槛的大致含义：

| Strength | 行为范围 |
| ---: | --- |
| 0 | 只保活，每回合 `WAIT` |
| 1-20 | 稳定移动、验核、交付 |
| 21-40 | 增加资源和天气 |
| 41-60 | 增加任务和窗口 |
| 61-80 | 增加设卡、破关、强通、小分队 |
| 81-100 | 完整启用 Rush、窗口博弈和高压策略 |

公开使用时，应尽量保留“策略只改配置”的边界。Java 代码适合做协议适配、规则新增、模块重构和 bugfix；策略强弱实验应优先落在 JSON。

## 可变地图适配原则

地图会变化，因此新增策略必须遵守：

- 不把任务点、资源点、设卡点写死成固定节点。
- 通过节点角色、节点类型、动态字段和图距离判断价值。
- 起点和终点可以由正式规则固定，但代码仍应从服务端 map 中读取终点角色。
- 只把旧节点编号作为兼容兜底，不作为正式策略依据。
- 所有绕路预算使用 route cost，而不是边数量。
- 天气影响必须进入寻路成本。

## 可靠性约束

全能型 Demo 的几个硬约束：

- 已交付后不再发送窗口/小队/Rush 等附加动作。
- 移动中只延续服务端给出的 `nextNodeId`。
- 忙碌状态不抢发新动作。
- 主车队动作只选择一个。
- 附加动作只能是窗口牌和小分队动作。
- 找不到己方状态时发送 `WAIT`。
- 找不到可达路径时发送 `WAIT`，不盲发非法 MOVE。
- 服务端拒绝动作后进入本地退避或 abandon 记忆，减少重复错误。

## 测试策略

当前测试覆盖方向：

- 配置解析和 profile 强度覆盖。
- start 脚本参数和 Windows/Unix 兼容。
- 地图图搜索、障碍、路线成本、天气路线偏置。
- 策略表加载、profile 继承、对手画像覆盖。
- JSON 支持工具。
- Agent 主流程关键动作选择。

推荐本地验证命令：

```bash
mvn -q test
mvn -q -DskipTests package
```

若修改策略参数，还应至少跑：

- 正反手对 L1-L6。
- 对外部强 Demo 的正反手。
- 自己和自己对战，观察是否出现同步死锁、PROCESS 重试、窗口空耗。
- 地图替换验证，确认没有固定节点依赖。

## 扩展建议

后续公开维护时，建议按以下顺序演进：

1. 把 `AllPurposeDemoAgent` 的大方法继续拆分为 `DeliveryModule`、`TaskModule`、`ResourceModule`、`GuardModule`、`WindowModule`、`SquadModule`、`RushModule`。
2. 为每个模块定义统一接口，例如 `Optional<RoleActionCommand> propose(Context ctx)`。
3. 引入 `DecisionContext`，集中承载 playerState、inquireData、round、weather、graph、opponentProfile。
4. 把硬编码字符串动作逐步收敛成 enum 或常量。
5. 为策略 JSON 增加 schema 或校验器，提前发现拼写错误。
6. 把 self-play 结果写成标准报告格式，支持批量参数搜索。
7. 继续削弱名称 hint 权重，正式比赛配置中可完全关闭名称 hint。
8. 为公开文档补充“如何写一个新 profile”的教程。

## 维护原则

- 业务逻辑不要因为某个对手短期表现而写特殊分支。
- 对局中只能使用服务端实时下发的可见信息。
- 地图相关判断必须先看动态 map，再考虑兼容兜底。
- 所有新规则都要先进入策略表或模块边界，再接入主决策。
- 新增高风险策略时，要保留稳定交付 fallback。
- 文档、README、策略 JSON 和测试应随代码同步更新。
