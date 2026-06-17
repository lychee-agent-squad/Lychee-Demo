# D13-squad-disruptor：小队干扰型

## 定位

综合使用三种小队战术（CLEAR/REINFORCE/WEAKEN），异步干扰对手节奏，主车同步推进不等待。

## 规则侧重

- `SQUAD_CLEAR`（清除主线障碍）
- `SQUAD_REINFORCE`（增援己方设卡，抵抗削弱/风化）
- `SQUAD_WEAKEN`（削弱对方设卡 defense）
- 延迟落地（3–15 轮后生效）
- 目标失效（`SQUAD_FAILED`）处理

## 核心决策

```
小队动作优先级：
1. 前方有障碍 → SQUAD_CLEAR（提前清路）
2. 对方有设卡 + squadAvailable>=2 → SQUAD_WEAKEN
3. 己方有设卡 + squadAvailable>=2 → SQUAD_REINFORCE
4. 以上均无 → 不派小队，节省人手
RUSH 阶段 → 停止提交新小队动作
```

## 构建与运行

```bash
mvn package -f D13-squad-disruptor/pom.xml
java -jar D13-squad-disruptor/target/official-d13-squad-disruptor-java-client.jar --player-id=13
```

## 推荐对战

| 对手 | 验证内容 |
|------|---------|
| D10-guard-builder | SQUAD_WEAKEN 削弱设卡的实际效果 |
| D08-obstacle-engineer | 两种清障方式的协同与防重复 |
