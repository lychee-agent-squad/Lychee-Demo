# 全能型 Demo

全能型 Demo 是一个独立的可调参强策略参赛程序。它不属于 L0-L6 阶梯，也不属于 D 系列验证 Demo；默认目标是胜率最高，并通过配置项控制策略强度、模块开关和关键阈值。

## 定位

- 默认 profile：`winrate`
- 默认 strength：`100`
- 默认策略：吸收官方阶梯 demo 的强交付、任务、资源、设卡、窗口、小分队和 Rush 经验，并接入模块开关
- 调参方式：优先改 JSON 或环境变量，而不是改 Java 代码
- 验收目标：默认配置正反手打过 L1-L6
- 兼容目标：通过语义 profile 复刻各阶段能力边界，不复制官方阶梯 demo 代码；`l1..l6` 仅保留为旧配置兼容别名

注意：`winrate/100` 是今天用于对战三个外部 demo 并追求最高胜率的全能型冠军强档；`advanced-full-rules` 是高阶全规则复刻档，当前默认 `strength=95`，不等同于 100 强度。只有显式传入 `ALL_PURPOSE_PROFILE=advanced-full-rules ALL_PURPOSE_STRENGTH=100` 时，才表示“以高阶全规则模块组合做一次 100 强度覆盖实验”；它不改写该 preset 本身，也不代表官方高阶 demo 等于 100。

## 架构

```text
AllPurposeClientApplication
-> NettyGameClient
-> AllPurposeDemoAgent
   -> MapGraph
   -> AllPurposeStrategyTables
   -> OpponentProfile
   -> RoleActionCommand
```

当前版本以官方阶梯 demo 的成熟策略为种子，先完成可运行、可配置、可测试的全能型基线。后续再逐步把大策略类拆成独立的 Finish/Route/Resource/Task/Guard/Window/Squad/Rush/Recovery 模块。

## 配置

默认配置文件：

```text
src/main/resources/strategy/all-purpose-winrate.json
```

外部调参文件按 overlay 方式加载：只需要写要修改的 `modules`、`thresholds`、`resourceValues`、`taskBonuses`、`contestCards`、`routeBiases`、`intentBiases`、`opponentProfileHints`、`profileBehaviors`、`opponentProfileThresholds`、`opponentProfileIntentBiases`、`opponentProfileRouteBiases`、`opponentProfileContestCards`、`opponentProfileResourceValues`、`opponentProfileTaskBonuses` 或 `profiles` 条目，未写到的策略表会继承打包的默认 `winrate` 配置。`profiles.<name>` 还支持 `extends` 或 `baseProfile`，优先继承 `baseline-delivery/resource-runner/task-racer/contest-controller/full-rules-runner/advanced-full-rules/winrate` 的完整参数矩阵，再只覆盖当前实验需要的细粒度旋钮。

`routeBiases` 会参与所有图搜索成本计算，包括主线移动、资源绕路、任务绕路、悬赏追击、设卡判断和小队前置判断。key 使用 `ROUTE#WEATHER`，例如 `WATER#CLEAR`、`WATER#HEAVY_RAIN`、`MOUNTAIN#MOUNTAIN_FOG`。正数表示偏好该路线并降低有效 tick 成本，负数表示避开该路线并提高有效 tick 成本；官道类 `OFFICIAL_ROAD/PALACE_ROAD` 复用 `ROAD` 偏好。默认 `winrate/100` 全部为 0，保持今天已验证冠军档的原始路线选择；只有外部 overlay 显式配置后才改变路线。`opponentProfileRouteBiases` 会在识别到指定对手画像后覆盖对应 `ROUTE#WEATHER`，未覆盖项继续使用全局 `routeBiases`。这样可以只靠配置把同一套规划器调成更偏水路、官道或山路的风格，也能对任务竞速型、控制型、高阶全规则型对手采用不同路线。

运行时环境变量：

```text
ALL_PURPOSE_PROFILE=winrate
ALL_PURPOSE_STRENGTH=100
ALL_PURPOSE_CONFIG=/path/to/custom-config.json
```

`start.sh` 和 `start.bat` 顶部也内置了同名配置。比赛服务端仍然只需要传 `playerId/host/port` 三个参数；如果要把全能型 demo 切成 L1 或 L2 风格，直接把脚本顶部的 `DEFAULT_ALL_PURPOSE_PROFILE` 改成 `l1`、`l2` 等即可。最终强档也不是代码特例，而是 `DEFAULT_ALL_PURPOSE_PROFILE`、`DEFAULT_ALL_PURPOSE_STRENGTH`、`DEFAULT_ALL_PURPOSE_CONFIG` 三个默认值组合；运行前设置 `ALL_PURPOSE_*` 环境变量仍然会覆盖脚本默认值。

默认冠军形态建议保持：

```text
DEFAULT_ALL_PURPOSE_PROFILE=winrate
DEFAULT_ALL_PURPOSE_STRENGTH=
DEFAULT_ALL_PURPOSE_CONFIG=
```

其中空的 `DEFAULT_ALL_PURPOSE_STRENGTH` 表示使用 profile preset 自带强度；`winrate` preset 自身就是 100 强度。只有做显式强度覆盖实验时，才把它改成 `100` 或其他数值。

`ALL_PURPOSE_STRENGTH` 只有在显式提供时才覆盖 profile preset。只设置 `ALL_PURPOSE_PROFILE=contest-controller` 会使用控制型 preset 自带强度；设置 `ALL_PURPOSE_PROFILE=contest-controller ALL_PURPOSE_STRENGTH=100` 则表示保留控制型模块/阈值组合，并把运行强度拉到 100。

代码里的 `RuntimeConfig.requestedStrength` 表示命令行或环境变量请求的候选强度；最终生效强度以 `AllPurposeStrategyTables` 解析后的 profile 为准。因此 `ALL_PURPOSE_PROFILE=advanced-full-rules` 且不传 `ALL_PURPOSE_STRENGTH` 时，最终仍是 `advanced-full-rules/95`，不会被候选默认值提升成 100。

测试或工具代码如果只是加载 profile 默认档，应使用 `AllPurposeStrategyTables.loadProfilePreset(configPath, profile)`；只有做显式强度覆盖实验时才使用带 `strengthOverrideProvided=true` 的加载入口，避免把 `advanced-full-rules/95` 误读成冠军强档。

`strength` 会影响模块启用：

| Strength | 行为范围 |
| ---: | --- |
| 0 | 只保持连接，每回合提交 `WAIT` |
| 1-20 | 稳定移动、验核、交付 |
| 21-40 | 增加资源和天气处理 |
| 41-60 | 增加任务和窗口 |
| 61-80 | 增加设卡、破关、强通、小分队 |
| 81-100 | 完整启用 Rush、窗口博弈和高压策略 |

预置 profile：

