# 性能冒烟

只读接口的短时压测，验证登录和主要列表接口在并发下没有明显错误率 / 超时。

## 前置条件

- 后端已启动，依赖（PostgreSQL / Redis / MinIO）可用
- 已有测试账号（默认 `agent_tests_user` / `AgentTest123`）

## 安装

```bash
pip install -r agent-tests/perf/requirements.txt
```

## 运行

无界面短时冒烟：

```bash
locust -f agent-tests/perf/locustfile.py \
  --headless -u 10 -r 2 -t 30s \
  --host http://localhost:8080
```

打开 Web UI 调参：

```bash
locust -f agent-tests/perf/locustfile.py --host http://localhost:8080
# 浏览器访问 http://localhost:8089
```

## 覆盖接口

| 权重 | 接口 |
|---|---|
| 5 | `GET /api/resumes` |
| 4 | `GET /api/voice-interview/sessions` |
| 3 | `GET /api/interview-schedule` |
| 2 | `GET /api/voice-interview/imports` |
| 2 | `GET /api/voice-interview/wrong-questions` |
| 1 | `GET /api/interview/skills` |
| 1 | `GET /api/llm-provider/list` |

## 判定建议

- 错误率 < 1%
- P95 < 500ms（本地开发机，仅作冒烟参考）
- 不创建面试/日程/录音数据，避免污染测试环境

## 环境变量

| 变量 | 默认值 |
|---|---|
| `BASE_URL` | `http://localhost:8080` |
| `TEST_USERNAME` | `agent_tests_user` |
| `TEST_PASSWORD` | `AgentTest123` |

也可用命令行 `--host` 覆盖地址。
