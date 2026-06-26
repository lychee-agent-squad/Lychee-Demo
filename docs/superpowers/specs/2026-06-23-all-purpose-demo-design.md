# 全能型 Demo 设计文档

## 背景

全能型 Demo 是一个独立于 L0-L6 阶梯和 D 系列验证 Demo 的参赛程序。它的目标不是教学单个规则，也不是只覆盖某个漏洞，而是作为后续长期调参、对抗、压测和策略进化的基准选手。

默认目标是胜率最高。规则覆盖、得分上限、异常处理都服务于胜率：能提高胜率的规则积极使用，收益低或风险高的规则通过配置降权。

## 目标

1. 覆盖设计文档和当前通信协议中的主要比赛场景。
2. 支持参数化优化，不靠频繁改代码调整策略强弱。
3. 默认配置追求最高胜率，可切换为高分、保守、压测等配置。
4. 对地图、资源、天气、任务、设卡、窗口、小分队、Rush、异常反馈都有明确处理。
5. 能作为后续批量对战和自动调参的基础。
6. 默认 `winrate/100` 配置必须打过 L1-L6，正反手都作为验收口径。

## 非目标

1. 不把它命名或定位为 L7。
2. 不替代 D 系列验证 Demo；D 系列仍用于单规则验证。
3. 第一阶段不实现完整自动进化器，只预留评估和参数加载边界。
4. 不为了规则覆盖牺牲默认胜率。

## 模块结构

```text
AllPurposeDemoApplication
-> NettyGameClient
-> ProtocolAdapter
-> WorldModel
-> EventMemory
-> CandidateModules
   -> FinishModule
   -> RouteModule
   -> ResourceModule
   -> TaskModule
   -> GuardModule
   -> WindowModule
   -> SquadModule
   -> RushModule
   -> RecoveryModule
-> ActionArbiter
-> SafetyNet
-> ProtocolMessages
```

### ProtocolAdapter

负责兼容服务端真实 JSON：

- start、inquire、actionResults、events、over。
- 地图字段可能来自 replay/start/inquire 的不同层级。
- `remainRound`、玩家资源、buff、节点动态字段按当前通信协议解析。
- 缺字段时提供默认值，并把风险记录到 `EventMemory`。

### WorldModel

把服务端每回合下发的 JSON 转成策略可用状态：

- 地图图结构、节点、边、处理点、终点、验核点。
- 己方状态、敌方状态、位置、移动进度、鲜度、资源、buff。
- 动态节点状态：资源、任务、guard、障碍、窗口可用性。
- 天气 active/forecast 对移动成本和鲜度损耗的影响。
- 当前 contests、窗口轮次、出牌截止回合。

WorldModel 不直接做决策，只提供查询能力，例如最短路、下一跳、目标节点价值、敌方距离估计。

### EventMemory

记录短期和整局记忆：

- 上一回合动作、失败原因和 errorCode。
- 重复失败计数，避免同一动作反复撞墙。
- 已处理站点、已领取/放弃资源、已完成/放弃任务。
- 敌方设卡位置、破关结果、强通授权。
- 窗口出牌历史和对手偏好。
- 卡死、休整、读条、缺字段等异常痕迹。

EventMemory 是可调参优化的重要基础。后续自动调参时，可以用这些指标判断失败根因。

## 策略模块

### FinishModule

胜率最高的底线模块。

- 处理 VERIFY_GATE 和 DELIVER。
- 终局强制回归主线，不再绕路拿低确定性收益。
- 鲜度过低、时间过晚、异常过多时进入保守完赛模式。
- 该模块权重不能被配置降为 0。

### RouteModule

负责移动和路径选择。

- 依据天气、边类型、障碍、guard、处理点和资源任务收益动态计算路径。
- 支持最短完赛路线、高收益绕路路线、避敌路线、冲刺路线。
- 对不可达、缺边、被 guard 阻挡等情况给出可执行替代动作。

### ResourceModule

负责资源领取和使用。

- 默认只抢高胜率资源：ICE_BOX、FAST_HORSE、SHORT_HORSE、PASS_TOKEN、OFFICIAL_PERMIT。
- BOAT_RIGHT、INTEL 等低收益资源通过配置决定是否领取。
- 马类 buff 冲突时避免重复使用。
- ICE_BOX 依据鲜度阈值、剩余路程、天气损耗动态使用。
- 同节点资源争夺时交给 WindowModule 联合决策。

### TaskModule

负责皇榜任务和高收益动态任务。

- 根据任务分值、过期回合、绕路成本、敌方距离、读条风险计算收益。
- 默认只做能提高胜率或明显提高胜负判定优势的任务。
- 任务连续失败或敌方明显领先时自动放弃。
- 若己方已完成加工点且识别到任务竞速压力，后续水路任务链不再简单因为对手领先就放弃；在 `taskChainContestLeadTolerance` 内继续进入同一水路链，争取三拍窗口、逼迫资源消耗或阻断对手连续任务分。

### GuardModule

负责设卡、攻坚、强制通行。

- 在关键汇合点、敌方必经点、敌方接近终局时主动设卡。
- 己方领先时提高拖延权重，落后时降低设卡、提高追赶。
- 遇到敌方 guard 时，在 BREAK_GUARD 和 FORCED_PASS 之间按成本、时间、资源和防御值选择。
- 重复失败后进入止损，不在同一 guard 上无限消耗。

### WindowModule

负责三拍窗口。

- 支持 RESOURCE、GATE、PASS 类型窗口。
- 根据资源成本、当前胜点、窗口轮次、对手历史出牌偏好选择牌。
- DOCK/PROCESS 类同步窗口采用期望收益模型：若对手开局未投入小队、表现为保果竞速倾向，首拍可放弃付费出牌；若对手也投入小队或出现镜像出牌，则进入主动窗口对抗。
- 成本不足时主动 ABSTAIN，避免无效动作。
- 平局或收益不够时减少投入，保护主线节奏。

### SquadModule

负责小分队相关动作。

- 侦查用于提高后续路径、窗口、guard 判断质量。
- 清障用于避免主车队浪费主动作。
- 干扰用于领先时拖慢对手，或争夺关键任务/资源时提高胜率。
- 小分队动作默认服从主线完赛和关键窗口，不抢主车队动作优先级。

### RushModule

负责终局急策。

- 接近朱雀门、兴庆宫或时间压力升高时启用。
- 根据剩余回合、鲜度、是否验核、敌方位置选择 RUSH_SPEED、RUSH_PROTECT、BREAK_ORDER。
- Rush 使用失败或收益不足时回退到普通完赛路线。

### RecoveryModule

负责突发事件和异常恢复。

- 忙碌态、读条态、休整态统一 WAIT。
- MOVE 被拒绝时重新寻路或触发破关/强通。
- PROCESS_REQUIRED 时优先补 PROCESS。
- INVALID_ACTION_CONFLICT 时降级为单主动作。
- 资源不足、buff 冲突、窗口拒绝时更新黑名单和冷却。
- 连续若干回合位置不变时触发卡死恢复。

## 决策流程

每个 inquire 回合按以下流程执行：

1. ProtocolAdapter 解析服务端 JSON。
2. WorldModel 刷新当前局面。
3. EventMemory 吸收 actionResults 和 events。
4. 每个模块生成候选动作，候选动作包含：
   - action
   - category
   - expectedValue
   - risk
   - reason
   - requiredResources
   - cooldownKey
5. ActionArbiter 根据配置权重选择动作：
   - 主车队动作最多 1 个。
   - 窗口牌最多 1 个。
   - 小分队动作按协议允许范围输出。
6. SafetyNet 做最后合法性检查。
7. ProtocolMessages 生成 action JSON。

## 配置设计

默认配置文件：

```text
src/main/resources/strategy/all-purpose-winrate.json
```

示例：

```json
{
  "profile": "winrate",
  "strength": 100,
  "objective": {
    "winRate": 1.0,
    "finalScore": 0.75,
    "deliveryRate": 1.0,
    "ruleCoverage": 0.2
  },
  "risk": {
    "maxDetourCost": 10,
    "minFreshnessReserve": 18,
    "forceFinishAfterRound": 430,
    "abandonTaskAfterFailedRounds": 2,
    "stuckRecoveryRounds": 3
  },
  "combat": {
    "guardAggression": 0.8,
    "breakGuardBias": 0.6,
    "forcedPassBias": 0.75,
    "windowAggression": 0.85,
    "squadHarassBias": 0.55
  },
  "economy": {
    "minResourceValue": 70,
    "iceBoxUseFreshness": 82,
    "horseUseBeforeRound": 360,
    "lowValueResourcePenalty": 50
  },
  "modules": {
    "task": true,
    "resource": true,
    "guard": true,
    "window": true,
    "squad": true,
    "rush": true
  }
}
```