| Profile | 行为定位 |
| --- | --- |
| `winrate` | 默认强策略，追求最高胜率 |
| `idle-connection` | 只保持连接，注册/ready 后每回合只提交 `WAIT` |
| `baseline-delivery` | 主线移动、PROCESS、验核、交付 |
| `resource-runner` | 主线 + 资源/天气 + 脚下低风险任务，关闭远端任务链和对抗 |
| `task-racer` | 资源/天气 + 任务和基础窗口 |
| `contest-controller` | 任务 + 设卡、破关、强通、小分队 |
| `full-rules-runner` | 全规则能力，Rush 开启，但冠军水路链预算低于 `winrate/100` |
| `advanced-full-rules` | 高阶全规则 preset，默认 strength 95，低于全能型 `winrate/100` |

这些 profile 不是代码分支，而是同一套规划器的参数矩阵；历史 `l1..l6` 名称只作为旧配置兼容别名：

| Profile | 兼容别名 | 核心参数倾向 |
| --- | --- | --- |
| `idle-connection` | `l0` | 只保活，不移动、不处理、不领取资源、不参与窗口/小队/Rush |
| `baseline-delivery` | `l1` | `FAST_DELIVERY/LEAD_PROTECT` 高，资源、任务、窗口、设卡、悬赏和 Rush 意图压低 |
| `resource-runner` | `l2` | `RESOURCE_CONTROL/FRESH_DELIVERY` 高，脚下资源优先于脚下任务；只做当前低风险任务，不做远端任务绕路、窗口或对抗 |
| `task-racer` | `l3` | `TASK_CAP_PUSH` 高，开启任务和基础窗口，关闭设卡、小分队和 Rush 反制；`XIAN_GONG` 鲜度门槛最高 |
| `contest-controller` | `l4` | `GUARD_PRESSURE/BOUNTY_CHASE` 高，开启设卡、破关、强通、小分队和窗口反制，小队削弱更保守，但更愿意支援己方低防关隘 |
| `full-rules-runner` | `l5` | 全规则但 Rush、水路链和窗口投入更保守，作为低于冠军档的完整规则层 |
| `advanced-full-rules` | `l6` | 全规则强档，水路链与 Rush 阈值介于 `full-rules-runner` 和 `winrate/100` 之间，窗口鲜果投入接近冠军档，默认 `strength=95` |

示例：

```bash
# 也可以直接改 start.sh 顶部的 DEFAULT_ALL_PURPOSE_* 默认值
ALL_PURPOSE_PROFILE=l0 target/start.sh 10042 127.0.0.1 30000
ALL_PURPOSE_PROFILE=baseline-delivery target/start.sh 10042 127.0.0.1 30000
ALL_PURPOSE_PROFILE=contest-controller ALL_PURPOSE_STRENGTH=75 target/start.sh 10042 127.0.0.1 30000
ALL_PURPOSE_PROFILE=winrate ALL_PURPOSE_STRENGTH=100 ALL_PURPOSE_CONFIG=/path/to/tuning.json target/start.sh 10042 127.0.0.1 30000
```

Windows CMD 示例：

```bat
set ALL_PURPOSE_PROFILE=l0
set ALL_PURPOSE_STRENGTH=100
set ALL_PURPOSE_CONFIG=C:\path\to\tuning.json
target\start.bat 10042 127.0.0.1 30000
```

外部配置可以基于内置档位派生新 profile：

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

这个例子会继承任务竞速型的资源、任务、基础窗口、关闭设卡和 Rush 等配置，只改变强度和献贡鲜度门槛。调参器可以用同样方式从语义 profile 派生候选策略，不需要复制对应 demo 的 Java 代码。

全能型 demo 会按可见信息识别对手画像：保守完赛、资源路线、任务竞速、设卡窗口对抗、冠军型和未知型。画像不只依赖名字，也会读取任务分、资源库存、小队投入、Rush 使用和 guard/control 信号；强行为证据优先于名称提示，名称只作为冷启动弱提示。画像会影响窗口保果、任务竞速、对抗警惕等局部策略。

任务链争夺相关阈值：

| 参数 | 含义 |
| --- | --- |
| `taskChainContestBonus` | 已完成加工点后，遇到任务竞速压力时继续争夺水路任务链的评分加成 |
| `taskChainContestLeadTolerance` | 对手领先多少回合内仍认为值得进入同一水路任务链争夺 |
| `taskChainContestDetourBonus` | 任务链争夺模式下额外允许的绕路预算 |
| `taskOpportunityMinValue` | 进入任务意图/任务分压力模式所需的最低任务机会价值 |
| `taskDetourContestedAdjustment` | 识别到任务竞速/高阶全规则/冠军压力时，通用远端任务绕路额外预算 |
| `taskDetourPressureHighBudget` | 任务分不足时，高价值远端任务允许的绕路预算 |
| `taskDetourPressureLowBudget` | 任务分不足时，中低价值远端任务允许的绕路预算 |
| `taskDetourHighBudget` | 高价值普通远端任务允许的基础绕路预算 |
| `taskDetourMediumBudget` | 中价值普通远端任务允许的基础绕路预算 |
| `taskDetourLowBudget` | 低价值普通远端任务允许的基础绕路预算 |
| `taskDetourAggressiveMinValue` | 任务竞速压力下，普通远端任务的最低有效价值 |
| `taskDetourNormalMinValue` | 无明显任务压力时，普通远端任务的最低有效价值 |
| `taskScoreDeliveryDiscountThreshold` | 己方任务分达到该线后，远端绕路任务估值会降权；默认 999 表示 `winrate/100` 不主动降权，调低后更像“够分就送达”的稳健档 |

这组参数只在后续水路任务链上触发：任务带 `routeBucket=WATER`，或任务点本身是水路站点。普通 CLAIM_TASK 若对手已明显能先完成，仍会跳过，避免把主线节奏让出去。

`intentBiases` 是全能型 demo 的意图级评分旋钮。默认值用于保持当前 `winrate/100` 行为；外部调参文件把 `TASK_CAP_PUSH` 调高时，会提高远端任务评分和可接受绕路预算，让同一套策略更像任务竞速型；把 `RESOURCE_CONTROL` 调高时，会提高远端资源有效价值和绕路预算，让同一套策略更像资源路线型；把 `FAST_DELIVERY` 调高时，会压缩远端资源和任务链绕路预算，让策略更偏主线交付；把 `FRESH_DELIVERY` 调高时，会提高 ICE_BOX 使用阈值，让策略更早保鲜；把 `BOUNTY_CHASE` 调高时，会扩大活跃破关悬赏的绕路预算；把 `GUARD_PRESSURE` 调高时，会扩大任务点拦截设卡距离，并推迟“领先后跳过主动设卡”的保护线；把 `CONTEST_DOMINANCE` 调高时，会在 DOCK 首拍压过保果画像主动付费争窗口，调低时即使对手活跃也更偏保果；把 `RUSH_COMEBACK` 调高时，落后局面会更早触发终局 `RUSH_SPEED`；把 `LEAD_PROTECT` 调高时，领先局面会更早进入只验核/交付的完赛保护。调低这些值则会更偏向贪分、资源控制、省资源赶路、少追悬赏、少设卡保 tempo、窗口省资源、保留急策或扩大领先后的贪分空间。`taskScoreDeliveryDiscountThreshold` 可在任务分达线后压低远端绕路任务估值，用同一套规划器调出“够分就送达”的稳健风格。这个配置不会复制 L2/L3/L5 代码，而是改变统一规划器的取舍强度。

