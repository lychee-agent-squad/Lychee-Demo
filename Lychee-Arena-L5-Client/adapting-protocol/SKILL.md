---
name: adapting-protocol
description: 当需要根据 Markdown、文本、PDF 转文本、API 规格、Socket/TCP/WebSocket 文档、帧格式规则、JSON 消息结构、动作载荷表、错误码或客户端/服务端协议示例来适配客户端代码时使用。
dimensions:
   基础技能:[通用协议适配]
---

# 通信协议客户端适配

## 概览

把通信协议文档转化为可落地的客户端改造步骤。把用户提供的协议当作权威来源，而不是固定模板：先抽取传输方式、帧格式、消息外壳、消息流程、载荷字段、枚举、错误处理和时序规则，再修改客户端代码。

## 工作流程

1. 阅读用户提供的协议文档。文档较大时，先搜索标题和章节：传输方式、帧格式、消息格式、消息流程、动作、错误、结束/关闭。
2. 运行 `scripts/protocol_adapter.py analyze <protocol-file> --out <report.md> --summary-json <summary.json>`，生成第一版适配报告。
3. 阅读生成的报告和协议原文中的相关章节。脚本推断如果过于泛化，或与协议原文冲突，以协议原文为准并手动修正理解。
4. 将协议概念映射到目标客户端：
   - 帧格式和编解码器
   - 连接生命周期
   - 注册、握手或认证流程
   - 服务端事件分发
   - 请求、命令或动作载荷构造
   - 本地状态更新
   - 协议级错误与业务级拒绝
5. 实现时补充测试，至少覆盖：半包、粘包、非法帧、未知字段/枚举、必填字段、重复/乱序提交、典型成功流程和典型错误流程。
6. 如果客户端需要起步代码，运行 `scripts/protocol_adapter.py scaffold <protocol-file> --language java|python --out-dir <dir>`，再把生成的编解码骨架和报告改造成项目内代码。

## 脚本命令

```bash
python scripts/protocol_adapter.py analyze protocol.md --out protocol-report.md --summary-json protocol-summary.json
python scripts/protocol_adapter.py scaffold protocol.md --language java --package com.example.protocol --out-dir generated
python scripts/protocol_adapter.py scaffold protocol.md --language python --out-dir generated
python scripts/protocol_adapter.py frame --name registration --data '{"playerId":1}'
python scripts/protocol_adapter.py decode --input framed-message.bin
python scripts/protocol_adapter.py self-test
```

`frame` 和 `decode` 只适用于“长度前缀 + JSON”类型协议。如果协议使用 HTTP、WebSocket 原生帧、protobuf、分隔符或二进制包，把这些命令只当作示例，必须按协议文档实际描述实现帧格式。

## 适配规则

- 严格保留字节级帧格式。UTF-8 JSON 长度前缀必须按编码后的字节数计算，不能按字符数计算。
- 流式解码器必须在多次读取之间保留未消费字节，并且必须支持一次网络读取中包含多条完整消息。
- 除非协议明确要求，否则不要依赖单次 socket read、换行边界、缓冲区大小或字段顺序。
- 对服务端新增或未知字段保持兼容；只有客户端发送缺失必填字段或帧格式错误时才应失败。
- 区分传输/协议级错误和普通响应/事件消息中的业务级拒绝。
- 从服务端权威消息中缓存 sessionId、matchId、round、sequence、服务端分配 ID 等关键标识。
- 后续请求需要回传标识时，必须原样回传协议下发值，不要根据示例自行拼造。
- 除非协议明确说明不区分大小写，否则枚举值按大小写敏感处理。
- 不要把样例里的业务规则硬编码到无关客户端；只有用户明确要适配该具体业务协议时才使用样例业务语义。

## 协议来源

用户提供的协议文档是唯一权威来源。生成的报告只用于导航和初步抽取；在修改客户端代码之前，必须回到原协议确认每个消息、字段、枚举和时序规则。

## 常见错误

| 错误 | 修正 |
|---|---|
| 把样例消息名复制到无关客户端 | 从目标协议文档中抽取真实消息名 |
| 只处理 JSON，忽略 TCP/WebSocket 帧边界 | 先实现可靠的流式帧解码 |
| 把 `accepted=true`、HTTP 200 或类似字段直接当作业务成功 | 阅读协议中的结果、事件和错误字段 |
| 遇到未知字段就反序列化失败 | 除非协议禁止，否则忽略或保留未知字段 |
| 用字符串长度计算线上长度 | 使用编码后的字节长度 |