运行时支持通过环境变量覆盖：

- `ALL_PURPOSE_PROFILE`
- `ALL_PURPOSE_STRENGTH`
- `ALL_PURPOSE_CONFIG`

`ALL_PURPOSE_CONFIG` 是局部 overlay，不要求复制整张默认策略表。根层 `modules`、`thresholds`、`resourceValues`、`taskBonuses`、`contestCards`、`routeBiases`、`intentBiases`、`opponentProfileHints`、`profileBehaviors`、`opponentProfileThresholds`、`opponentProfileIntentBiases`、`opponentProfileRouteBiases`、`opponentProfileContestCards`、`opponentProfileResourceValues`、`opponentProfileTaskBonuses` 和 `profiles` 都按“写到的覆盖、没写到的继承默认 winrate”处理；`opponentProfileHints` 按画像增量合并，`profileBehaviors` 按行为 key 替换，`opponentProfileThresholds` 按画像和阈值 key 增量合并，`opponentProfileIntentBiases` 按画像和意图 key 增量合并，`opponentProfileRouteBiases` 按画像和 `ROUTE#WEATHER` key 增量合并，`opponentProfileContestCards` 按画像和窗口类型增量合并，`opponentProfileResourceValues` 按画像和资源类型增量合并，`opponentProfileTaskBonuses` 按画像和任务处理类型增量合并，`breakOrderContestTypes` 仍按显式列表替换，便于关闭或收窄该类高风险绑定。内置主 profile 现在使用语义名：`baseline-delivery`、`resource-runner`、`task-racer`、`contest-controller`、`full-rules-runner`、`advanced-full-rules`、`winrate`；这些语义 profile 在默认 JSON 中是自包含的细粒度配置，不再依赖旧层级名。`profiles.<name>` 仍支持 `extends` 或 `baseProfile` 继承任意语义 profile、兼容别名或 `winrate`，再只覆盖当前实验需要的强度、模块、意图、阈值、牌表或画像行为；调参器可以由此派生候选档位，而不是复制 L1-L6 demo 的 Java 代码。

`routeBiases` 是路线风格配置，会进入 `MapGraph` 的 Dijkstra 成本模型。key 使用 `ROUTE#WEATHER`，正数降低有效 tick 成本，负数提高有效 tick 成本；`WATER#HEAVY_RAIN` 和 `MOUNTAIN#MOUNTAIN_FOG` 会在 active/forecast 天气命中时替代对应 `#CLEAR` 偏好，`OFFICIAL_ROAD/PALACE_ROAD` 复用 `ROAD` 偏好。默认 `winrate/100` 全部为 0，保持今天已验证冠军档的原始路线选择；只有外部 overlay 显式配置后才改变路线。`opponentProfileRouteBiases` 会在识别到指定画像后覆盖对应路线偏好，未覆盖项继承全局 `routeBiases`。它会影响主线、资源、任务、悬赏、设卡和小队距离评估，因此可以通过配置把同一策略调成偏水路、偏官道或避山路，也可以按对手画像临场改变路线风格。

`ALL_PURPOSE_STRENGTH` 只有显式提供时才覆盖 profile preset 强度。例如默认使用 `ALL_PURPOSE_PROFILE=contest-controller` 时，表示复刻设卡/窗口控制型能力；`ALL_PURPOSE_PROFILE=contest-controller ALL_PURPOSE_STRENGTH=100` 表示保留该模块/阈值组合，但把运行强度拉到 100，用于后续调参器探索“同一能力组合不同强度”的效果。旧的 `l1..l6` profile 名只作为兼容别名保留，推荐新配置和测试使用语义 profile。

实现层把命令行或环境变量传入的强度命名为 `requestedStrength`，只表示请求的候选强度。最终强度由 `AllPurposeStrategyTables` 按 profile 和 `strengthOverrideProvided` 解析：例如 `ALL_PURPOSE_PROFILE=advanced-full-rules` 未显式提供 `ALL_PURPOSE_STRENGTH` 时，最终是 `advanced-full-rules/95`；显式提供 `ALL_PURPOSE_STRENGTH=100` 时只是“高阶全规则模块组合 + 100 强度覆盖实验”。`winrate/100` 才是今天对战三个外部 demo 后保留的全能型冠军强档。

测试、调参脚本或工具代码若只是加载 profile 默认档，应使用 `AllPurposeStrategyTables.loadProfilePreset(configPath, profile)`。带 `strengthOverrideProvided=true` 的加载入口只用于显式强度覆盖实验，避免把 `advanced-full-rules` 默认 `95` 和冠军强档 `100` 混在一起。

关键任务链争夺参数：

- `taskChainContestBonus`：已完成加工点后，遇到任务竞速压力时继续争夺水路任务链的评分加成。
- `taskChainContestLeadTolerance`：对手领先多少回合内仍值得进入同一水路任务链。
- `taskChainContestDetourBonus`：任务链争夺模式下额外允许的绕路预算。
- `taskOpportunityMinValue`：进入任务意图/任务分压力模式所需的最低任务机会价值。
- `taskDetourContestedAdjustment`：识别到任务竞速/高阶全规则/冠军压力时，通用远端任务绕路额外预算。
- `taskDetourPressureHighBudget/taskDetourPressureLowBudget`：任务分不足压力模式下，高价值和中低价值远端任务允许的绕路预算。
- `taskDetourHighBudget/taskDetourMediumBudget/taskDetourLowBudget`：高/中/低价值普通远端任务允许的基础绕路预算。
- `taskDetourAggressiveMinValue/taskDetourNormalMinValue`：任务竞速压力下和普通局面下，远端任务最低有效价值门槛。
- `championWaterTempoSkipTaskMaxScore`：冠军型水路压力下，码头脚下低值任务低于该分值时，允许先 PROCESS 离开码头。
- `championWaterTempoLockRounds`：码头 PROCESS 后短暂锁定下一个水路处理点，避免被支线任务吸走。
- `championWaterTaskChainTargetScore`：冠军型水路任务链的目标任务分。
- `championWaterTaskChainDetourBudget`：冠军型水路任务链允许的额外绕路成本。
- `opponentTaskRacerTaskScore`：未知名字对手达到该任务分后识别为任务竞速型。
- `opponentPassiveNameTaskRacerTaskScore`：冷启动名称已像稳完赛型时，任务分达到该线才升级为任务竞速型；默认 35，避免一次 30 分弱任务把保守对手误判为任务竞速。
- `opponentAdvancedTaskScore/opponentAdvancedGuardPoint`：未知名字对手同时达到任务分、设卡/关隘点，并出现资源或小队信号后，升级为高阶全规则画像。
- `opponentResourceInventoryCount`：可见库存达到该数量后识别为资源路线型。
- `opponentSquadUsedCount`：小队消耗达到该数量后识别为控制型。
- `opponentChampionTaskScore`：配合 Rush/guard 信号识别冠军型的任务分门槛。
- `opponentPassiveTaskScoreMax`：已验核或已有交付分且任务分不高于该值时，才可按行为识别为稳完赛型。
- `opponentPassiveResourceInventoryMax`：稳完赛行为识别允许的最大可见库存数量。
- `opponentPassiveSquadUsedMax`：稳完赛行为识别允许的最大小队消耗数量。

`intentBiases` 是统一策略规划器的意图级评分旋钮，不是单纯日志字段。`TASK_CAP_PUSH` 会以相对默认值的方式影响任务机会识别、远端任务评分和可接受绕路预算；`RESOURCE_CONTROL` 会影响远端资源有效价值和绕路预算；`FAST_DELIVERY` 会影响远端资源和任务链绕路预算，调高后更偏主线交付，调低后更允许绕路拿资源/任务分；`FRESH_DELIVERY` 会影响 ICE_BOX 普通使用阈值和宫门最终段使用阈值，调高后更早保鲜，调低后更省资源；`BOUNTY_CHASE` 会影响活跃破关悬赏的可接受绕路预算，调高后更愿意为可得悬赏绕路或破关；`GUARD_PRESSURE` 会影响任务点拦截设卡距离和主动设卡 tempo skip 阈值，调高后更早制造冲突，调低后更保守赶路；`CONTEST_DOMINANCE` 会影响 DOCK 首拍窗口付费意愿，调高后压过保果画像主动争窗口，调低后即使对手活跃也先保果；`RUSH_COMEBACK` 会在分数明显落后时下调终局 `RUSH_SPEED` 的回合和距离触发线；`LEAD_PROTECT` 会在分数明显领先时下调完赛保护触发线，更早停止边界资源/任务绕路。默认 `winrate/100` 下调整量为 0，外部配置调高时可以在资源路线、任务竞速、设卡/破关悬赏压制、窗口投入、落后追赶和主线交付之间切换。`taskScoreDeliveryDiscountThreshold` 进一步控制“够任务分后是否还贪远端任务”：默认 999 保持冠军档不降权，调低后己方任务分达线会降低远端绕路任务估值，用同一规划器调出稳完赛风格。后续其他 intent 也应按同样方式接入对应模块，避免出现“配置存在但不影响决策”的假旋钮。

