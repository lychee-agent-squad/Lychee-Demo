# Lychee Arena L5 Client 设计文档

更新时间：2026-06-17

## 1. 文档目标

本文档描述进化版 demo `Lychee-Arena-L5-Client` 当前客户端工程的设计、已实现能力、未实现能力和后续进阶方向。

L5 客户端定位为“评分驱动的强策略自动玩家”：在不读取服务端内部状态、不读取 replay 未来信息的前提下，仅基于服务端实时下发的 `start` 和 `inquire` 公共信息，自动生成每回合动作，与另一个客户端连接服务端完成双人对战并决出胜负。

说明：源码目录当前仍为 `E:\Lychee-Arena-L5-Client`，这是原工程路径；进化后的 Maven 产物、启动入口、默认注册版本和文档名称均已切换为 `Lychee-Arena-L5-Client` / `L5`。

## 2. 工程边界

工程路径：

```text
E:\Lychee-Arena-L5-Client
```

技术栈：

```text
Maven + Java 8 + Netty + Fastjson + JUnit 5
```

运行方式：

```powershell
java -jar target\Lychee-Arena-L5-Client-1.0.0-SNAPSHOT.jar --host=127.0.0.1 --port=30000 --playerId=1002 --name=green-l5
```

配置文件：

```text
src/main/resources/l5-strategy.json
```

策略实现原则：

- 客户端只使用服务端实时下发的公开数据。
- 不读取服务端内存、随机种子、未来天气、未来任务或 replay 未来帧。
- 所有硬编码策略参数尽量下沉到 `l5-strategy.json`。
- 每回合最多输出三类动作：主车队动作 1 个、小分队动作 1 个、窗口出牌动作 1 个，避免服务端动作冲突。
- 对战汇报统一使用“红方/绿方”描述阵营；服务端协议字段中仍可能出现 `RED` / `BLUE`，客户端只按协议字段解析。

## 3. 总体架构

当前客户端分为五层：

| 层级 | 主要文件 | 职责 |
|---|---|---|
| 启动层 | `L5ClientApplication.java` | 解析启动参数，创建 Netty 客户端和 L5 策略对象 |
| 网络层 | `LycheeNettyClient.java` | 连接服务端，处理 registration、ready、inquire、action、over |
| 协议层 | `ArenaProtocol.java`、`ArenaFrame.java` | 处理 5 位长度前缀协议、JSON 编解码 |
| 状态层 | `GameSnapshot.java`、`PlayerState.java`、`ActionCommand.java` | 维护实时局面、玩家状态、动作包序列化 |
| 策略层 | `strategy/*Planner.java` | 根据局面、加权路线和目标评分输出主车队、小分队、窗口动作 |

核心调度入口：

```text
L5Strategy.decide(GameSnapshot snapshot)
```

当前决策顺序：

1. 如果自己参与活跃窗口争夺，优先出 `WINDOW_CARD`，主车队本回合 `WAIT`。
2. 如果没有窗口争夺，计算主车队动作。
3. 在非窗口状态下，额外计算一个小分队动作。
4. 将主车队动作、小分队动作、窗口动作合并到同一个 `GameActions.actions[]` 中。

## 4. 已实现功能点

### 4.1 独立客户端连接能力

已实现：

- TCP 连接服务端。
- 发送 `registration`。
- 接收 `start`。
- 发送 `ready`。
- 接收每回合 `inquire`。
- 发送 `action`。
- 接收 `over` 后关闭连接。
- 支持命令行指定 host、port、playerId、name。

相关文件：

```text
ClientOptions.java
L5ClientApplication.java
LycheeNettyClient.java
ArenaProtocol.java
```

### 4.2 实时局面建模

`GameSnapshot` 已支持解析和维护：

- matchId、round、phase。
- 自己和对手的 `PlayerState`。
- 所有玩家列表。
- 地图节点 `nodes`。
- 地图边 `edges`。
- 公开任务 `tasks`。
- 窗口争夺 `contests`。
- 悬赏 `bounties`。
- 回合事件 `events`。
- actionResults。

`PlayerState` 已支持解析：

- playerId、teamId、state。
- currentNodeId、nextNodeId、routeEdgeId、routeType。
- edgeProgressPermille、edgeTotalMs。
- freshness、goodFruit、badFruit。
- verified、delivered、retired。
- currentProcess。
- squadAvailable、squadInFlight。
- guardActionPoint。
- resources、buffs。
- totalScore、taskScore、bountyScore。

### 4.3 多动作包能力

`ActionCommand` 已从单动作升级为动作包模型。

