# D08-obstacle-engineer：清障工程型

## 定位

主动清理主线必经障碍，顺路完成 T04 清障任务拿分，小队提前扫路，主车不停步推进。

## 规则侧重

- `CLEAR`（主车清障）
- `SQUAD_CLEAR`（小队提前清障）
- T04 清障任务（`CLAIM_TASK` + `CLEAR`）
- 障碍阻挡与残留通行税
- 主车清障 vs 小队清障的协同关系

## 核心策略

```
已交付 → WAIT
忙碌状态 → WAIT
到 S15 且已验核 → DELIVER
到 S14 未验核 → VERIFY_GATE
当前节点有障碍 → CLAIM_TASK(T04) 或 CLEAR
前方 1 跳有障碍 → CLEAR（主车提前清理）
前方较远有障碍 → MOVE + 同时 SQUAD_CLEAR（小队异步清理）
否则 → MOVE toward 目标
```

## 工程结构

```
D08-obstacle-engineer/
├── pom.xml
├── demo-metadata.yaml
├── README.md
└── src/main/java/com/huawei/game/demo/official/d08/
    ├── D08ClientApplication.java
    ├── D08Config.java
    ├── D08ObstacleEngineerAgent.java    ← 核心策略
    ├── client/                          ← 复制自 L3
    ├── protocol/                        ← 复制自 L3
    └── map/                             ← 复制自 L3
```

## 构建与运行

```bash
# 构建
mvn package -f D08-obstacle-engineer/pom.xml

# 运行（默认连接 127.0.0.1:30000，playerId=8）
java -jar D08-obstacle-engineer/target/official-d08-obstacle-engineer-java-client.jar

# 自定义参数
java -jar ... --backend-host=192.168.1.1 --backend-port=30000 --player-id=8
```

## 推荐对战

| 对手 | 验证内容 |
|------|---------|
| D13-squad-disruptor | 主车 CLEAR vs 小队 SQUAD_CLEAR 的协同与冲突 |
| D01-sprinter | 清障后的路线速度对比，验证清障收益 |

## 预期关键事件

- `OBSTACLE_CLEAR`：主车清理障碍成功
- `OBSTACLE_RESIDUAL_TAX`：障碍清理后的残留通行税结算
- `TASK_COMPLETE`：T04 清障任务完成
- `DELIVER_SUCCESS`：完成交付