`opponentProfileIntentBiases` 是画像级意图偏置。它允许全局 profile 保持一种风格，但在识别到特定对手后临场改变局部取舍。例如全局 `RESOURCE_CONTROL=0` 可以让默认局面直奔主线；同时配置 `RESOURCE_ROUTE.RESOURCE_CONTROL=40` 后，若对手通过资源库存等行为被识别为资源路线型，全能型会恢复远端资源有效价值和绕路预算，改为反抢冰鉴或马类资源。类似地，`TASK_RACER.TASK_CAP_PUSH=51` 可以让全局保守的任务策略在识别到任务竞速型对手后重新绕路抢任务；`CHAMPION.BOUNTY_CHASE=68` 可以让全局中等悬赏仍回主线，但识别冠军型对手后扩大悬赏估值和绕路预算，转向破关悬赏路线；`COMBAT_CONTROLLER.GUARD_PRESSURE=104` 可以让普通对手仍按主线推进，但识别控制型对手后扩大任务点拦截距离，并延后“领先后跳过主动设卡”的保护线；`CHAMPION.RUSH_COMEBACK/LEAD_PROTECT/CONTEST_DOMINANCE` 可以让全局保守配置只在冠军型压力下更早急策追赶、更早领先收束，或在 DOCK 首拍从保果切换为付费争窗口。`opponentProfileRouteBiases` 则用于画像级路线风格，例如 `TASK_RACER.WATER#CLEAR=80` 可以让全局官道优先的配置在任务竞速压力下临场切水路。`opponentProfileContestCards` 用于画像级窗口牌序，例如 `COMBAT_CONTROLLER.GATE=["YAN_DIE","BING_ZHENG"]` 可以让全局宫门首拍兵争的配置在控制型对手面前改打雁牒。`opponentProfileResourceValues` 用于画像级资源价值，例如全局 `ICE_BOX=10` 时可以只对 `RESOURCE_ROUTE` 抬到 90，普通局面不绕路，资源路线压力局面反抢冰鉴。`opponentProfileTaskBonuses` 用于画像级任务处理类型价值，例如全局 `CLAIM_TASK=-40` 时可以只对 `TASK_RACER` 抬到 80，普通局面不追低值任务，任务竞速压力局面重新抢任务分。未配置的画像、意图、路线 key、窗口类型、资源类型或任务处理类型继续使用全局配置。

Rush 终局节奏也通过 `thresholds` 配置：`preGateRushSpeedMinDistance` 控制未验核时到宫门距离多远才提前提速，`rushDeliveryClockRound` 控制已验核后从第几回合开始把交付时钟视为紧张，`rushDeliveryDistanceCost` 控制已验核后离终点多远才提速，`rushProtectFreshness` 控制鲜度低于多少才使用保鲜急策，`leadProtectScoreMargin/rushComebackScoreMargin` 控制领先保护和落后追赶所需分差。这样 `winrate/100` 可以保持更激进的终局压线，L1/L2 可以更早保胜率，L5/L6 profile 可以只通过阈值调出不同强度。

窗口牌资源门槛也通过 `thresholds` 配置：`xianGongFreshness` 控制鲜度达到多少才允许打 `XIAN_GONG`。保守 L3/L4 档可以调高该值减少鲜果消耗，高阶档可以保持或调低该值，在关键三拍窗口用鲜度换胜点。当前 preset 梯度为 L3=90、L4=86、L5=84、L6=80、winrate=80；这里只表示窗口鲜果阈值相同，不表示 L6 是 100 强度，`winrate/100` 仍然是今天对战三个外部 demo 后保留的全能型冠军强档。

宫前站点资源节奏也通过 `thresholds` 配置：`palaceWindowFuelSkipRound` 控制从哪个回合开始，地图动态识别出的 `PALACE_STATION` 不再领取 `PASS_TOKEN/OFFICIAL_PERMIT`，避免终点前为了窗口燃料牺牲交付节奏。该规则不依赖固定 `S13`。

动态 `KEY_PASS`/`PASS_TRANSFER` 设卡判断不依赖固定 S10/S11 下游表。默认地图仍可使用静态下游集合；新地图没有对应集合时，会通过图距离比较对手当前位置/下一节点与关点到验核或终点的剩余成本，避免在对手已经越过关点后继续空设卡。

资源价值通过 `resourceValues` 配置，默认沿用当前冠军强策略：`FAST_HORSE=100`、`ICE_BOX=90`、`SHORT_HORSE=80`、`PASS_TOKEN/OFFICIAL_PERMIT=72`、`INTEL=20`、`BOAT_RIGHT=10`。它会影响脚下资源领取、远端资源绕路预算和任务燃料选择；配合 `minResourceValue` 可以只靠配置复刻 L2/L3/L5 的资源倾向。情报资源（`INTEL`）主动使用由 `intelUseMinRound/intelScoutMaxDistance` 控制：默认 `intelUseMinRound=999` 不主动消耗情报；配置打开后会在近距离范围内向未探过的关键关隘或宫前处理点提交 `USE_RESOURCE(INTEL, targetNodeId)`，并同步本地探路记忆，避免同回合再派 `SQUAD_SCOUT` 重复侦查。

远端资源绕路再通过 `thresholds` 细分：`remoteResourceMinValue` 控制最低价值，`resourceDetourHighValue/resourceDetourHighBudget` 控制高价值资源可接受绕路，`resourceDetourMediumValue/resourceDetourMediumBudget` 控制中价值资源可接受绕路。这组阈值也支持通过 `opponentProfileThresholds` 按画像覆盖，例如只对 `RESOURCE_ROUTE` 对手降低远端资源最低价值或扩大高价值资源绕路预算。这样 L2 可配置成积极拿马/冰鉴，保守档可只拿脚下资源，L5/冠军档可扩大高价值资源绕路预算，也能在对手是资源路线型时临场反抢。

设卡、破关、悬赏和小分队也通过 `thresholds` 细分：`proactiveGuardTaskLeadThreshold` 控制任务分领先后是否跳过主动设卡，`taskGuardThreatDistance` 控制任务点拦截设卡距离，`breakGuardMaxGoodFruit` 控制单次 BREAK_GUARD 最多投入多少好果，范围 0-2，默认 2；`forcedPassMinRound/forcedPassMinFreshness` 控制破关收益不足时是否允许 FORCED_PASS；`obstacleForcedPassMinRound/obstacleForcedPassMinFreshness` 控制相邻道路障碍是否从稳健 `CLEAR` 切换成 `FORCED_PASS` 抢节奏，默认关闭；`bountyDetourMinRewardScore/bountyDetourBudget` 控制活跃破关悬赏的最低奖励分和基础绕路预算；`squadClearMinAvailable` 控制己方剩余小分队至少达到多少时才对路线前方道路障碍派 `SQUAD_CLEAR`，按规则下限钳制为 2；`squadWeakenMinAvailable` 控制己方剩余小分队至少达到多少时才对路线前方敌方关隘派 `SQUAD_WEAKEN`；`squadReinforceMinAvailable/squadReinforceMaxDefense/squadReinforceThreatDistance` 控制己方低防 guard 被对手逼近时是否派 `SQUAD_REINFORCE`。这样 L4 能配置成低消耗削防、少强通、更保守的小队削弱，同时更愿意支援己方关隘；L5/L6 能保持更激进的破关、强通、悬赏追击与小队压制投入。

该机制只针对 `routeBucket=WATER` 或真实水路站点任务。普通 CLAIM_TASK 若对手明显先完成，仍会按原策略跳过。

预置 profile：

- `winrate`：默认，追求胜率最高。
- `baseline-delivery`：只保留移动、PROCESS、验核、交付等主线能力，关闭资源、任务、窗口、设卡、小分队和 Rush。
- `resource-runner`：在主线基础上开启资源/天气处理，并允许脚下低风险任务；它仍关闭远端任务绕路、窗口和对抗模块，脚下同时有高价值资源和任务时优先拿资源。
- `task-racer`：开启资源、任务和基础窗口，仍关闭设卡、小分队和 Rush。
- `contest-controller`：开启设卡、破关、强通、窗口和小分队，但关闭终局 Rush。
- `full-rules-runner`：开启全规则能力，包含 Rush，但高阶水路链绕路预算、码头锁定回合和 Rush 触发阈值都比默认 `winrate/100` 更保守。
- `advanced-full-rules`：完整开启资源、任务、设卡、窗口、小分队和 Rush，默认 `strength=95`，低于全能型 `winrate/100`。

