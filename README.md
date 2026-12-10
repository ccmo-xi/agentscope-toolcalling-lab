# AgentScope Java 工具调用实践

一个使用 `ReActAgent` 查询模拟订单的 Java 示例。注册工具和调用 Agent 的做法参考 [AgentScope Java v2.0.5 官方 ToolCallingExample](https://github.com/agentscope-ai/agentscope-java/blob/v2.0.5/agentscope-examples/documentation/src/main/java/io/agentscope/examples/documentation2/tool/ToolCallingExample.java)。上游和本示例采用 [Apache-2.0](LICENSE)。本示例提供订单工具和可重复运行的本机协议验收服务。

## Windows 本地演示

使用 JDK 21 和 Maven。首次运行需要下载依赖。无参数时，应用在 `127.0.0.1` 上开一个临时端口模拟模型，无需 API Key。若没有 D 盘，将命令中的 Maven 缓存参数改为本机路径。

```powershell
mvn -B '-Dmaven.repo.local=D:\Cache\maven\repository' compile exec:java
```

2026-12-10 在 Windows、JDK 21.0.8 和 Maven 3.8.9 上实际运行：

```text
PASS TEST-123 | 1 Java tool call | result round trip | SHIPPED: TEST-123 via Demo Express
PASS TEST-404 | 1 Java tool call | result round trip | NOT_FOUND: no matching order
```

`OrderAgent` 用 `Toolkit` 注册 `lookup_order`。第一次模型请求携带工具名和参数定义，模拟服务返回带调用 ID 的 `tool_calls`。AgentScope 解析参数并执行 Java 方法，再把工具结果和调用 ID 加进第二次模型请求。`OfflineModel` 检查参数定义、工具结果和调用 ID，应用检查工具执行次数与最终回复。两条结果均来自本地模拟，证明客户端协议和框架链路可运行。

## 可选真实模型

在当前 PowerShell 会话通过安全方式设置 `LLM_BASE_URL`（服务根地址）、`LLM_API_KEY` 和 `LLM_MODEL`。模型服务须支持 `/v1/chat/completions` 的工具调用。真实模型路径尚未实测。

```powershell
mvn -B '-Dmaven.repo.local=D:\Cache\maven\repository' compile exec:java '-Dexec.args=--live TEST-123'
```