`opponentProfileIntentBiases` 可以按对手画像覆盖某个意图的运行值。比如全局把 `RESOURCE_CONTROL` 调低到 0 以保主线，但只对 `RESOURCE_ROUTE` 配成 40，就能在识别到资源路线型对手时临场恢复远端资源估值和绕路预算，转为反抢资源；也可以把 `TASK_RACER.TASK_CAP_PUSH` 单独调高，让全局保守的任务策略在识别到任务竞速型对手后重新绕路抢任务；把 `CHAMPION.BOUNTY_CHASE` 单独调高，则能只在识别冠军型对手后扩大破关悬赏的估值和绕路预算；把 `COMBAT_CONTROLLER.GUARD_PRESSURE` 单独调高，则能只在识别控制型对手后扩大任务点拦截距离，并延后领先后的主动设卡跳过线；把 `CHAMPION.RUSH_COMEBACK`、`CHAMPION.LEAD_PROTECT` 或 `CHAMPION.CONTEST_DOMINANCE` 单独调高，则能只在识别冠军型对手后更早急策追赶、更早领先收束，或在 DOCK 首拍从保果切为付费争窗口。未配置的画像或意图继续使用全局 `intentBiases`。

资源价值也可配置，用于复刻 L2/L3/L5 的资源偏好或做调参搜索：

```json
{
  "resourceValues": {
    "FAST_HORSE": 100,
    "ICE_BOX": 90,
    "SHORT_HORSE": 80,
    "PASS_TOKEN": 72,
    "OFFICIAL_PERMIT": 72,
    "INTEL": 20,
    "BOAT_RIGHT": 10
  }
}
```

远端资源绕路预算在 `thresholds` 中配置：

| 参数 | 含义 |
| --- | --- |
| `remoteResourceMinValue` | 远端资源最低价值，低于该值不绕路 |
| `resourceDetourHighValue` | 高价值资源分界线 |
| `resourceDetourHighBudget` | 高价值资源相对直达路线允许额外绕路 tick |
| `resourceDetourMediumValue` | 中价值资源分界线 |
| `resourceDetourMediumBudget` | 中价值资源相对直达路线允许额外绕路 tick |

这组远端资源阈值也支持通过 `opponentProfileThresholds` 按对手画像覆盖。比如面对 `RESOURCE_ROUTE` 对手时，可以只对该画像降低 `remoteResourceMinValue` 或扩大 `resourceDetourHighBudget`，让全能型更积极反抢关键资源；面对稳完赛型对手则可以保持全局保守值。

情报资源（`INTEL`）主动使用也通过 `thresholds` 配置：`intelUseMinRound` 控制从哪个回合开始允许把库存情报转成 `USE_RESOURCE(INTEL, targetNodeId)`，默认 999 表示冠军档不主动消耗情报；`intelScoutMaxDistance` 控制可探路目标的路线距离上限，默认 15，和服务端近距离情报规则一致。开启后会优先从动态探路优先节点中选择未探过、距离合规的关隘/宫前处理点，并记录本地已探路，避免同回合再派 `SQUAD_SCOUT` 重复侦查同一节点。

高阶/冠军型水路压力下还有两组关键阈值：

| 参数 | 含义 |
| --- | --- |
| `championWaterTempoSkipTaskMaxScore` | 码头脚下任务低于该分值时，允许先 PROCESS 出码头，抢后续水路任务链 |
| `championWaterTempoLockRounds` | 码头 PROCESS 后短暂锁定下一个水路处理点，避免被支线任务吸走 |
| `championWaterTaskChainTargetScore` | 识别冠军型水路任务链时的目标任务分 |
| `championWaterTaskChainDetourBudget` | 冠军型水路任务链允许的额外绕路成本 |

Rush 触发也可配置，用于区分 L5/L6/winrate 的终局激进程度：

| 参数 | 含义 |
| --- | --- |
| `preGateRushSpeedMinDistance` | 未验核且到宫门距离达到该成本时，允许提前 `RUSH_SPEED` |
| `rushDeliveryClockRound` | 已验核后，从该回合开始认为交付时钟紧张，允许 `RUSH_SPEED` |
| `rushDeliveryDistanceCost` | 已验核后，到终点成本达到该值时，允许 `RUSH_SPEED` |
| `rushProtectFreshness` | Rush 阶段鲜度低于该值时，允许 `RUSH_PROTECT` |
| `leadProtectScoreMargin` | 己方至少领先多少分才启用领先保护判定 |
| `rushComebackScoreMargin` | 己方至少落后多少分才启用落后追赶判定 |

`RUSH_COMEBACK` 会在己方分数达到 `rushComebackScoreMargin` 落后门槛时，下调 `rushDeliveryClockRound/rushDeliveryDistanceCost` 的实际触发线；`LEAD_PROTECT` 会在己方分数达到 `leadProtectScoreMargin` 领先门槛时，下调 `forceFinishAfterRound` 的实际触发线，让同一套策略可通过参数在追赶和保胜之间切换。

窗口牌资源门槛也在 `thresholds` 里配置：`xianGongFreshness` 控制鲜果低于多少时不再打 `XIAN_GONG`。调高它会让 L3/L4 这类保守档更偏 `BING_ZHENG`，调低它会让高阶档在关键窗口更愿意用鲜度换胜点。当前 preset 梯度为 L3=90、L4=86、L5=84、L6=80、winrate=80；这里只表示窗口鲜果阈值相同，不表示 L6 是 100 强度，`winrate/100` 仍然是今天对战三个外部 demo 后保留的全能型冠军强档。

宫前站点资源节奏也可调：`palaceWindowFuelSkipRound` 控制从哪个回合开始，动态 `PALACE_STATION` 上的 `PASS_TOKEN/OFFICIAL_PERMIT` 不再领取，避免终点前为了窗口燃料牺牲验核和交付节奏。该判断使用地图下发的宫前站点角色，不依赖固定 `S13`。

动态 `KEY_PASS`/`PASS_TRANSFER` 的主动设卡不会只依赖默认地图的 S10/S11 下游表；如果当前地图没有配置固定下游集合，会用图距离比较对手位置和关点到验核/终点的剩余成本，避免在对手已经越过关点后继续空设卡。

设卡和破关相关阈值：

