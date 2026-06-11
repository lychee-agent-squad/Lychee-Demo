# L3 Combat Squad Demo

L3 是官方对战 demo 的“对抗小队层”。它继承 L2 的送达、资源、天气、任务和障碍处理能力，并在公开状态允许时增加关隘、小队和窗口卡动作。

## 主要策略

- 主车队仍优先完成验核和交付。
- 在 `S10/S11/S13/S14` 等关键节点，资源足够时尝试 `SET_GUARD`。
- 下一跳存在敌方关隘时，按荔枝资源估算攻击值，优先 `BREAK_GUARD`，必要时 `FORCED_PASS`。
- 主路线上有远端障碍时，主车队继续推进，小队提交 `SQUAD_CLEAR`。
- 窗口争夺中按资源选择 `YAN_DIE/QIANG_XING/XIAN_GONG/BING_ZHENG`。

## 启动

```powershell
mvn test
mvn package
java -jar target/official-l3-combat-squad-java-client.jar --player-id 1 --backend-host 127.0.0.1 --backend-port 30000
```

也可以通过环境变量覆盖：`LYCHEE_PLAYER_ID`、`LYCHEE_BACKEND_HOST`、`LYCHEE_BACKEND_PORT`。
