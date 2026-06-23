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

预置 profile：

- `winrate`：默认，追求胜率最高。
- `highscore`：更重视任务、鲜度和最终得分。
- `safe`：保守完赛，低非法动作率。
- `aggressive`：更多设卡、窗口、干扰和强通。
- `stress`：主动触发更多规则冲突，用于服务端压测。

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
- 对 L6：默认 winrate 配置要具备竞争力。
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