| 参数 | 含义 |
| --- | --- |
| `proactiveGuardTaskLeadThreshold` | 任务分领先到该阈值后，主动设卡会更保守，避免牺牲主线节奏 |
| `taskGuardThreatDistance` | 对手逼近任务点多少 tick 内触发任务点拦截设卡 |
| `breakGuardMaxGoodFruit` | 单次 BREAK_GUARD 最多投入多少好果，范围 0-2，默认 2 |
| `forcedPassMinRound` | 回合达到该值后，破关收益不足时允许 FORCED_PASS |
| `forcedPassMinFreshness` | 鲜度达到该值后，破关收益不足时允许 FORCED_PASS |
| `obstacleForcedPassMinRound` | 相邻道路障碍从哪个回合开始允许用 `FORCED_PASS` 抢节奏；默认 999，保持稳健清障 |
| `obstacleForcedPassMinFreshness` | 鲜度达到该值后允许对相邻道路障碍 `FORCED_PASS`；默认 101，保持稳健清障 |
| `bountyDetourMinRewardScore` | 活跃悬赏最低可追奖励分 |
| `bountyDetourBudget` | 悬赏路线相对主线允许的基础额外绕路 tick |

`BOUNTY_CHASE` 只追敌方有效悬赏：悬赏必须 active、未完成、节点仍有敌方 guard，且按服务端可比分规则存在得分机会。若悬赏点下一跳就是敌方 guard，会复用 BREAK_GUARD/FORCED_PASS 决策；否则先 MOVE 到悬赏路线的下一跳。

小分队相关阈值：

| 参数 | 含义 |
| --- | --- |
| `squadClearMinAvailable` | 己方剩余小分队至少达到多少时，才对路线前方道路障碍派 `SQUAD_CLEAR`；按规则最小有效值为 2，调高可保留人手给侦查、增援或削弱 |
| `squadWeakenMinAvailable` | 己方剩余小分队至少达到该数量时，才对路线前方敌方关隘派 `SQUAD_WEAKEN`；默认 winrate、L5、L6 的该阈值同为 2，L4 preset 为 3 |
| `squadReinforceMinAvailable` | 己方剩余小分队至少达到该数量时，才对路线前方己方低防关隘派 `SQUAD_REINFORCE`；默认 2 |
| `squadReinforceMaxDefense` | 只有己方 guard 防御值不高于该阈值时才支援；默认 winrate、L5、L6 的该阈值同为 4，L4 preset 为 5 |
| `squadReinforceThreatDistance` | 对手距离己方低防 guard 不超过该 tick 阈值时，视为有支援必要；默认 8 |

对手画像识别阈值也在同一个 `thresholds` 节点中配置，例如：

| 参数 | 含义 |
| --- | --- |
| `opponentTaskRacerTaskScore` | 未知名字对手达到该任务分后识别为任务竞速型 |
| `opponentPassiveNameTaskRacerTaskScore` | 冷启动名称已像 L1/稳完赛型时，任务分达到该线才升级为任务竞速型；默认 35，避免一次 30 分弱任务把 L1 误判为 L3 |
| `opponentResourceInventoryCount` | 可见库存达到该数量后识别为资源路线型 |
| `opponentSquadUsedCount` | 小队消耗达到该数量后识别为控制型 |
| `opponentChampionTaskScore` | 配合 Rush/guard 信号识别冠军型的任务分门槛 |
| `opponentPassiveTaskScoreMax` | 已验核或已有交付分且任务分不高于该值时，才可按行为识别为稳完赛型 |
| `opponentPassiveResourceInventoryMax` | 稳完赛行为识别允许的最大可见库存数量 |
| `opponentPassiveSquadUsedMax` | 稳完赛行为识别允许的最大小队消耗数量 |

冷启动名称提示通过 `opponentProfileHints` 配置，并与默认提示增量合并。它只用于尚未观察到足够行为信号的早期回合；一旦对手表现出任务、资源、设卡、小队、Rush 或低支线稳完赛行为，行为画像优先。对 `l1/finish/starter/passive/baseline` 这类被动名称，单次 30 分弱任务默认不会立即升级为任务竞速型；达到 `opponentPassiveNameTaskRacerTaskScore` 或出现 Rush/guard/资源/小队等更强信号才升级。

```json
{
  "opponentProfileHints": {
    "TASK_RACER": ["tempo-drone"],
    "COMBAT_CONTROLLER": ["fortress"]
  }
}
```

画像识别后的策略分支通过 `profileBehaviors` 配置。每个 key 对应一类实战行为，值是启用该行为的画像列表；写到的 key 会替换默认集合，没写到的 key 继续继承默认配置。

```json
{
  "profileBehaviors": {
    "taskRacePressure": ["TASK_RACER", "ADVANCED_FULL_RULES", "CHAMPION"],
    "avoidRemoteWaterTaskChain": ["TASK_RACER", "COMBAT_CONTROLLER"],
    "penalizeWaterRoute": ["TASK_RACER", "COMBAT_CONTROLLER"],
    "protectTempoInsteadOfCurrentTask": ["TASK_RACER", "COMBAT_CONTROLLER"],
    "conserveDockWindowSpend": ["PASSIVE_FINISHER", "RESOURCE_ROUTE"],
    "counterMirroredWindow": ["COMBAT_CONTROLLER", "ADVANCED_FULL_RULES", "CHAMPION"],
    "waterTempoProtection": ["ADVANCED_FULL_RULES", "CHAMPION"],
    "championWaterTaskChain": ["ADVANCED_FULL_RULES", "CHAMPION"]
  }
}
```

`profiles.l1..l6` 也可以覆盖同一组 `profileBehaviors`。例如默认 `l3` 保留基础 `window` 模块，但把 `counterMirroredWindow` 配成 `[]`，避免基础任务竞速层继承冠军档的第三拍读牌。

注意：`OpponentProfile.ADVANCED_FULL_RULES` 用于 L5/L6 这类高阶全规则对手，`OpponentProfile.CHAMPION` 才用于今天外部三 demo 验证后的全能型冠军强档或对局中表现出 Rush、高任务分和控制点组合的强行为对手。L6 名称只会冷启动到 `ADVANCED_FULL_RULES`，不会等同于运行强度 100；全能型自身的 `profile=l6` 默认仍是 `strength=95`，`winrate/100` 才是冠军强档。

名称冷启动时，`l5/l6` 等高阶层级标签优先于泛化的 `champion/winrate/all-purpose/全能` 标签；强行为信号仍然第一优先。也就是说 `L5-leaderboard-champion`、`L5-grandmaster`、`L6-champion` 这类官方高阶 demo 不会仅凭名字被抬成 `CHAMPION`，除非对局中真的出现 Rush、高任务分和控制点组合等冠军压迫信号。

`taskRacePressure` 控制哪些画像会触发“对手正在抢任务链”的高压判断；配置为 `[]` 后，即使对手被识别为冠军型，也不会因为该信号强行争夺水路任务链。

`conserveDockWindowSpend` 控制 DOCK 初始窗口是否对指定画像保果不出首拍；配置为 `[]` 可以把同一套全能型策略切到更激进的窗口争夺风格。

`counterMirroredWindow` 控制窗口前两拍镜像献贡平局后，是否在第三拍用 `XIAN_GONG` 反制对手切 `BING_ZHENG`；配置为 `[]` 后会继续按原始牌表出 `BING_ZHENG`。