支持主动作：

```text
WAIT
MOVE
DELIVER
VERIFY_GATE
CLAIM_RESOURCE
USE_RESOURCE
CLAIM_TASK
CLEAR
PROCESS
dock
SET_GUARD
BREAK_GUARD
FORCED_PASS
RUSH_SPEED
RUSH_PROTECT
```

支持小分队动作：

```text
SQUAD_SCOUT
SQUAD_CLEAR
SQUAD_REINFORCE
SQUAD_WEAKEN
```

支持窗口动作：

```text
WINDOW_CARD
```

支持协议字段：

```text
targetNodeId
resourceType
taskId
rushTactic
contestId
card
extraGoodFruit
goodFruit
badFruit
```

### 4.4 配置驱动策略

已新增：

```text
src/main/resources/l5-strategy.json
```

当前配置包含：

- 宫门节点 `S14`。
- 终点节点 `S15`。
- RUSH 起始阈值 `390`。
- 冰鉴保鲜阈值。
- RUSH_PROTECT 和 RUSH_SPEED 使用阈值。
- 资源优先级。
- 设卡候选节点。
- 小分队清障目标。
- 小分队侦查目标。
- 码头/驿站处理类型。
- 高价值窗口类型。
- 各类窗口争夺的出牌优先级。

加载器：

```text
L5StrategyConfig.java
L5StrategyConfigLoader.java
```

如果配置文件加载失败，客户端会回退到默认策略配置。L5 在原配置上新增了路线成本、目标绕路成本、任务收益权重和资源价值等评分参数。

## 5. 已实现策略点

### 5.1 路线选择策略

实现文件：

```text
RoutePlanner.java
RouteEvaluator.java
ObjectivePlanner.java
TaskPlanner.java
```

已实现：

- 未验关时，以 `S14` 为主目标。
- 已验关时，以 `S15` 为主目标。
- L5 使用 Dijkstra 风格的加权路线搜索，不再只按 BFS 跳数选路。
- 路线成本纳入边距离、routeType、障碍惩罚、敌方设卡惩罚。
- `ObjectivePlanner` 会把验关点、终点、任务点、资源点放入同一个目标池评分。
- 在非 RUSH 阶段，允许为了高价值皇榜任务或高价值资源做收益为正的绕路。
- 对低分、临期、绕路成本过高的任务会主动放弃，避免拖慢交付。
- 优先避开障碍节点和敌方设卡节点。
- 如果避让失败，会降级为可通行路径，避免完全停滞。

当前路线策略已经从“稳定可完赛优先”的 BFS，进化为“稳定完赛 + 加权收益”的 L5 路线策略。

### 5.2 主车队移动策略

实现文件：

```text
MainConvoyPlanner.java
```

已实现：

- 忙碌、读条、休整、争夺中时主动 `WAIT`。
- 如果正在移动，持续提交 `MOVE nextNodeId`。
- 到达 `S14` 且未验关时提交 `VERIFY_GATE`。
- 到达 `S15` 且已验关时提交 `DELIVER`。
- 路线下一跳有障碍时提交 `CLEAR`。
- 否则按路线规划提交 `MOVE`。

### 5.3 资源策略

实现文件：

```text
ResourcePlanner.java
```

已实现：

- 鲜度低于配置阈值时使用 `ICE_BOX`。
- 没有马匹/RUSH 加速 buff 时，优先使用 `FAST_HORSE`，其次 `SHORT_HORSE`。
- 在资源点按优先级领取资源。
- 避免重复领取已经持有且即时收益较低的马匹、冰鉴类资源。
- 路线目标评分会根据资源价值决定是否提前绕路抢资源。

当前资源优先级：

```text
FAST_HORSE
ICE_BOX
SHORT_HORSE
PASS_TOKEN
OFFICIAL_PERMIT
INTEL
BOAT_RIGHT
```

### 5.4 皇榜任务策略

实现文件：

```text
TaskPlanner.java
```

已实现：

- 当前节点存在可完成任务时，选择分数最高的任务。
- 过滤已完成、失败、过期或不属于自己的任务。
- 检查任务鲜度要求。
- 非 RUSH 阶段允许为了高分任务绕路，但会同时计算任务分、到达成本、回主线成本和过期风险。
- 避免小分队清掉近处 T04 清障任务目标，防止主车队任务分损失。

### 5.5 驿站/码头/过程节点策略

实现文件：

```text
ProcessPlanner.java
```

已实现：

