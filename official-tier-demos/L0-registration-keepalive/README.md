# L0 Registration Keepalive

L0 是官方分层 demo 的最低基线。它只验证参赛客户端是否能完成 TCP 连接、注册、ready 和每帧空动作心跳，不实现移动、资源、任务、设卡、验核、交付或对抗策略。

## 验证目标

1. 建立 TCP 长连接。
2. 连接成功后立即发送 `registration`。
3. 收到 `start` 后保存 `matchId`，并按 `start.round` 发送 `ready`。
4. 收到每个 `inquire` 后，使用 `inquire.round` 发送 `actions: []` 空动作心跳。
5. 收到 `over` 后正常退出。
6. 收到 `error` 时记录日志，不主动退出进程。

## 地图适配

L0 不读取、不判断、不使用任何地图节点、路线或站点功能，因此不会依赖固定节点 ID。它的价值是验证通信生命周期是否健康，而不是验证地图策略。

## 运行环境

- JDK 21。
- Maven 3.8 或更高版本。
- 运行时依赖会由 Maven 打包进 shaded jar。

## 构建和测试

```bash
mvn test
mvn package
```

## 连接本地服务端

```bash
java -jar target/l0-registration-keepalive-1.0.0-SNAPSHOT.jar \
  --host 127.0.0.1 \
  --port 30000 \
  --player-id 1 \
  --player-name OfficialL0 \
  --version 1.0
```

常用参数：

| 参数 | 默认值 | 说明 |
| --- | --- | --- |
| `--host` | `127.0.0.1` | 服务端地址 |
| `--port` | `30000` | 服务端端口 |
| `--player-id` | `1000` | 注册玩家 ID |
| `--player-name` | `OfficialL0` | 注册队名 |
| `--version` | `1.0` | 客户端版本 |

## 预期日志

正常情况下可以看到：

```text
[L0] connect 127.0.0.1:30000 playerId=1
[L0] start match=... round=1 -> ready
[L0] inquire round=1 -> empty heartbeat
[L0] inquire round=2 -> empty heartbeat
```

如果服务端持续下发 `inquire`，L0 应持续回复空动作心跳，直到收到 `over` 或连接关闭。
