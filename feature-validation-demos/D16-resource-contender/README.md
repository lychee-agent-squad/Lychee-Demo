# D16-resource-contender：资源争夺型

## 定位

D16 主动追逐公开资源，当前位置有资源就优先 `CLAIM_RESOURCE`，附近有资源则放宽绕路预算，尽量和对手形成 `RESOURCE_WINDOW`。

## 强应用规则

- `CLAIM_RESOURCE`
- `RESOURCE_WINDOW`
- `WINDOW_CONTEST`
- `OBJECT_BUSY`

## 核心决策

```text
当前节点有资源 -> 立即 CLAIM_RESOURCE
附近有资源 -> 主动绕路，记录 resourceContestTargets
进入窗口 -> 出可支付的强窗口牌
高价值资源 OBJECT_BUSY -> 只错峰退避，后续继续争夺
低价值资源或资源不可用 -> 拉黑该资源对象，换目标或回交付
```

## 构建与运行

```bash
mvn package -f D16-resource-contender/pom.xml
java -jar D16-resource-contender/target/official-d16-resource-contender-java-client.jar --player-id=16
```

## 推荐对战

| 对手 | 验证内容 |
|------|---------|
| D04-resource-hunter | 两个资源型 demo 抢同一高价值资源 |
| D14-window-duelist | RESOURCE_WINDOW 触发和窗口牌结算 |