- `BOARD` 类型节点提交 `dock`。
- `WATER_TRANSFER`、`TRANSFER`、`PASS_TRANSFER`、`PALACE_TRANSFER` 等类型提交 `PROCESS`。
- 不对 `VERIFY` 类型使用通用 `PROCESS`，验关由 `VERIFY_GATE` 处理。
- 记录已提交过的过程节点，避免在同一节点反复 `PROCESS` 导致卡死。

### 5.6 设卡、攻坚、强制通行策略

实现文件：

```text
GuardPlanner.java
```

已实现：

- 在配置的战略节点尝试 `SET_GUARD`。
- 设卡前检查：
  - 当前节点是否是战略节点。
  - 是否处于 RUSH 前。
  - 好果是否足够。
  - 当前节点是否已有有效设卡。
  - 对手是否落后于本方相对关门距离。
- 遇到下一跳敌方设卡时，优先 `BREAK_GUARD`。
- 攻坚时根据敌方 defense、己方 goodFruit/badFruit 计算投入。
- RUSH 阶段满足条件时，可将 `BREAK_ORDER` 绑定到 `BREAK_GUARD`。
- 当无法有效攻坚时，降级为 `FORCED_PASS`。

说明：

- 策略层已实现设卡、攻坚、强行通行动作生成。
- 是否实际触发取决于比赛局面。当前烟测对手 L3 没有主动设卡，因此攻坚和强制通行没有在烟测中发生。

### 5.7 窗口争夺策略

实现文件：

```text
WindowContestPlanner.java
```

已实现：

- 识别自己参与的活跃 contest。
- 输出 `WINDOW_CARD`，携带 `contestId` 和 `card`。
- 根据 contestType 从配置读取出牌优先级。
- 只选择当前资源能支付的牌。
- 无法支付时出 `ABSTAIN`。
- 高价值窗口可绑定 `BREAK_ORDER`。

支持窗口类型：

```text
RESOURCE
TASK
GATE
DOCK
PASS
OBSTACLE
```

支持卡牌：

```text
YAN_DIE
QIANG_XING
XIAN_GONG
BING_ZHENG
ABSTAIN
```

说明：

- 窗口策略代码和单元测试已覆盖。
- 当前服务端烟测没有触发实际窗口争夺，因此未产生 `WINDOW_CONTEST_START` 和 `WINDOW_CARD_REVEAL` 运行事件。

### 5.8 小分队策略

实现文件：

```text
SquadPlanner.java
```

已实现：

- RUSH 阶段禁止派出新小分队。
- 有可用小分队人手时，优先远程清障。
- 支持 `SQUAD_CLEAR`。
- 支持 `SQUAD_WEAKEN` 削弱敌方设卡。
- 支持 `SQUAD_REINFORCE` 增强己方设卡。
- 开局早期支持 `SQUAD_SCOUT` 候选点侦查。
- 避免对同一目标重复派遣小分队。
- 避免清掉近处主车队可拿分的 T04 清障任务目标。

烟测结果中：

- 小分队派遣 2 次。
- 小分队失败 0 次。

### 5.9 宫宴冲刺策略

实现文件：

```text
RushPlanner.java
```

已实现：

- 第 390 回合后或服务端 phase 为 RUSH 时进入 RUSH 策略判断。
- 鲜度风险较高时使用 `RUSH_PROTECT`。
- 鲜度安全且没有马匹/RUSH 加速时使用 `RUSH_SPEED`。
- 支持 `BREAK_ORDER` 绑定：
  - `VERIFY_GATE`
  - `BREAK_GUARD`
  - `WINDOW_CARD`

烟测结果中：

- 进化前版本与当前 L5 策略实际使用过 `RUSH_PROTECT`。

### 5.10 L5 统一目标评分雏形

实现文件：

```text
ObjectivePlanner.java
RouteEvaluator.java
L5Strategy.java
```

已实现：

- `L5Strategy` 作为进化版策略入口，复用原稳定 planner，并接入新的路线/目标评分能力。
- `RouteEvaluator` 使用加权路径代价替代纯跳数 BFS。
- `ObjectivePlanner` 对任务、资源和主线目标进行统一评分。
- 评分维度包括：
  - 任务分。
  - 资源价值。
  - 直接去关门的成本。
  - 绕路后回主线的额外成本。
  - 任务过期安全余量。
  - 障碍和敌方设卡风险。
- 新增回归测试证明：
  - L5 会选择低总路程成本的多跳路线，而不是旧策略的少跳高成本路线。
  - L5 会为了近路高价值马匹资源绕路。
  - L5 会放弃临期低分任务，优先走更优主线。