`waterTempoProtection` 控制哪些画像会触发“低值码头任务先让路，优先 PROCESS 出码头并锁定水路走廊”；配置为 `[]` 后，L6/高阶全规则/冠军型压力局面也会回到普通资源/任务优先级。

画像级阈值通过 `opponentProfileThresholds` 配置。它只覆盖指定画像的指定阈值，未覆盖的画像继续使用全局 `thresholds`。这用于同一套全能策略面对不同对手时改变预算、容忍度、停止线或任务路线偏好。

任务路线桶也走同一套阈值：`roadTaskRouteBonus`、`waterTaskRouteBonus`、`mountainTaskRouteBonus`、`branchTaskRouteBonus` 会根据任务里的 `routeBucket` 加权，`waterTaskNodeBonus` 仍用于码头/水站节点上下文。这样配置可以让同一套策略在强控制或高阶对手面前从“水路链抢位”切到“路面/山路任务节奏”，而不写死任何地图节点。

```json
{
  "thresholds": {
    "squadReinforceMinAvailable": 3,
    "roadTaskRouteBonus": 0,
    "waterTaskRouteBonus": 10,
    "waterTaskNodeBonus": 4,
    "mountainTaskRouteBonus": 0,
    "branchTaskRouteBonus": 0
  },
  "opponentProfileThresholds": {
    "CHAMPION": {
      "championWaterTaskChainDetourBudget": 0,
      "taskChainContestLeadTolerance": 56,
      "roadTaskRouteBonus": 38,
      "waterTaskRouteBonus": -6,
      "waterTaskNodeBonus": 2,
      "mountainTaskRouteBonus": 54,
      "bountyDetourBudget": 40,
      "bountyDetourMinRewardScore": 18
    },
    "RESOURCE_ROUTE": {
      "remoteResourceMinValue": 70,
      "resourceDetourHighBudget": 6
    },
    "COMBAT_CONTROLLER": {
      "roadTaskRouteBonus": 42,
      "waterTaskRouteBonus": -8,
      "waterTaskNodeBonus": 0,
      "mountainTaskRouteBonus": 36,
      "squadReinforceMinAvailable": 2,
      "breakGuardMaxGoodFruit": 2,
      "forcedPassMinRound": 999,
      "forcedPassMinFreshness": 100
    }
  }
}
```

画像级意图通过 `opponentProfileIntentBiases` 配置。它只覆盖指定画像的指定意图，未覆盖部分继续继承全局 `intentBiases`。画像级路线通过 `opponentProfileRouteBiases` 配置，只覆盖指定画像的指定 `ROUTE#WEATHER` 成本。画像级窗口牌表通过 `opponentProfileContestCards` 配置，只覆盖指定画像的指定窗口类型牌序。画像级资源价值通过 `opponentProfileResourceValues` 配置，只覆盖指定画像的指定资源类型价值。画像级任务加分通过 `opponentProfileTaskBonuses` 配置，只覆盖指定画像的指定任务处理类型。

```json
{
  "intentBiases": {
    "RESOURCE_CONTROL": 0
  },
  "routeBiases": {},
  "taskBonuses": {
    "CLAIM_TASK": -40
  },
  "resourceValues": {
    "ICE_BOX": 10
  },
  "opponentProfileIntentBiases": {
    "RESOURCE_ROUTE": {
      "RESOURCE_CONTROL": 40
    },
    "TASK_RACER": {
      "TASK_CAP_PUSH": 51
    }
  },
  "opponentProfileRouteBiases": {
    "TASK_RACER": {
      "WATER#CLEAR": 80
    }
  },
  "opponentProfileContestCards": {
    "COMBAT_CONTROLLER": {
      "GATE": ["YAN_DIE", "BING_ZHENG", "XIAN_GONG"]
    }
  },
  "opponentProfileResourceValues": {
    "RESOURCE_ROUTE": {
      "ICE_BOX": 90
    }
  },
  "opponentProfileTaskBonuses": {
    "TASK_RACER": {
      "CLAIM_TASK": 80
    }
  }
}
```

这个例子表示普通局面更保主线且不重视冰鉴，也不主动追低值领取任务；只要对手被识别为资源路线型，就提高资源反抢意图并把冰鉴价值抬回高档；对手被识别为任务竞速型时，则提高任务绕路和抢任务意图，抬高 `CLAIM_TASK` 任务价值，并临场偏好水路；对手被识别为设卡/控制型时，宫门窗口可以换成更针对性的牌序。

上例表示：默认至少保留 3 支小分队才支援己方 guard，但当对手通过行为被识别为设卡/小队控制型时，支援阈值降到 2，更早派 `SQUAD_REINFORCE` 保护低防关隘；同时对控制型对手允许单次投入 2 个好果破关，并抬高强通门槛，避免被对方设卡逼出过早 `FORCED_PASS`。对冠军型对手则可以单独扩大悬赏绕路预算、降低最低悬赏分，或保留更高的水路任务链领先容忍度，用追悬赏和抢任务链反压强策略局面。对高阶全规则对手可以单独放宽 `taskDetourContestedAdjustment`，只在 L5/L6 类压力下扩大普通远端任务绕路预算；对资源路线型对手则可以单独放宽远端资源阈值，反抢马、冰鉴和通行资源。

## 构建

```bash
mvn test
mvn package
```

打包产物：

```text
target/all-purpose-demo-java-client.jar
target/start.sh
```

## 运行

服务端按三个位置参数拉起：

```bash
target/start.sh 10042 127.0.0.1 30000
```

也可以直接运行 jar：

```bash
java -jar target/all-purpose-demo-java-client.jar 10042 127.0.0.1 30000
```

本地矩阵工具仍可使用命名参数：

```bash
java -jar target/all-purpose-demo-java-client.jar \
  --backend-host=127.0.0.1 \
  --backend-port=30000 \
  --player-id=10042
```

## 当前边界

- 已支持配置读取、profile/strength、模块开关、start.sh 三参数启动。
- 已把窗口、小分队、任务、资源、设卡、Rush 等主策略接入强度/模块门控。
- Phase 1 仍以强启发式策略为主，没有实现离线自动调参器。
- 默认配置需要持续用 L1-L6 正反手和 D 系列批量对战校准。

## 最新验证

