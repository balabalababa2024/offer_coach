# Mock LLM

一个零依赖、OpenAI 兼容的 Mock LLM 服务，用于：

- 无 API Key 演示文字面试；
- pytest / CI 确定性执行；
- 不消耗真实 LLM 额度。

它复用项目数据库里已有的 `lmstudio` provider：

| 配置 | 值 |
|---|---|
| Provider ID | `lmstudio` |
| Base URL | `http://localhost:1234` |
| Model | `qwen2.5-7b-instruct`（mock 忽略） |
| API Key | `lm-studio`（mock 忽略） |

## 启动

```bash
python agent-tests/mock-llm/server.py
# 可选：MOCK_LLM_PORT=1234 MOCK_LLM_MODEL=mock-model
```

健康检查：

```bash
curl http://127.0.0.1:1234/health
```

## 让应用使用 Mock

### 方式一：设置页切换默认 Provider（推荐演示）

后端启动后，在「设置 → 模型服务」里把默认 Provider 切到 **LM Studio**。
前端创建面试时使用默认 Provider，就会请求 `http://localhost:1234`。

### 方式二：显式指定 Provider

创建面试时传 `llmProvider: "lmstudio"`，例如 pytest：

```bash
TEST_LLM_PROVIDER=lmstudio pytest -m slow
```

## 支持的 Mock 响应

| 场景 | 识别方式 | 返回 |
|---|---|---|
| 出题 | prompt 含「questions 数组 / 出题 / 面试题」，或含「共 N 个主问题」 | 固定题目 + 每题 1 个追问 |
| 批次评估 | prompt schema 含 `questionEvaluations` | 固定分数、评语、参考答案 |
| 总结 | schema 含 `overallFeedback` 且不含 `questions` | 固定总结 |
| 连通性测试 | prompt 含 `Reply with OK only` | `OK` |

## 注意

- 这是**测试/演示用**服务，不承诺题目和评分质量。
- 语音面试的流式链路只做了基础 SSE 兼容，正式演示建议走文字面试。
- 端口 1234 被占用时，改 `MOCK_LLM_PORT`，并同步修改数据库里 `lmstudio` provider 的 base-url。