## 6. 当前验证结果

最近一次验证：

```text
mvn -q test
mvn -q package
```

结果：

```text
全部通过
```

进化前版本服务端烟测基线：

```text
winnerPlayerId = 2002
进化前版本 score = 739
L3 score = 729
InvalidCount = 0
SquadDispatchCount = 2
SquadFailedCount = 0
```

说明：

- 进化前版本 已能连接服务端并独立对战。
- 进化前版本 已能完成路线推进、任务、资源、验关、RUSH_PROTECT、交付。
- 本场烟测未覆盖真实窗口争夺和敌方设卡攻坚，因为 L3 客户端未主动制造这些局面。
- L5 本次进化新增的三条策略单元测试，在旧实现下会失败，在新实现下通过，用于证明进化后的策略选择优于进化前的固定 BFS/局部任务贪心。

## 7. 未实现或当前不足的功能点

### 7.1 全局最优路径搜索仍未完全完成

当前 L5 已实现加权 Dijkstra 路线和任务/资源目标评分，已不再是纯 BFS + 简单绕路。

已推进：

- 基于边距离、routeType、资源收益、任务收益、障碍和敌方设卡风险的统一代价函数雏形。
- 多目标候选点评分：主线、任务、资源。
- 低收益/临期任务自动放弃。

尚未实现：

- 天气倍率和鲜度损耗的精确纳入。
- 3-5 步局面前瞻。
- 对手路线预测后的抢点/避让。
- 水路、山路、官道多路线收益比较模型。

### 7.2 窗口争夺仍是静态出牌策略

当前窗口出牌按照配置优先级选择可支付卡牌。

尚未实现：

- 根据对手历史出牌习惯调整卡牌。
- 根据当前拍数、比分、剩余资源做纳什/混合策略。
- 主动制造窗口争夺。
- 诱导对手进入低收益窗口。
- 高价值窗口的保底胜率估计。

### 7.3 设卡策略偏保守

当前设卡只在配置节点、对手落后、RUSH 前、资源足够时触发。L5 路线评分已经会将敌方设卡作为风险惩罚，但主动设卡仍偏保守。

尚未实现：

- 根据对手实际路径预测提前设卡。
- 根据天气和路段速度计算设卡收益。
- 多设卡生命周期管理。
- 主动布置“诱敌攻坚”的卡点。
- 和小分队增援/削弱联动的完整攻防组合。

### 7.4 攻坚和强制通行缺少深度成本评估

当前攻坚会尝试用好果/坏果满足 defense。

尚未实现：

- 攻坚失败后的 RESTING 风险评估。
- 与 `FORCED_PASS` 时间税的精确收益比较。
- 攻坚触发悬赏收益的完整评估。
- 多回合连续削弱后再攻坚的规划。

### 7.5 小分队缺少完整到达时间模拟

当前小分队避免重复派遣，但未精确模拟服务端 completeRound。

尚未实现：

- 基于节点坐标和天气计算小分队到达时间。
- 根据小分队落地顺序预测战果。
- 与主车队读条完成时间协调。
- 小分队侦查结果的显式记忆和后续策略利用。

### 7.6 皇榜任务策略已接入目标评分，但仍未做刷新节奏优化

当前任务策略已从当前节点和小范围绕路，进化为任务收益、绕路成本、回主线成本和过期风险联合评分。

尚未实现：

- 全局任务刷新节奏优化。
- 任务过期倒计时的精确收益模型。
- RUSH 任务优先级动态切换。
- 与窗口保护期、任务争夺窗口的主动联动。

### 7.7 资源策略已接入目标评分，但缺少库存竞争预测

当前资源领取仍按固定优先级执行，但路线目标已经会根据资源价值决定是否提前绕路。

尚未实现：

- 根据对手距离预测资源是否会被抢。
- 主动争夺资源窗口。
- 根据当前路线、天气、鲜度和任务动态调整资源优先级。
- `BOAT_RIGHT` 与 DOCK 窗口的主动规划。

### 7.8 没有完整赛后学习系统

当前客户端不做历史局学习。

尚未实现：

- 对手策略画像。
- 卡牌出牌频率统计。
- 路线选择统计。
- 参数自动调优。

## 8. 后续进阶方向

### 8.1 L5.1：完整统一动作评分器

当前 L5 已实现 `ObjectivePlanner` 作为目标评分雏形。下一步新增更完整的 `ActionScorer`：

- 每个候选动作都计算收益分。
- 收益维度包括时间、鲜度、任务分、资源分、风险、对手干扰概率。
- 最终选择最高分动作，而不是固定优先级短路。

