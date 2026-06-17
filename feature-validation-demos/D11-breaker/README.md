# D11-breaker：破关强攻型

## 定位

检测下一跳的敌方设卡，优先 BREAK_GUARD 清除，资源不足或时间紧时改 FORCED_PASS，触发 PASS 窗口后出强牌。

## 规则侧重

- `BREAK_GUARD`（攻坚：attackValue = good×2 + bad×4）
- `FORCED_PASS`（强制通行，触发 PASS 窗口）
- PASS 窗口三拍出牌
- RESTING 后继续推进
- 破关悬赏（需处于落后状态才能得分）

## 核心决策

```
检测 nextHop 是否有敌方设卡：
  有 → 计算 attackValue，是否 >= defense？
    是 → BREAK_GUARD(nextHop, good, bad)
    否 → 攻坚超 3 次 或 round>=300 或 freshness<60 → FORCED_PASS
       → 否则 WAIT（积累资源）
触发 PASS 窗口 → 出牌：YAN_DIE > QIANG_XING > XIAN_GONG > BING_ZHENG
```

## 构建与运行

```bash
mvn package -f D11-breaker/pom.xml
java -jar D11-breaker/target/official-d11-breaker-java-client.jar --player-id=11
```

## 推荐对战

| 对手 | 验证内容 |
|------|---------|
| D10-guard-builder | 完整攻防对抗，验证 BREAK_GUARD 和 FORCED_PASS 流程 |
| D19-rush-finisher | 破关后的终局节奏 |
