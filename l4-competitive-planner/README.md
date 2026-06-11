# L4 Competitive Planner Demo

L4 是官方对战 demo 的“综合规划层”。它以 L3 的对抗能力为底座，额外加入 Rush 阶段判断和更激进的残局选择。

## 主要策略

- 继承 L3 的关隘、窗口卡、小队清障/侦查/削弱策略。
- 对高价值资源路线做收益判断，收益足够时允许小幅绕路。
- Rush 阶段已验核且距离终点仍较远时，优先提交 `RUSH_SPEED`。
- Rush 阶段破敌方关隘时，如急策次数可用，给 `BREAK_GUARD` 绑定 `rushTactic=BREAK_ORDER`。
- 所有规划动作条件不足时回退到稳定送达逻辑。

## 启动

```powershell
mvn test
mvn package
java -jar target/official-l4-competitive-planner-java-client.jar --player-id 2 --backend-host 127.0.0.1 --backend-port 30000
```

也可以通过环境变量覆盖：`LYCHEE_PLAYER_ID`、`LYCHEE_BACKEND_HOST`、`LYCHEE_BACKEND_PORT`。