目标：

```text
从规则驱动升级为评分驱动。
```

### 8.2 L5.2：多步路线搜索

当前已新增 `RouteEvaluator`：

- 使用 Dijkstra 计算加权路径。
- 将障碍、敌方设卡、边距离、routeType 纳入边权。

下一步：

- 将天气倍率、鲜度损耗、资源点、任务点纳入更精确的多步状态转移。
- 支持 3-5 步局面前瞻。

目标：

```text
从 BFS 路线升级为收益路线。
```

### 8.3 L5.3：窗口博弈模型

新增 `WindowBattleModel`：

- 记录对手已出过的卡。
- 估计对手剩余资源和可出牌集合。
- 根据当前窗口类型、轮次、比分选择最优卡。
- 对关键窗口使用混合策略，降低被克制概率。

目标：

```text
从固定出牌表升级为动态博弈。
```

### 8.4 L5.4：攻防联动模型

增强 `GuardPlanner` 和 `SquadPlanner`：

- 预测对手必经节点。
- 提前设卡。
- 小分队增援己方设卡。
- 小分队削弱敌方设卡。
- 攻坚、强行通行、绕路三者统一比较。

目标：

```text
形成设卡、增援、削弱、攻坚、强行通行的组合拳。
```

### 8.5 L5.5：任务与资源联合规划

当前已新增 `ObjectivePlanner`：

- 将皇榜任务、资源点、验关、交付纳入同一个目标池。
- 每回合计算目标收益。
- 避免为了低收益资源或任务耽误交付。

下一步：

- 将码头、驿站过程节点、窗口保护期和对手距离纳入同一目标池。

目标：

```text
从局部贪心升级为全局目标规划。
```

### 8.6 L6：强对手自适应客户端

L6 可以在 L5 基础上继续加入：

- 对手路径预测。
- 对手资源库存推断。
- 对手卡牌偏好学习。
- 动态参数调优。
- Monte Carlo 局面模拟。
- 多策略 ensemble。
- 赛后 replay 训练，但正式比赛实时阶段仍不能读取未来 replay。

目标：

```text
从强规则客户端升级为自适应博弈客户端。
```

## 9. 当前结论

当前 `Lychee-Arena-L5-Client` 已经具备以下核心能力：

- 可独立启动并连接服务端。
- 可与 L3 客户端完成双人对战。
- 支持主车队移动、资源、任务、过程节点、验关、交付。
- 支持小分队探路、清障、增援、削弱动作生成。
- 支持设卡、攻坚、强制通行动作生成。
- 支持窗口出牌动作生成。
- 支持宫宴冲刺和 RUSH 策略。
- 支持配置驱动和多 planner 模块化扩展。
- 支持 L5 加权路线搜索。
- 支持任务/资源/主线目标统一评分雏形。
- 支持临期低收益任务过滤，降低因贪心任务导致的交付延误。

当前已经从“强规则型进化前版本”进化为“评分驱动雏形 L5”。它仍不是自学习型 L6，后续重点应放在完整动作评分器、多步局面前瞻、窗口博弈模型、攻防联动模型和赛后参数学习上。

## 10. 2026-06-17 送达闭环与收束优化

本次优化目标是保证 L5 不再因为流程节点或低收益绕路导致无法完成“宫门验核 -> 终点交付”的闭环，并在对战 L4 时形成稳定优势。

已更新能力：
- `ProcessPlanner` 会读取上一回合 `actionResults.errorCode=PROCESS_REQUIRED`，如果服务端明确要求当前节点先处理流程，则优先补发 `PROCESS` 或 `dock`。
- 主车队调度中，流程节点处理优先级提前到当前节点任务、资源和路线目标之前，避免在驿站、码头、水驿、关隘等需要处理时继续错误移动。
- L5 将任务分达标线从 60 调整为 40，拿到两项普通任务收益后即开始收束到宫门，不再为了额外低收益任务从主线回头绕行。
- L5 硬收束回合从 470 提前到 430，避免后期仍追逐资源或任务导致无法送达。
- 新增回归测试覆盖“服务端返回 PROCESS_REQUIRED 后必须重试流程”和“40 任务分后不能从 S09 回头追 S05/S04 码头任务”。

验证结果：
- L5 vs L4 对战中，双方均完成送达。
- L5 在第 446 回合送达，得分 522。
- L4 在第 474 回合送达，得分 433。
- L5 胜出，说明当前 L5 已能在完成闭环的同时保留任务收益优势。
