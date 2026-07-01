# L0 Registration Keepalive SDD

## 定位

L0 是官方 demo 梯度的通信基线，不进入强度排行。它的目标是给选手一个最小可运行参照：客户端只要做到注册、ready 和持续空动作心跳，就不应该因为协议生命周期问题掉线。

## 策略边界

L0 不做策略决策：

1. 不移动。
2. 不领取资源。
3. 不领取任务。
4. 不设卡、不破卡、不清障。
5. 不验核、不交付。
6. 不解析地图路线和站点功能。

这意味着 L0 几乎一定不会完赛，也不用于胜率校准。

## 协议行为

1. 启动后使用命令行参数建立 TCP 连接。
2. 连接成功后发送 `registration`。
3. 收到 `start` 后读取 `matchId` 和 `round`，发送 `ready`。
4. 收到 `inquire` 后读取当前 `round`，发送 `actions: []`。
5. 收到 `error` 后记录完整报文并继续等待。
6. 收到 `over` 后正常结束。

## 地图泛化

L0 不读取任何具体地图字段，因此不会写死节点 ID、路线结构、站点功能、资源分布或任务分布。后续 L1 以上 demo 才承担地图策略验证。

## 独立性

L0 是独立 Maven 工程，目录内包含全部源码、测试、构建配置和说明。它不 import 其它官方 demo，也不复用其它 demo 的策略代码或公共底座。

## TDD 覆盖

1. `ProtocolMessagesTest`：验证 `registration`、`ready`、空动作心跳字段。
2. `LengthPrefixedJsonTest`：验证 5 位 UTF-8 字节长度前缀和粘包拆帧。
3. `L0RegistrationKeepaliveAgentTest`：验证完整生命周期：注册、ready、连续心跳、over 退出，以及 error 报文不导致 agent 主动退出。

## 验收标准

1. `mvn test` 通过。
2. `mvn package` 通过并生成可运行 jar。
3. 与本地服务端联调时，能够注册成功并持续回复空动作心跳。
4. 日志中能清楚看到 `start -> ready` 和 `inquire -> empty heartbeat`。
