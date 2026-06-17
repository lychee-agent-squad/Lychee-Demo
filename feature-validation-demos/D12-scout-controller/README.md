# D12-scout-controller：侦查控制型

## 定位

提前派小队侦查主线关键节点（S14/S13/S11/S10），主车经过时自动享受处理时间减免，S14 验核可减 3 秒。

## 规则侧重

- `SQUAD_SCOUT`（小队侦查）
- 探路标记（`scoutedNodeIds`）
- 处理时间减免（VERIFY_GATE -3s，PROCESS -减免量）
- INTEL 资源使用（`USE_RESOURCE: INTEL`，指定 targetNodeId）
- 标记过期与重侦查

## 核心决策

```
小队侦查优先级：S14 > S13 > S11 > S10
触发条件：squadAvailable>0 + 目标无有效标记 + 切比雪夫距离≤15
己方有 INTEL → USE_RESOURCE(INTEL, targetNodeId=S14)
主车经过标记节点时无需特殊动作，服务端自动应用减免
```

## 构建与运行

```bash
mvn package -f D12-scout-controller/pom.xml
java -jar D12-scout-controller/target/official-d12-scout-controller-java-client.jar --player-id=12
```

## 推荐对战

| 对手 | 验证内容 |
|------|---------|
| D06-task-opportunist | 探路标记减时对任务处理的叠加收益 |
| D08-obstacle-engineer | 侦查 vs 清障的小队人手分配 |