这些 profile 是参数 preset，不是拷贝 L1-L6 的代码。它们通过模块开关、强度、`intentBiases`、资源阈值、任务绕路预算、设卡/破关/悬赏/小分队阈值、窗口牌表和画像行为集合等细粒度配置复刻不同强度层级。当前矩阵中，`baseline-delivery` 通过高 `FAST_DELIVERY/LEAD_PROTECT`、禁用策略模块和关闭 fallback 处理站点来复刻稳完赛，只处理地图动态声明的 PROCESS；`resource-runner` 通过高 `RESOURCE_CONTROL/FRESH_DELIVERY`、脚下资源优先和脚下低风险任务来复刻资源路线，但关闭远端任务链和对抗；`task-racer` 通过高 `TASK_CAP_PUSH`、基础窗口和更高 `xianGongFreshness` 复刻任务竞速但少消耗鲜果；`contest-controller` 通过高 `GUARD_PRESSURE/BOUNTY_CHASE` 复刻设卡破关，`squadWeakenMinAvailable=3` 让小队削弱更保守，`squadReinforceMaxDefense=5` 让它更愿意保己方关隘；`full-rules-runner` 开启全规则但 Rush、水路链和窗口鲜果投入更保守；`advanced-full-rules` 的水路链、Rush 与小队削弱阈值介于 `full-rules-runner` 和 `winrate/100` 之间，窗口鲜果投入接近冠军档，保持强档但不等同冠军档。

外部 profile 可通过继承复用这些 preset，例如 `custom-task-racer` 写 `extends: "task-racer"` 后，会保留资源、任务、基础窗口、关闭设卡和 Rush 等能力边界，只覆盖 `strength`、`xianGongFreshness` 或其他少量参数。旧的 `l1..l6` profile 名保留为兼容别名并指向这些语义 profile；后续自动调参应优先以语义 profile 为种子，避免新代码和新测试继续依赖层级字符串。

### 对手画像

当前实现新增 `OpponentProfile`：

- `PASSIVE_FINISHER`：偏保守完赛，窗口首拍倾向保果。
- `RESOURCE_ROUTE`：偏资源路线，仍按保守窗口处理。
- `TASK_RACER`：偏任务竞速，任务绕路和拦截权重提高。
- `COMBAT_CONTROLLER`：偏设卡窗口对抗，保持窗口和反设卡警惕。
- `ADVANCED_FULL_RULES`：偏高阶全规则画像，默认仍触发水路链、节奏保护和窗口反制，但不等同 100 强度。
- `CHAMPION`：冠军强档/高压策略画像，用于今天外部三 demo 验证后的全能型强档名称或对局中表现出 Rush、高任务分和控制点组合的强行为对手。
- `UNKNOWN`：未知对手，使用默认 `winrate` 探测策略。

画像来源优先使用对局内可见字段，例如 `taskScore`、`resources`、`guardActionPoint`、`squadAvailable/squadInFlight`、`rushTacticUsedCount`、窗口历史、验核/交付推进，以及冷启动阶段的 `name/playerName/version`。强行为证据优先于名称提示；名称冷启动时，高阶全规则名称提示优先于泛化的 `champion/winrate/all-purpose/全能` 标签，避免仅凭名字把强但未到 100 的对手抬成 `CHAMPION`。对 `finish/starter/passive/baseline` 这类被动名称，单次 30 分弱任务默认不会立即升级为任务竞速型；达到 `opponentPassiveNameTaskRacerTaskScore` 或出现 Rush/guard/资源/小队等更强信号才升级。未知名字对手如果同时表现出高任务分、足够 `guardActionPoint`，并出现资源库存或小队消耗，则动态识别为 `ADVANCED_FULL_RULES`，不再简单归为 `TASK_RACER`。`squadAvailable=0` 单独出现时按“未启用或无可见证据”处理，不当成小分队已用光，避免低阶官方 demo 被误判为控制型；真实小队控制仍由 `squadInFlight>0`、显式 `squadUsed` 或可用数从默认基线下降识别。如果低阶名字对手表现出 Rush、高任务分、guard、小队或资源控制行为，会动态升级到对应画像；如果无名对手已验核或已有交付分，且任务、资源、小队消耗都很低，则会动态识别为 `PASSIVE_FINISHER`。冷启动名称提示通过 `opponentProfileHints` 配置，例如可把 `tempo-drone` 增量映射到 `TASK_RACER`，或把 `fortress` 映射到 `COMBAT_CONTROLLER`，不需要改 Java 代码。

画像识别后的实战行为通过 `profileBehaviors` 配置：`taskRacePressure` 控制哪些画像会触发“对手正在抢任务链”的高压判断，`avoidRemoteWaterTaskChain` 控制哪些画像避开远端水路任务链，`penalizeWaterRoute` 控制哪些画像会让交付路线惩罚水路，`protectTempoInsteadOfCurrentTask` 控制哪些画像在任务分安全线后优先保交付节奏，`conserveDockWindowSpend` 控制哪些画像在 DOCK 首拍保果不出牌，`counterMirroredWindow` 控制哪些画像会在镜像窗口第三拍反制，`waterTempoProtection` 控制哪些画像会触发低值码头任务让路和水路走廊锁定，`championWaterTaskChain` 控制哪些画像启用水路链抢位。语义 `profiles` 可以覆盖同一组行为集合，例如 `task-racer` 保留基础窗口模块但关闭 `counterMirroredWindow`，避免基础任务竞速层继承高阶全规则/冠军档第三拍读牌。`advanced-full-rules` 默认仍是 `strength=95`，`winrate/100` 才是今天对战三个外部 demo 后保留的冠军强档。画像级数值通过 `opponentProfileThresholds` 配置，例如 `ADVANCED_FULL_RULES.championWaterTaskChainDetourBudget=0` 可以让高阶画像放弃默认 S05 水路链，`ADVANCED_FULL_RULES.taskDetourContestedAdjustment=30` 可以只对高阶压力放宽普通远端任务绕路预算，`CHAMPION.taskChainContestLeadTolerance=56` 可以在全局任务链领先容忍度很低时仍对冠军型对手保留争夺窗口，`CHAMPION.bountyDetourBudget/bountyDetourMinRewardScore` 可以对强策略局面单独放宽悬赏追击，`RESOURCE_ROUTE.remoteResourceMinValue=70` 可以在全局资源阈值较保守时仍对资源路线型对手反抢关键资源，`COMBAT_CONTROLLER.squadReinforceMinAvailable=2` 可以在全局支援门槛为 3 时仍对控制型对手更早派 `SQUAD_REINFORCE`，`COMBAT_CONTROLLER.breakGuardMaxGoodFruit=2` 可以对控制型设卡投入更强破关，`COMBAT_CONTROLLER.forcedPassMinRound/forcedPassMinFreshness` 可以抬高强通门槛，未配置画像继续使用全局 `thresholds`。任务路线桶同样读取阈值：`roadTaskRouteBonus`、`waterTaskRouteBonus`、`mountainTaskRouteBonus`、`branchTaskRouteBonus` 根据任务 `routeBucket` 加权，`waterTaskNodeBonus` 继续给码头/水站上下文额外加权；这让强控制/高阶局可以从水路低值任务切回路面/山路任务节奏，而不是写死 S03/S04/S07 等节点。画像级意图通过 `opponentProfileIntentBiases` 配置，例如 `RESOURCE_ROUTE.RESOURCE_CONTROL=40` 可以在全局资源意图很低时，只对资源路线型对手恢复资源反抢预算；`TASK_RACER.TASK_CAP_PUSH=51` 可以在全局任务意图很低时，只对任务竞速型对手恢复边界任务绕路。这样同一个全能决策器能通过配置调成稳完赛、资源反抢、任务反抢、设卡控制、高阶水路任务链压制、路面/山路任务节奏等不同形态，也能在地图或对手变化后做反向实验。后续自动调参会把更多行为特征接入这里，而不是继续在策略主流程里散落字符串判断。

## 强度调节

`strength` 范围为 0 到 100：

- 0-20：接近 L1，只稳定移动和交付。
- 21-40：加入资源、天气和基础处理点。
- 41-60：加入任务、障碍和基础窗口。
- 61-80：加入设卡、破关、强通和小分队。
- 81-100：完整启用对手建模、窗口博弈、终局 Rush 和高压策略。

强度不只是简单开关，也影响阈值：

- 强度越高，允许更高绕路成本。
- 强度越高，窗口和设卡更激进。
- 强度越高，越早根据对手位置做反制。
- 强度越低，SafetyNet 和 FinishModule 权重越高。

## 处理的主要场景