- `20260625-l1-l2-profile-battle-validation`：对战验证输出在 `/Users/wangminghai/projects/teamCompetition/all-purpose-validation-runs/20260625-051435-l1-l2-profile-battle-validation/summary.corrected.md`。AP-l1 正反手对旧原始 L1 均 `425:425` 平分且双方交付，任务/资源均为 0；AP-l2 正反手对旧原始 L2 均 `764:736` 胜，正反手对 tier-L2 均 `756:667` 胜。AP-l1 对 `official-tier-demos/L1-starter-blocker` 正反手未交付并输给 tier-L1，原因是该 tier-L1 已包含设卡/guard 压力，超出纯 L1 移动层复刻边界。
- `20260625-l1-l2-profile-fidelity`：L1/L2 profile 更贴近原始 demo。L1 关闭 fallback PROCESS 站点，只处理地图动态声明的处理点；L2 提升到可处理脚下低风险任务的最低强度，保持脚下资源优先于任务，关闭远端任务绕路、窗口和对抗。
- `20260624-squad-weaken-threshold`：小分队削弱关隘门槛接入 `thresholds.squadWeakenMinAvailable`。默认强策略在路线前方有敌方 guard 时会附加 `SQUAD_WEAKEN`，配置抬高门槛后同局面不再削弱；L4 preset 设为 3，L5、L6、winrate 的该阈值同为 2，但 L6 仍是 `strength=95` 的层级复刻档。
- `20260624-squad-clear-threshold`：道路障碍小队清理接入 `thresholds.squadClearMinAvailable`，默认 2 并按规则下限钳制。测试覆盖只剩 1 名小分队时不再提交会被拒绝的 `SQUAD_CLEAR`，配置抬高到 3 后会保留 2 人小队给其他战术。
- `20260624-obstacle-forced-pass-thresholds`：相邻道路障碍的主车队动作接入 `obstacleForcedPassMinRound/obstacleForcedPassMinFreshness`。默认仍 `CLEAR`；配置触发后改为 `FORCED_PASS`，且不会再对同一障碍重复派 `SQUAD_CLEAR`。
- `20260624-squad-reinforce-threshold`：`SQUAD_REINFORCE` 接入小分队策略。默认在路线前方己方低防 guard 被对手逼近时支援，配置 `squadReinforceMinAvailable=3` 后同局面不支援；L4 的 `squadReinforceMaxDefense=5` 比 L5、L6、winrate 更愿意保己方关隘。
- `20260624-opponent-profile-squad-thresholds`：小分队支援/削弱阈值开始读取 `opponentProfileThresholds`。测试覆盖全局 `squadReinforceMinAvailable=3` 时默认不支援，但对手行为识别为 `COMBAT_CONTROLLER` 且画像阈值覆盖为 2 后，会动态派 `SQUAD_REINFORCE`。
- `20260624-opponent-profile-guard-thresholds`：破关/强通阈值开始读取 `opponentProfileThresholds`。测试覆盖全局 `breakGuardMaxGoodFruit=1` 时，控制型画像可覆盖为 2 并投入 2 个好果破关；也覆盖控制型画像把 `forcedPassMinRound/forcedPassMinFreshness` 抬高后，同局面不再过早强通。
- `20260624-opponent-profile-bounty-thresholds`：悬赏追击的最低奖励分和绕路预算开始读取 `opponentProfileThresholds`。测试覆盖全局关闭悬赏绕路时，识别到 `CHAMPION` 后可通过画像阈值单独追到 S09 悬赏路线。
- `20260624-opponent-profile-task-chain-thresholds`：通用任务链领先容忍度 `taskChainContestLeadTolerance` 开始读取 `opponentProfileThresholds`。测试覆盖全局容忍度为 0 且关闭冠军专线时，识别到 `CHAMPION` 后仍通过画像阈值保留 S09 水路任务链争夺并移动到 S05。
- `20260624-opponent-profile-task-detour-budget`：通用远端任务绕路的对抗加成 `taskDetourContestedAdjustment` 开始读取 `opponentProfileThresholds`。测试覆盖全局设为 0 时高任务分局面回主线，识别到 `ADVANCED_FULL_RULES` 且画像阈值恢复为 30 后重新绕取 S07 任务。
- `20260624-task-detour-base-budgets`：通用远端任务基础绕路预算高/中/低三档迁入 `taskDetourHighBudget/taskDetourMediumBudget/taskDetourLowBudget`。测试覆盖全局调高预算后，非对抗压力局面也能从 S04 主线转向 S07 高分任务。
- `20260624-task-detour-min-values`：普通远端任务最低价值迁入 `taskDetourAggressiveMinValue/taskDetourNormalMinValue`。测试覆盖预算很高但普通最低价值门槛调高后，同局面不再绕取 S07，方便只靠参数把 L3/L5 的任务贪心度和 L1/L2 的主线保护拉开。
- `20260624-task-score-delivery-discount`：`taskScoreDeliveryDiscountThreshold` 接入远端绕路任务估值。默认 999 保持当前冠军档不变；外部配置调低后，己方任务分达线时会给远端任务打折，即使 `TASK_CAP_PUSH` 很高也能回到验核/交付主线。
- `20260624-route-bias-cost-model`：`routeBiases` 接入 `MapGraph` 路径成本。默认 `winrate/100` 路线偏好为 0，不改变已验证冠军策略；测试覆盖并行官道/水路小地图中，默认交付走官道，配置 `WATER#CLEAR=80` 后同一地图改走水路，证明路线风格可以通过配置改变而不是写死。
- `20260624-l-tier-name-before-champion-hint`：修正对手画像冷启动优先级。L5/L6 名称提示优先进入 `ADVANCED_FULL_RULES`，`L5-grandmaster`、`L5-leaderboard-champion`、`L6-champion` 不再仅凭名字误判为 `CHAMPION`；`winrate/100` 仍是今天三外部 demo 验证后的全能型 100 强度档。
- `20260624-passive-name-task-race-threshold`：被动/L1 名称新增 `opponentPassiveNameTaskRacerTaskScore` 升级门槛。默认 35，修复 L1 对手拿到 30 分任务后被误识别为 `TASK_RACER` 的画像过敏；外部 JSON 可调低该门槛，让同一套全能型策略对被动名对手更早切到任务竞速防守。
- `20260624-zero-squad-availability-profile`：对手画像不再把 `squadAvailable=0` 解释成“小分队已用光”。部分低阶官方 demo 会以 0 表示未启用小分队模块，L1/被动名称在这种字段组合下仍保持 `PASSIVE_FINISHER`；真实小队控制仍由 `squadInFlight>0`、显式 `squadUsed` 或 `squadAvailable` 从默认基线下降来识别。
- `20260624-profile-extends`：外部 `profiles.<name>` 支持 `extends/baseProfile` 继承内置 L1-L6 或 `winrate` 档位，再局部覆盖强度、模块、意图、阈值、牌表和画像行为。测试覆盖 `custom-l3 extends l3` 会保留 L3 关闭设卡/Rush 的能力边界，同时只覆盖强度和 `xianGongFreshness`。
- `20260624-opponent-profile-intent-biases`：新增 `opponentProfileIntentBiases`，支持按对手画像覆盖意图偏置。测试覆盖全局 `RESOURCE_CONTROL=0` 时默认回主线，但识别到 `RESOURCE_ROUTE` 且画像意图覆盖为 40 后，会重新绕到 S07 反抢冰鉴；也覆盖全局 `TASK_CAP_PUSH=0` 时默认回主线，但识别到 `TASK_RACER` 且画像意图覆盖为 51 后，会重新绕到 S07 抢边界任务。
- `20260624-opponent-profile-bounty-intent`：悬赏追击开始读取画像级 `BOUNTY_CHASE` 意图。测试覆盖全局中等悬赏仍回主线，但识别到 `CHAMPION` 且配置 `opponentProfileIntentBiases.CHAMPION.BOUNTY_CHASE=68` 后，会沿悬赏路线移动到 S09。
- `20260624-opponent-profile-guard-intent`：任务点拦截设卡和关键点主动设卡开始读取画像级 `GUARD_PRESSURE` 意图。测试覆盖普通未知对手仍回主线，但识别到 `COMBAT_CONTROLLER` 且配置 `opponentProfileIntentBiases.COMBAT_CONTROLLER.GUARD_PRESSURE=104` 后，会在 S09/S10 触发设卡动作。
- `20260624-opponent-profile-tempo-intents`：终局急策、领先收束和窗口付费开始读取画像级 `RUSH_COMEBACK/LEAD_PROTECT/CONTEST_DOMINANCE` 意图。测试覆盖全局保守时普通未知/被动对手仍按主线或保果，但识别到 `CHAMPION` 且画像意图调高后，会提前 `RUSH_SPEED`、领先时跳过远端冰鉴直奔 S14，并在 DOCK 首拍追加 `WINDOW_CARD`。
- `20260624-opponent-profile-route-biases`：新增 `opponentProfileRouteBiases`，支持按对手画像覆盖路线偏置。测试覆盖全局路线仍走官道，但识别到 `TASK_RACER` 且画像配置 `WATER#CLEAR=80` 后，同一张并行官道/水路地图改走水路。
- `20260624-opponent-profile-contest-cards`：新增 `opponentProfileContestCards`，支持按对手画像覆盖窗口牌表。测试覆盖全局 GATE 首拍仍为 `BING_ZHENG`，但识别到 `COMBAT_CONTROLLER` 且画像牌表配置为 `YAN_DIE` 后，同一宫门窗口改出 `YAN_DIE`。
- `20260624-opponent-profile-resource-values`：新增 `opponentProfileResourceValues`，支持按对手画像覆盖资源价值。测试覆盖全局 `ICE_BOX=10` 时默认不绕路，但识别到 `RESOURCE_ROUTE` 且画像资源价值为 90 后，同一远端冰鉴局面重新绕到 S07。
- `20260624-opponent-profile-task-bonuses`：新增 `opponentProfileTaskBonuses`，支持按对手画像覆盖任务处理类型加分。测试覆盖全局 `CLAIM_TASK=-40` 时默认回主线，但识别到 `TASK_RACER` 且画像任务加分为 80 后，同一远端任务局面重新绕到 S07。
- `20260624-task-pressure-detour-budgets`：任务分不足压力模式下的绕路预算迁入 `taskDetourPressureHighBudget/taskDetourPressureLowBudget`。测试覆盖己方任务分为 0 时，把压力预算调成 0 后边界任务局面回到 S14 主线，用于配置化控制 L3/L5 的补任务强度。
- `20260624-task-opportunity-min-value`：任务意图/任务分压力入口的最低价值迁入 `taskOpportunityMinValue`。测试覆盖任务点和资源点分离时，把任务机会门槛调高后，低价值任务不再抢占主流程，资源路线接管到 S08。
- `20260624-opponent-profile-resource-thresholds`：远端资源最低价值和绕路预算开始读取 `opponentProfileThresholds`。测试覆盖全局 `remoteResourceMinValue=95` 会放弃 S07 冰鉴，但识别到 `RESOURCE_ROUTE` 对手且画像阈值覆盖为 70 后，会动态改走 S07 反抢资源。
- `20260624-passive-finisher-behavior-profile`：稳完赛画像新增行为识别。无名对手已验核或已有交付分，且任务、资源、小队消耗都低于 `opponentPassive*` 阈值时，会动态识别为 `PASSIVE_FINISHER`；外部配置可把 `opponentPassiveTaskScoreMax=-1` 关闭该行为入口。
- `20260624-requested-strength-naming`：运行配置字段从 `strength` 改成 `requestedStrength`，避免把候选默认值 100 误读成 profile 最终强度；测试覆盖 `ALL_PURPOSE_PROFILE=l6` 未显式强度时解析为 `l6/95`，显式 `ALL_PURPOSE_STRENGTH=100` 时只是进入“L6 模块组合 + 100 强度覆盖实验”。
- `20260624-profile-preset-loader`：新增 `AllPurposeStrategyTables.loadProfilePreset(configPath, profile)`，测试和工具加载 L1-L6 默认档时不再写成 `load(..., 100)`，降低把 L6 默认 95 误读成 100 的风险。
- `20260624-all-purpose-l1-l6-after-dock-lock-one-shot`：默认 `winrate/100` 对 L1-L6 正反手 12/12 通过。
- L6 正反手结果均为全能型 671、L6 481；全能型任务分 90，L6 任务分 30。
- 本次修正确认 `winrate/100` 为三外部 demo 验证后的全能型最高胜率档，`l6/95` 为可配置复刻档。
- `20260624-resource-intent-bias-scoring`：`intentBiases.RESOURCE_CONTROL` 接入远端资源有效价值和绕路预算。测试覆盖默认绕取边界冰鉴，调低 `RESOURCE_CONTROL` 后同一地图回主线。
- `20260624-task-intent-bias-scoring`：`intentBiases.TASK_CAP_PUSH` 接入任务机会识别、远端任务评分和绕路预算。测试覆盖默认不绕 10 分边界任务，调高 `TASK_CAP_PUSH` 后同一地图改为走任务点。
- `20260624-fast-delivery-intent-budget`：`intentBiases.FAST_DELIVERY` 接入远端资源和任务绕路预算。默认 `winrate/100` 行为不变；调高后会放弃边界冰鉴和加工点后的边界任务绕路，直接回主线交付。
- `20260624-fresh-delivery-intent-icebox`：`intentBiases.FRESH_DELIVERY` 接入 ICE_BOX 普通使用阈值和宫门最终段阈值。默认不变；调高后会在更高鲜度时提前使用冰鉴，调低后更省冰鉴。
- `20260624-guard-pressure-intent-control`：`intentBiases.GUARD_PRESSURE` 接入任务点拦截设卡距离和主动设卡 tempo skip 阈值。默认不变；调高后更早在任务点设卡，也会在中等领先时继续布防拖慢对手。
- `20260624-contest-dominance-intent-window`：`intentBiases.CONTEST_DOMINANCE` 接入 DOCK 首拍窗口付费意愿。默认保持现有画像模型；调高后 passive dock 场景也出牌，调低后 active dock 场景也保果。
- `20260624-rush-comeback-lead-protect-intents`：`intentBiases.RUSH_COMEBACK` 接入落后局面的 Rush 提速阈值，调高后可在更早回合/更短终点距离触发 `RUSH_SPEED`；`intentBiases.LEAD_PROTECT` 接入领先局面的完赛保护阈值，调高后会更早停止边界资源/任务绕路。
- `20260624-score-margin-thresholds`：领先/落后分差判定迁入 `leadProtectScoreMargin/rushComebackScoreMargin`。测试覆盖己方只领先 20 分时，默认 30 分门槛仍绕取 S07 冰鉴，配置领先门槛为 10 后进入完赛保护直奔 S14。
- `20260624-bounty-chase-intent-route`：`intentBiases.BOUNTY_CHASE` 接入活跃破关悬赏路线选择。默认不绕中等悬赏，调高后同一地图会转向悬赏节点；新增 `bountyDetourMinRewardScore/bountyDetourBudget` 到策略配置。
- `20260624-l-tier-fine-grained-profile-matrix`：L1-L6 preset 补齐细粒度 `intentBiases` 和关键阈值矩阵。测试覆盖 L1 主线交付、L2 资源、L3 任务、L4 设卡/悬赏、L5 Rush、L6 接近但低于 `winrate/100` 的强档差异。
- `20260624-rush-timing-thresholds`：Rush 提速/保鲜触发迁入 `thresholds`，新增 `rushDeliveryClockRound/rushDeliveryDistanceCost/rushProtectFreshness`；L5 profile 仍开启 Rush，但触发比 `winrate/100` 更保守。
- `20260624-l5-profile-conservative-full-rules`：新增 L5 profile 约束，保证 L5 仍开启 resource/task/guard/window/squad/rush 全规则模块，但 `championWaterTaskChainDetourBudget`、`championWaterTempoLockRounds` 和 Rush 触发阈值都低于或保守于 `winrate/100`，证明它不是冠军强档别名。
- `20260624-partial-strategy-overlay`：修复外部 JSON 根层配置语义，单独调整一个 threshold、任务加分或窗口牌表时，不会丢失默认策略表；调参器后续可以只输出变更项。
- `20260624-behavior-first-opponent-profile`：修正对手画像优先级，Rush/高任务分/guard/小队/资源等行为证据会覆盖误导性低阶名称；同时保留 L3 型对手优先路路节奏、泛化对手逼近水路任务时拦截 S04 的分支。
- `20260624-explicit-strength-override`：运行配置现在区分“未提供 strength”和“显式提供 strength”。默认 `profile=l4` 保持 L4 preset 强度，显式 `profile=l4 strength=100` 可以用于调参器拉高强度但保留 L4 模块组合。
- `20260624-l6-vs-champion-strength-contract`：补回归锁定语义：`winrate/100` 才是三外部 demo 验证后的冠军强档；`profile=l6` 未显式覆盖时解析为 `strength=95`，显式覆盖只表示“L6 模块组合 + 100 强度覆盖实验”，不代表 L6 本身是 100。
- `20260624-advanced-full-rules-profile`：拆分对手画像语义。`l5/l6` 名称提示现在进入 `ADVANCED_FULL_RULES`，仍默认触发高阶水路链、节奏保护和窗口反制；`CHAMPION` 保留给 `winrate/100` 冠军强档名称或 Rush/高任务分/控制点组合行为升级，避免把 L6 误读成 100 强度。
- `20260624-opponent-profile-hints-config`：冷启动名称提示迁入 `opponentProfileHints` 配置，并按 profile 增量合并；外部 JSON 可以把新对手名映射到 `TASK_RACER`、`COMBAT_CONTROLLER` 等画像，不需要改 Java 代码。
- `20260624-profile-behaviors-config`：画像识别后的实战行为集合迁入 `profileBehaviors`。测试覆盖默认高阶全规则/冠军画像仍抢水路任务链，配置把对应画像加入 `avoidRemoteWaterTaskChain` 后会转向非 S05 路线。
- `20260624-tier-profile-behavior-overrides`：L1-L6 preset 开始覆盖画像行为集合。当前 `l3` 保留基础窗口模块，但关闭 `counterMirroredWindow`，`l4/l6` 继续保留窗口反制能力。
- `20260624-dock-window-conservatism-config`：DOCK 首拍保果迁入 `profileBehaviors.conserveDockWindowSpend`。默认 L1/L2 类画像保果，外部 JSON 配成空数组后会改为首拍出牌。
- `20260624-mirror-window-counter-config`：窗口反镜像迁入 `profileBehaviors.counterMirroredWindow`。默认 L4/高阶全规则/冠军型画像会第三拍献贡反制，外部 JSON 配成空数组后回到原始牌表 `BING_ZHENG`。
- `20260624-task-race-pressure-config`：任务竞速压力迁入 `profileBehaviors.taskRacePressure`。默认 L3/高阶全规则/冠军型画像触发任务链高压，外部 JSON 配成空数组后同局面不再强争 S05。
- `20260624-water-tempo-protection-config`：水路节奏保护迁入 `profileBehaviors.waterTempoProtection`。默认 `ADVANCED_FULL_RULES/CHAMPION` 触发低值码头任务让路，外部 JSON 配成空数组后不再先 PROCESS。
- `20260624-opponent-profile-thresholds-config`：新增 `opponentProfileThresholds`，支持按画像覆盖数值阈值。测试覆盖对应画像的 `championWaterTaskChainDetourBudget=0` 后，不再走默认 S05 水路链。
- `20260624-task-route-bucket-thresholds`：任务路线桶加分开始读取 `opponentProfileThresholds`。`ROAD/WATER/MOUNTAIN/BRANCH` 任务可分别通过 `roadTaskRouteBonus/waterTaskRouteBonus/mountainTaskRouteBonus/branchTaskRouteBonus` 调权，码头/水站额外读取画像级 `waterTaskNodeBonus`。新增测试覆盖控制画像下高分码头任务会被画像级路面任务权重拉回路面节奏。`20260624-210938-winrate-vs-official` 验证全能型对官方 T1-T6 双向 12 场全胜，T6 从上一轮双向失败改善为双向 `721:692` 胜；当前最小分差为 22，后续 TODO 是在不丢 T6 胜率的前提下继续扩大 T3/T5 等中高阶场次的最小分差。
- `20260624-resource-values-config`：资源价值从 Java 硬编码迁入 `resourceValues` 配置，默认值保持旧策略不变；测试覆盖外部 JSON 调低 `ICE_BOX` 后 L2 preset 不再抢该资源。
- `20260624-resource-detour-thresholds`：远端资源最低价值和高/中价值绕路预算改为 `thresholds` 配置；测试覆盖默认会绕取可接受成本内的冰鉴，调低预算或抬高最低价值后改走主线。
- `20260624-break-guard-good-cap`：破关好果投入上限改为 `breakGuardMaxGoodFruit` 配置，默认仍为 2；测试覆盖配置成 1 后关键关隘削防只投入 1 个好果。
- `20260624-forced-pass-gate`：强通触发门槛改为 `forcedPassMinRound/forcedPassMinFreshness` 配置；测试覆盖默认仍会晚段强通，调高门槛后回到主线 MOVE。
- `OpponentProfileTest` 和 `AllPurposeStrategyTablesTest` 覆盖未知名字对手的行为识别与可配置阈值：资源库存会识别为资源路线，小队投入识别为控制型，高任务分 + Rush/guard 信号识别为冠军型。