1. 正常生命周期：连接、注册、ready、start、inquire、action、over。
2. 稳定完赛：寻路、PROCESS、VERIFY_GATE、DELIVER。
3. 地图变化：节点、边、不可达、动态阻挡。
4. 资源：领取、读条、库存、使用、资源争夺。
5. 天气：移动成本、鲜度损耗、forecast 决策。
6. 任务：领取、处理、放弃、过期风险。
7. 设卡：主动设卡、替换老设卡、防御投入。
8. 反设卡：BREAK_GUARD、FORCED_PASS、重复失败止损。
9. 窗口：三拍出牌、成本不足、平局、对手偏好。
10. 小分队：侦查、清障、支援、削弱。
11. Rush：终局加速、保鲜、破令。
12. 异常：非法动作、忙碌、休整、重复失败、缺字段、卡死。

## 日志和可观测性

每回合输出结构化日志：

- round、currentNode、state、freshness、score estimate。
- 候选动作列表和评分。
- 最终动作及选择原因。
- SafetyNet 修改原因。
- actionResults 和 errorCode。
- 模块命中情况。

这些日志要能支撑后续自动调参和批量对战分析。

## 测试计划

### 单元测试

- 协议解析和缺字段兼容。
- WorldModel 路径、天气、节点动态状态。
- EventMemory 对失败和冷却的记录。
- 各策略模块的候选动作生成。
- ActionArbiter 分类限额和权重排序。
- SafetyNet 对非法动作的拦截和降级。
- 配置加载、profile 覆盖、环境变量覆盖。

### 集成测试

- 对 L1：必须稳定完赛并获胜。
- 对 L2/L3：资源和天气策略不能拖垮主线。
- 对 L4/L5：能处理设卡、窗口、任务和强通。
- 对 L6：默认 winrate 配置必须胜出；如果正反手出现失败，要把失败原因转成策略参数或明确策略补丁。
- 对 D01-D26：至少能完成对局，并记录各规则表现。
- 自身镜像：红蓝两边都能运行，避免 playerId/颜色依赖。

## 分期实现

### Phase 1：可调参强策略 Demo

- 新建独立模块 `all-purpose-demo`。
- 完成客户端、协议、WorldModel、EventMemory、配置加载。
- 实现 Finish、Route、Resource、Task、Guard、Window、Rush、Recovery。
- 支持 start.sh 三参数启动。
- 默认 profile 为 `winrate`。

### Phase 2：覆盖小分队和更强对手建模

- 完善 SquadModule。
- 增加对手路径预测、关键节点抢占、窗口出牌偏好学习。
- 增加更多结构化日志指标。

### Phase 3：自动调参评估器

- 批量对战 D 系列、L 系列、自身镜像。
- 保存日志、回放、参数快照。
- 输出胜率、均分、交付率、非法动作率、规则覆盖率。
- 根据评估结果推荐或生成下一组参数。

## 已定设计决策

1. 第一版新建 `all-purpose-demo` 模块，复用 L6 的协议、MapGraph、start.sh、测试经验，但不继续扩写 L6 的大类。
2. 配置格式使用 JSON，避免新增 YAML 解析依赖，并与现有 L6 策略表风格保持一致。
3. 第一阶段实现小分队模块边界和保守动作；完整高收益小分队策略放入 Phase 2。
4. 默认 profile 使用 `winrate`，目标是先打赢现有 demo，再逐步加入自动调参。
5. 不按 demo 名字硬编码策略；允许使用对局内可观测行为建立对手画像，例如开局是否投入小队、窗口是否付费、是否镜像出牌、任务竞速是否积极。
6. 当前胜率优化结论：窗口首拍的好果成本必须和可获得的站点节奏收益比较。对保果竞速型对手，DOCK 首拍付费通常只会损失好果；对活跃窗口型对手，保留反镜像出牌以抢站点节奏。
7. 对 L5 水路竞速型局面，S04 完成 BOARD 且任务分仍偏低时，允许转向 S07 补 `STATION_PROCESS` 任务。该分支不依赖对手名称，只要求 S07 任务仍活跃、绕路成本低于配置预算、对手没有明显抢占 S07。S04 同节点存在对手时，仍优先 CLAIM_TASK，避免为了短马资源把 T_002 让给 L5。
8. `l1` 到 `l6` profile 只通过配置层复刻能力强度：Java 侧仍是一套全能决策器，profile 只改变模块开关、强度、资源价值、阈值和牌表。
9. 对高阶全规则、冠军型和任务竞速型对手，已完成加工点后的水路任务链采用“可争则争”的参数化策略；这不是按 L6 名称特判，而是基于对手画像、任务 `routeBucket`/水路节点上下文和领先距离阈值判断。
10. `winrate/100` 是全能型默认冠军强策略，也是今天对战三个外部 demo 后保留下来的最高强度口径；`l6` profile 是可配置复刻官方 L6 强度的 preset，默认 `strength=95`，不等同于 100 强度。只有显式提供 `ALL_PURPOSE_PROFILE=l6 ALL_PURPOSE_STRENGTH=100` 时，才表示“以 L6 的模块组合做一次 100 强度覆盖实验”，不改写 L6 preset 本身。

## 最新验证记录

- `20260625-l1-l2-profile-fidelity`：L1/L2 profile 更贴近原始 demo。L1 关闭 fallback PROCESS 站点，只处理地图动态声明的处理点；L2 提升到可处理脚下低风险任务的最低强度，保持脚下资源优先于任务，关闭远端任务绕路、窗口和对抗。
- `20260624-dynamic-palace-window-fuel-skip`：宫前站点窗口燃料跳过规则不再硬编码 `S13`，改为使用地图动态识别的 `PALACE_STATION`，并新增 `thresholds.palaceWindowFuelSkipRound`。测试覆盖动态 `X13` 宫前站点在 400 回合已完成 PROCESS 且脚下有 `PASS_TOKEN` 时，不再错误领取窗口燃料，而是直接前往动态宫门 `X14`。
- `20260624-dynamic-key-pass-beyond-guard`：动态 `KEY_PASS`/`PASS_TRANSFER` 主动设卡增加图距离兜底判断。默认地图仍可使用固定下游集合；新地图没有下游表时，用对手当前位置/下一节点到验核或终点的剩余成本判断是否已经越过关点，避免在对手身后空设卡。测试覆盖己方位于动态关点 `X10`、对手已到 `X14` 时选择 `MOVE X14` 而不是 `SET_GUARD`。
- `20260624-xian-gong-freshness-threshold`：`XIAN_GONG` 窗口牌鲜度门槛迁入 `thresholds.xianGongFreshness`。测试覆盖默认鲜度 75 时仍出 `BING_ZHENG`，配置门槛为 70 后改出 `XIAN_GONG`；L3/L4/L5/L6 preset 同步形成 90/86/84/80 梯度，避免窗口鲜果投入强度退化成单一冠军档。
- `20260624-squad-weaken-threshold`：小分队削弱关隘门槛接入 `thresholds.squadWeakenMinAvailable`。默认强策略在路线前方有敌方 guard 时会附加 `SQUAD_WEAKEN`，配置抬高门槛后同局面不再削弱；L4 preset 设为 3，L5、L6、winrate 的该阈值同为 2，但 L6 仍是 `strength=95` 的层级复刻档。
- `20260624-squad-clear-threshold`：道路障碍小队清理接入 `thresholds.squadClearMinAvailable`，默认 2 且不能低于规则成本。测试覆盖只剩 1 名小分队时不再提交 `SQUAD_CLEAR`，配置抬高到 3 后会保留 2 人小队给侦查、增援或削弱。
- `20260624-obstacle-forced-pass-thresholds`：相邻道路障碍的主车队处理接入 `obstacleForcedPassMinRound/obstacleForcedPassMinFreshness`。默认仍清障；配置触发后主动作改为 `FORCED_PASS`，且小分队不会再对同一障碍重复 `SQUAD_CLEAR`。
- `20260624-intel-active-scout-thresholds`：`INTEL` 从只参与资源估值/领取扩展为可配置主动使用。默认 `intelUseMinRound=999` 不改变冠军档；配置为 0 后，持有情报且 S10 等探路优先节点在 `intelScoutMaxDistance=15` 内时，主动作提交 `USE_RESOURCE`，同时带 `resourceType=INTEL` 和 `targetNodeId`，并避免同回合重复派 `SQUAD_SCOUT`。
- `20260624-squad-reinforce-threshold`：`SQUAD_REINFORCE` 接入小分队策略。默认在路线前方己方低防 guard 被对手逼近时支援，配置 `squadReinforceMinAvailable=3` 后同局面不支援；L4 的 `squadReinforceMaxDefense=5` 比 L5、L6、winrate 更愿意保己方关隘。
- `20260624-task-score-delivery-discount`：`taskScoreDeliveryDiscountThreshold` 接入远端绕路任务估值。默认 999 不改变 `winrate/100`，外部配置调低后，己方任务分达线会给远端任务打折，即使 `TASK_CAP_PUSH` 较高也会回验核/交付主线。
- `20260624-route-bias-cost-model`：`routeBiases` 接入路径成本模型。默认 `winrate/100` 路线偏好为 0，不改变已验证冠军策略；测试覆盖并行官道/水路小地图中，默认交付走官道，配置 `WATER#CLEAR=80` 后同一地图改走水路，证明路线风格可以通过配置改变而不是写死。
- `20260624-l-tier-name-before-champion-hint`：修正对手画像冷启动优先级。L5/L6 名称提示优先进入 `ADVANCED_FULL_RULES`，`L5-grandmaster`、`L5-leaderboard-champion`、`L6-champion` 不再仅凭名字误判为 `CHAMPION`；`winrate/100` 仍是今天三外部 demo 验证后的全能型 100 强度档。
- `20260624-passive-name-task-race-threshold`：被动/L1 名称新增 `opponentPassiveNameTaskRacerTaskScore` 升级门槛。默认 35，修复 L1 对手拿到 30 分任务后被误识别为 `TASK_RACER` 的画像过敏；外部 JSON 可调低该门槛，让同一套全能型策略对被动名对手更早切到任务竞速防守。
- `20260624-zero-squad-availability-profile`：对手画像不再把 `squadAvailable=0` 解释成“小分队已用光”。部分低阶官方 demo 会以 0 表示未启用小分队模块，L1/被动名称在这种字段组合下仍保持 `PASSIVE_FINISHER`；真实小队控制仍由 `squadInFlight>0`、显式 `squadUsed` 或 `squadAvailable` 从默认基线下降来识别。
- `20260624-profile-extends`：外部 `profiles.<name>` 支持 `extends/baseProfile` 继承内置 L1-L6 或 `winrate` 档位，再局部覆盖强度、模块、意图、阈值、牌表和画像行为。测试覆盖 `custom-l3 extends l3` 会保留 L3 关闭设卡/Rush 的能力边界，同时只覆盖强度和 `xianGongFreshness`。
- `20260624-opponent-profile-intent-biases`：新增 `opponentProfileIntentBiases`，支持按对手画像覆盖意图偏置。测试覆盖全局 `RESOURCE_CONTROL=0` 时默认回主线，但识别到 `RESOURCE_ROUTE` 且画像意图覆盖为 40 后，会重新绕到 S07 反抢冰鉴；也覆盖全局 `TASK_CAP_PUSH=0` 时默认回主线，但识别到 `TASK_RACER` 且画像意图覆盖为 51 后，会重新绕到 S07 抢边界任务。
- `20260624-opponent-profile-bounty-intent`：悬赏追击开始读取画像级 `BOUNTY_CHASE` 意图。测试覆盖全局中等悬赏仍回主线，但识别到 `CHAMPION` 且配置 `opponentProfileIntentBiases.CHAMPION.BOUNTY_CHASE=68` 后，会沿悬赏路线移动到 S09，证明画像意图会影响实际主动作而不是只影响日志。
- `20260624-opponent-profile-guard-intent`：任务点拦截设卡和关键点主动设卡开始读取画像级 `GUARD_PRESSURE` 意图。测试覆盖普通未知对手仍回主线，但识别到 `COMBAT_CONTROLLER` 且配置 `opponentProfileIntentBiases.COMBAT_CONTROLLER.GUARD_PRESSURE=104` 后，会在远距离任务点 S09 拦截设卡，并在中等领先时继续于 S10 主动设卡。
- `20260624-opponent-profile-tempo-intents`：终局急策、领先收束和窗口付费开始读取画像级 `RUSH_COMEBACK/LEAD_PROTECT/CONTEST_DOMINANCE` 意图。测试覆盖全局保守时普通未知/被动对手仍按主线或保果，但识别到 `CHAMPION` 且画像意图调高后，会提前 `RUSH_SPEED`、领先时跳过远端冰鉴直奔 S14，并在 DOCK 首拍追加 `WINDOW_CARD`。
- `20260624-opponent-profile-route-biases`：新增 `opponentProfileRouteBiases`，支持按对手画像覆盖路线偏置。测试覆盖全局路线仍走官道，但识别到 `TASK_RACER` 且画像配置 `WATER#CLEAR=80` 后，同一张并行官道/水路地图改走水路。
- `20260624-opponent-profile-contest-cards`：新增 `opponentProfileContestCards`，支持按对手画像覆盖窗口牌表。测试覆盖全局 GATE 首拍仍为 `BING_ZHENG`，但识别到 `COMBAT_CONTROLLER` 且画像牌表配置为 `YAN_DIE` 后，同一宫门窗口改出 `YAN_DIE`。
- `20260624-opponent-profile-resource-values`：新增 `opponentProfileResourceValues`，支持按对手画像覆盖资源价值。测试覆盖全局 `ICE_BOX=10` 时默认不绕路，但识别到 `RESOURCE_ROUTE` 且画像资源价值为 90 后，同一远端冰鉴局面重新绕到 S07。
- `20260624-opponent-profile-task-bonuses`：新增 `opponentProfileTaskBonuses`，支持按对手画像覆盖任务处理类型加分。测试覆盖全局 `CLAIM_TASK=-40` 时默认回主线，但识别到 `TASK_RACER` 且画像任务加分为 80 后，同一远端任务局面重新绕到 S07。
- `20260624-opponent-profile-squad-thresholds`：小分队支援/削弱阈值开始读取 `opponentProfileThresholds`。测试覆盖全局 `squadReinforceMinAvailable=3` 时默认不支援，但对手行为识别为 `COMBAT_CONTROLLER` 且画像阈值覆盖为 2 后，会动态派 `SQUAD_REINFORCE`。
- `20260624-opponent-profile-guard-thresholds`：破关/强通阈值开始读取 `opponentProfileThresholds`。测试覆盖全局 `breakGuardMaxGoodFruit=1` 时，控制型画像可覆盖为 2 并投入 2 个好果破关；也覆盖控制型画像把 `forcedPassMinRound/forcedPassMinFreshness` 抬高后，同局面不再过早强通。
- `20260624-opponent-profile-bounty-thresholds`：悬赏追击的最低奖励分和绕路预算开始读取 `opponentProfileThresholds`。测试覆盖全局关闭悬赏绕路时，识别到 `CHAMPION` 后可通过画像阈值单独追到 S09 悬赏路线。
- `20260624-opponent-profile-task-chain-thresholds`：通用任务链领先容忍度 `taskChainContestLeadTolerance` 开始读取 `opponentProfileThresholds`。测试覆盖全局容忍度为 0 且关闭冠军专线时，识别到 `CHAMPION` 后仍通过画像阈值保留 S09 水路任务链争夺并移动到 S05。
- `20260624-opponent-profile-task-detour-budget`：通用远端任务绕路的对抗加成 `taskDetourContestedAdjustment` 开始读取 `opponentProfileThresholds`。测试覆盖全局设为 0 时高任务分局面回主线，识别到 `ADVANCED_FULL_RULES` 且画像阈值恢复为 30 后重新绕取 S07 任务。
- `20260624-task-detour-base-budgets`：通用远端任务基础绕路预算高/中/低三档迁入 `taskDetourHighBudget/taskDetourMediumBudget/taskDetourLowBudget`。测试覆盖全局调高预算后，非对抗压力局面也能从 S04 主线转向 S07 高分任务。
- `20260624-task-detour-min-values`：普通远端任务最低价值迁入 `taskDetourAggressiveMinValue/taskDetourNormalMinValue`。测试覆盖预算很高但普通最低价值门槛调高后，同局面不再绕取 S07，方便只靠参数把 L3/L5 的任务贪心度和 L1/L2 的主线保护拉开。
- `20260624-task-pressure-detour-budgets`：任务分不足压力模式下的绕路预算迁入 `taskDetourPressureHighBudget/taskDetourPressureLowBudget`。测试覆盖己方任务分为 0 时，把压力预算调成 0 后边界任务局面回到 S14 主线，用于配置化控制 L3/L5 的补任务强度。
- `20260624-task-opportunity-min-value`：任务意图/任务分压力入口的最低价值迁入 `taskOpportunityMinValue`。测试覆盖任务点和资源点分离时，把任务机会门槛调高后，低价值任务不再抢占主流程，资源路线接管到 S08。
- `20260624-opponent-profile-resource-thresholds`：远端资源最低价值和绕路预算开始读取 `opponentProfileThresholds`。测试覆盖全局 `remoteResourceMinValue=95` 会放弃 S07 冰鉴，但识别到 `RESOURCE_ROUTE` 对手且画像阈值覆盖为 70 后，会动态改走 S07 反抢资源。
- `20260624-passive-finisher-behavior-profile`：稳完赛画像新增行为识别。无名对手已验核或已有交付分，且任务、资源、小队消耗都低于 `opponentPassive*` 阈值时，会动态识别为 `PASSIVE_FINISHER`；外部配置可把 `opponentPassiveTaskScoreMax=-1` 关闭该行为入口。
- `20260624-requested-strength-naming`：运行配置字段从 `strength` 改成 `requestedStrength`，避免把候选默认值 100 误读成 profile 最终强度；测试覆盖 `ALL_PURPOSE_PROFILE=l6` 未显式强度时解析为 `l6/95`，显式 `ALL_PURPOSE_STRENGTH=100` 时只是进入“L6 模块组合 + 100 强度覆盖实验”。
- `20260624-profile-preset-loader`：新增 `AllPurposeStrategyTables.loadProfilePreset(configPath, profile)`，测试和工具加载 L1-L6 默认档时不再写成 `load(..., 100)`，降低把 L6 默认 95 误读成 100 的风险。
- `20260624-all-purpose-l1-l6-after-dock-lock-one-shot`：默认 `winrate/100` 对 L1-L6 正反手 12/12 通过。L1 761:495、L2 757:661、L3 723/709 对 503/523、L4 709:523、L5 731:692、L6 671:481；L6 局中全能型任务分 90，L6 任务分 30。关键变化是码头低值任务不再拖慢出码头，PROCESS 后只锁定一次 S05 水路走廊，避免回头或 WAITING 卡死。
- `20260624-resource-intent-bias-scoring`：`intentBiases.RESOURCE_CONTROL` 接入远端资源有效价值和绕路预算。测试覆盖默认绕取边界冰鉴，调低 `RESOURCE_CONTROL` 后同一地图回主线；这让 L2 资源路线倾向可以通过统一规划器参数增强或关闭。
- `20260624-task-intent-bias-scoring`：`intentBiases.TASK_CAP_PUSH` 接入任务机会识别、远端任务评分和绕路预算。测试覆盖默认不绕 10 分边界任务，调高 `TASK_CAP_PUSH` 后同一地图改为走任务点；这让 L3/L5 的任务倾向可以通过统一规划器参数复刻，而不是复制 demo 代码。
- `20260624-fast-delivery-intent-budget`：`intentBiases.FAST_DELIVERY` 接入远端资源绕路预算、通用任务绕路预算和加工后任务链绕路预算。测试覆盖默认仍绕取边界冰鉴/边界任务，调高 `FAST_DELIVERY` 后同一地图回主线；这让全能型可以只靠参数在“水路任务链贪分”和“快交付保胜率”之间切换。
- `20260624-fresh-delivery-intent-icebox`：`intentBiases.FRESH_DELIVERY` 接入 ICE_BOX 普通使用阈值和宫门最终段阈值。测试覆盖默认鲜度 90 未到宫门时不提前用冰鉴，调高 `FRESH_DELIVERY` 后同局面提前 `USE_RESOURCE ICE_BOX`；这让保鲜策略可以用参数调出“稳鲜度”和“省资源赶路”两种风格。
- `20260624-guard-pressure-intent-control`：`intentBiases.GUARD_PRESSURE` 接入任务点拦截设卡距离和主动设卡 tempo skip 阈值。测试覆盖默认 46 tick 外不拦任务点，调高 `GUARD_PRESSURE` 后提前 `SET_GUARD`；同时默认任务分 80 领先时跳过关键点主动设卡，调高后继续在 S10 布防。这让 L4/L5 式冲突强度可以通过参数调出，而不是复制设卡 demo 代码。
- `20260624-contest-dominance-intent-window`：`intentBiases.CONTEST_DOMINANCE` 接入 DOCK 首拍窗口付费意愿。测试覆盖默认 passive dock 保果，调高后同局面出 `WINDOW_CARD`；默认 active dock 出牌，调低后同局面保果。这让 L3/L4/L6 的窗口投入强度可以只靠参数切换。
- `20260624-rush-comeback-lead-protect-intents`：`intentBiases.RUSH_COMEBACK` 接入落后局面的 `rushDeliveryClockRound/rushDeliveryDistanceCost` 实际触发线，调高后可在更早回合或更短终点距离触发 `RUSH_SPEED`；`intentBiases.LEAD_PROTECT` 接入领先局面的 `forceFinishAfterRound` 实际触发线，调高后会更早停止边界资源/任务绕路，回到验核/交付主线。
- `20260624-score-margin-thresholds`：领先/落后分差判定迁入 `leadProtectScoreMargin/rushComebackScoreMargin`。测试覆盖己方只领先 20 分时，默认 30 分门槛仍绕取 S07 冰鉴，配置领先门槛为 10 后进入完赛保护直奔 S14。
- `20260624-bounty-chase-intent-route`：`intentBiases.BOUNTY_CHASE` 接入活跃破关悬赏路线选择。测试覆盖默认不为中等奖励悬赏绕路，调高后同一地图改走悬赏前置节点；策略配置新增 `bountyDetourMinRewardScore/bountyDetourBudget`。
- `20260624-l-tier-fine-grained-profile-matrix`：L1-L6 preset 补齐细粒度 `intentBiases` 和关键阈值矩阵。测试覆盖 L1 主线交付、L2 资源、L3 任务、L4 设卡/悬赏、L5 Rush、L6 接近但低于 `winrate/100` 的水路链与窗口投入差异，避免 L6 退化成冠军档别名。
- `20260624-rush-timing-thresholds`：Rush 终局提速/保鲜触发迁入 `thresholds`，新增 `rushDeliveryClockRound/rushDeliveryDistanceCost/rushProtectFreshness`。测试覆盖调高交付时钟后不再早用 `RUSH_SPEED`，调低距离阈值后提前 `RUSH_SPEED`，调低保鲜阈值后不再过早 `RUSH_PROTECT`；L5 profile 同步使用更保守 Rush 阈值。
- `20260624-behavior-first-opponent-profile`：修正画像优先级，强行为证据覆盖误导性低阶名字；新增测试证明 `L1-finish` 若出现 Rush/高任务分/guard 信号会升级为 `CHAMPION`，`baseline-passive` 若任务分达到阈值会升级为 `TASK_RACER`。任务策略同时收窄中等对手水路降权：对手逼近当前水路任务点时仍执行 S04 拦截，普通 L3 任务竞速场景仍优先 S03 路路节奏；`mvn -q -Dtest=AllPurposeDemoAgentTest,AllPurposeStrategyTablesTest,OpponentProfileTest test` 和 `mvn -q -DskipTests package` 通过。
- `20260624-explicit-strength-override`：运行配置新增 `strengthOverrideProvided` 语义。未显式提供 `ALL_PURPOSE_STRENGTH` 时，`l1..l6` 继续使用 preset 自带强度；显式提供时，强度可以被覆盖到 0-100 任意值，模块/阈值仍来自所选 profile。`AllPurposeConfigTest`、全能型相关单测和打包通过。
- `20260624-l6-vs-champion-strength-contract`：补回归锁定语义：`winrate/100` 才是三外部 demo 验证后的冠军强档；`profile=l6` 未显式覆盖时解析为 `strength=95`，显式覆盖只表示“L6 模块组合 + 100 强度覆盖实验”，不代表 L6 本身是 100。
- `20260624-opponent-profile-hints-config`：冷启动名称提示迁入 `opponentProfileHints` 配置，并按画像增量合并；外部 JSON 可以把新对手名映射到 `TASK_RACER`、`COMBAT_CONTROLLER` 等画像，不需要改 Java 代码。
- `20260624-profile-behaviors-config`：画像识别后的实战行为集合迁入 `profileBehaviors`。测试覆盖默认高阶全规则/冠军画像仍抢水路任务链，配置把对应画像加入 `avoidRemoteWaterTaskChain` 后会转向非 S05 路线。
- `20260624-advanced-full-rules-profile`：拆分 L5/L6 和冠军强档画像。`l5/l6` 名称提示现在进入 `ADVANCED_FULL_RULES`，仍默认触发高阶水路链、节奏保护和窗口反制；`CHAMPION` 保留给 `winrate/100` 冠军强档名称或 Rush/高任务分/控制点组合行为升级，避免把 L6 误读成 100 强度。
- `20260624-tier-profile-behavior-overrides`：L1-L6 preset 开始覆盖画像行为集合。当前 `l3` 保留基础窗口模块，但关闭 `counterMirroredWindow`，`l4/l6` 继续保留窗口反制能力；`mvn -q -Dtest=AllPurposeStrategyTablesTest#tierProfilesCanNarrowHighTierProfileBehaviors test` 通过。
- `20260624-dock-window-conservatism-config`：DOCK 首拍保果迁入 `profileBehaviors.conserveDockWindowSpend`。默认 PASSIVE_FINISHER/RESOURCE_ROUTE 保果，外部 JSON 配成空数组后会改为首拍出牌；`mvn -q -Dtest=AllPurposeStrategyTablesTest#defaultDockWindowConservatismIsProfileConfigurable,AllPurposeDemoAgentTest#configuredDockWindowConservatismCanBeDisabledForPassiveOpponent test` 通过。
- `20260624-mirror-window-counter-config`：窗口反镜像迁入 `profileBehaviors.counterMirroredWindow`。默认 COMBAT_CONTROLLER/ADVANCED_FULL_RULES/CHAMPION 会第三拍献贡反制，外部 JSON 配成空数组后回到原始牌表 `BING_ZHENG`；`mvn -q -Dtest=AllPurposeStrategyTablesTest#defaultMirrorWindowCounterIsProfileConfigurable,AllPurposeDemoAgentTest#configuredMirrorWindowCounterCanDisableDominantGiftOverride test` 通过。
- `20260624-task-race-pressure-config`：任务竞速压力迁入 `profileBehaviors.taskRacePressure`。默认 TASK_RACER/ADVANCED_FULL_RULES/CHAMPION 触发任务链高压，外部 JSON 配成空数组后同局面不再强争 S05；`mvn -q -Dtest=AllPurposeStrategyTablesTest#defaultTaskRacePressureIsProfileConfigurable,AllPurposeDemoAgentTest#configuredTaskRacePressureCanDisableWaterChainContestAgainstChampionProfile test` 通过。
- `20260624-water-tempo-protection-config`：水路节奏保护迁入 `profileBehaviors.waterTempoProtection`。默认 ADVANCED_FULL_RULES/CHAMPION 触发低值码头任务让路和水路走廊锁定，外部 JSON 配成空数组后不再先 PROCESS；`mvn -q -Dtest=AllPurposeStrategyTablesTest#defaultWaterTempoProtectionIsProfileConfigurable,AllPurposeDemoAgentTest#configuredWaterTempoProtectionCanDisableDockProcessPriority test` 通过。
- `20260624-opponent-profile-thresholds-config`：新增 `opponentProfileThresholds`，支持按画像覆盖数值阈值。测试覆盖对应画像的 `championWaterTaskChainDetourBudget=0` 后，不再走默认 S05 水路链。
- `20260624-task-route-bucket-thresholds`：任务路线桶加分接入 `opponentProfileThresholds`。`ROAD/WATER/MOUNTAIN/BRANCH` 任务分别通过 `roadTaskRouteBonus/waterTaskRouteBonus/mountainTaskRouteBonus/branchTaskRouteBonus` 调权，码头/水站上下文通过画像级 `waterTaskNodeBonus` 调权。回归测试覆盖控制画像下高分码头任务会被画像级路面权重拉回路面节奏；`20260624-210938-winrate-vs-official` 验证全能型对官方 T1-T6 双向 12 场全胜，T6 从上一轮双向失败改善为双向 `721:692` 胜。当前最小分差为 22，后续 TODO 是继续调大中高阶场次最小分差，尤其是红方对任务/控制/全规则对手的低分胜局。
- `20260624-partial-strategy-overlay`：修复外部 JSON 根层局部配置。单独调整 `thresholds.opponentTaskRacerTaskScore`、`taskBonuses.CLAIM_TASK` 或 `contestCards.GATE` 时，默认冠军水路阈值、其他任务加分、RESOURCE 窗口牌表和打包默认路线权重都继续保留；`mvn -q -Dtest=AllPurposeDemoAgentTest,AllPurposeStrategyTablesTest,OpponentProfileTest test` 和 `mvn -q -DskipTests package` 通过。
- `20260624-resource-values-config`：资源价值从 Java 硬编码迁入 `resourceValues` 配置，默认值保持旧策略不变；`AllPurposeStrategyTablesTest` 覆盖局部覆盖不丢默认值，`AllPurposeDemoAgentTest` 覆盖调低 `ICE_BOX` 后 L2 preset 不再领取脚下冰鉴。
- `20260624-resource-detour-thresholds`：远端资源最低价值和高/中价值绕路预算改为 `thresholds` 配置；`AllPurposeDemoAgentTest` 覆盖默认会绕取可接受成本内的冰鉴，调低预算或抬高最低价值后改走主线。
- `20260624-break-guard-good-cap`：破关好果投入上限改为 `breakGuardMaxGoodFruit` 配置，默认仍为 2；`AllPurposeDemoAgentTest` 覆盖配置成 1 后关键关隘削防只投入 1 个好果。
- `20260624-forced-pass-gate`：强通触发门槛改为 `forcedPassMinRound/forcedPassMinFreshness` 配置；`AllPurposeDemoAgentTest` 覆盖默认仍会晚段强通，调高门槛后回到主线 MOVE。
- `20260624-l5-profile-conservative-full-rules`：补齐 L5 profile 的可验证差异。L5 继续开启 resource/task/guard/window/squad/rush 全规则模块，但 `championWaterTaskChainDetourBudget=80`、`championWaterTempoLockRounds=60`，低于 `winrate/100` 的 120/90；同时 `rushDeliveryClockRound=220`、`rushDeliveryDistanceCost=24`、`rushProtectFreshness=65`，比 `winrate/100` 的 180/20/70 更保守。
- `20260624-opponent-profile-behavior-signals`：增强未知名字对手画像，并把行为阈值接入 `thresholds` 配置。资源库存可推断 `RESOURCE_ROUTE`，小队投入/在途可推断 `COMBAT_CONTROLLER`，任务分 + Rush/guard 组合可推断 `CHAMPION`；`mvn -q -Dtest=OpponentProfileTest test`、`AllPurposeStrategyTablesTest#externalJsonCanTuneOpponentProfileBehaviorThresholds` 和全能型相关单测通过。
- `20260624-semantic-profile-definitions`：默认策略 JSON 中的 `baseline-delivery/resource-runner/task-racer/contest-controller/full-rules-runner/advanced-full-rules` 改为自包含能力配置；旧 `l1..l6` 名仅作为兼容别名指向语义 profile。新增测试保证语义 profile 不再通过 `extends` 依赖旧层级名，后续新配置和测试应优先使用语义 profile。
- `20260624-advanced-full-rules-behavior-detection`：未知名字对手同时具备高任务分、足够 `guardActionPoint`，并出现资源库存或小队消耗时，动态识别为 `ADVANCED_FULL_RULES`。新增 agent 层测试证明 `unknown-runner` 也能触发高阶水路节奏保护，避免只靠名字识别对手类型。
- `20260624-all-purpose-l6-after-dock-lock-one-shot`：L6 单独正反手 2/2 通过，两场均为全能型 671、L6 481；确认 `winrate/100` 是三外部 demo 验证后的全能型最高胜率强档，`l6/95` 只是官方 L6 层级 preset。
- `20260624-l-profile-strength-semantics`：修正 profile 语义，`winrate` 保持 `strength=100`，`l6` 改为 `strength=95`；新增测试保证 L6 profile 低于全能型 100 强策略。
- `20260624-all-purpose-l1-l6-after-task-chain-contest`：默认 `winrate/100` 对 L1-L6 正反手验证，L1/L2/L5 通过，L3/L4/L6 失败；这说明当前默认强策略仍需继续补任务竞速、对抗控制和 L6 水路任务链策略，不能视为最终验收完成。
- `20260624-task-chain-pressure-unit`：新增“强任务压力下仍争夺水路任务链”测试；同时保留“普通 CLAIM_TASK 对手明显先完成时跳过”的旧行为。`mvn -q test` 通过。
- `20260624-profile-opponent-model-unit`：新增 `l1` 到 `l6` profile preset、外部 JSON profile 覆盖、`OpponentProfile` 分类和 L1 profile 主线行为测试；`mvn -q -Dtest=AllPurposeStrategyTablesTest,AllPurposeDemoAgentTest,OpponentProfileTest test` 通过。
- `20260624-l5-s04-s07-detour-repackaged`：L5 正反手 2/2 通过。AP_RED_vs_L5 为 586:489，L5_RED_vs_AP 为 586:489；关键收益来自 round 106 的 S04->S07 补分路线，round 190 领取 T_004，任务分从旧局的 45 提高到 60。
- `20260624-l6-regression-after-s04-s07`：L6 正反手 2/2 通过。AP_RED_vs_L6 为 523:519，L6_RED_vs_AP 为 523:519；说明 S04->S07 补分优化未破坏 L6 回归。
- `20260623-after-passive-opponent-window-model-l5-l6`：L5/L6 正反手 4/4 通过；L5 胜点来自被动对手保果模型，L6 胜点来自窗口反镜像。
- `20260623-passive-window-model-l1-l6-full`：L1-L6 正反手 12/12 通过，说明该策略不是单一对手名字特判。
