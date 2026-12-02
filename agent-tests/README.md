# agent-tests

AI 面试平台的 API 自动化测试，使用 **pytest + requests**，独立于 Java 源码目录。

## 目录结构

```
agent-tests/
├── conftest.py            # 公共 fixture：HTTP 客户端、测试账号登录
├── pytest.ini             # pytest 配置和 slow 标记
├── requirements.txt
├── utils/
│   └── api_client.py      # 简单的 API 客户端封装
├── mock-llm/
│   ├── server.py          # OpenAI 兼容的 Mock LLM（端口 1234）
│   └── README.md
├── e2e/
│   ├── ui_smoke.py        # Playwright 页面级冒烟
│   ├── requirements.txt
│   └── README.md
├── perf/
│   ├── locustfile.py      # 只读接口性能冒烟
│   ├── requirements.txt
│   └── README.md
├── security/
│   ├── osv_scan.py        # Gradle 依赖 OSV 漏洞扫描
│   └── README.md
└── tests/
    ├── test_health.py     # 健康检查 / 冒烟
    ├── test_auth.py       # 注册、登录、token、未授权访问
    ├── test_security.py   # 受保护路由、JWT 篡改、日程 IDOR
    ├── test_basic_apis.py # 简历、技能、日程列表
    ├── test_schedule.py   # 日程 JD / 简历关联
    ├── test_proctoring.py # 语音会话、摄像头事件、抓拍、知情同意（slow）
    ├── test_audio_import.py # 录音上传、异步转写、列表、删除（slow）
    └── test_wrong_questions.py # 错题手动标记、排序、取消（slow）
```

## 覆盖方向

| 层级 | 文件 | 覆盖点 |
|---|---|---|
| 冒烟 | `test_health.py` | 进程可达、依赖健康检查（依赖未启动自动跳过）、OpenAPI 文档（需登录） |
| 认证层 | `test_auth.py` | 注册、重复注册、错误密码、登录、`/me`、无 token 401 |
| 安全边界 | `test_security.py` | 受保护路由、JWT 篡改、跨用户日程 IDOR |
| WebSocket 安全 | `test_ws_security.py` | 无 token 握手 401、跨用户会话 1008 拒绝 |
| 基础业务层 | `test_basic_apis.py` | 简历/技能/日程列表接口可用 |
| 日程增强 | `test_schedule.py` | 日程 JD / 简历字段持久化 |
| 语音监考 | `test_proctoring.py` | 创建语音会话、上报离屏事件、抓拍、知情同意、删除清理 |
| 录音导入 | `test_audio_import.py` | 上传音频、异步转写、列表、删除 |
| 错题清单 | `test_wrong_questions.py` | 手动标记、按次数/日期排序、取消标记 |
| 页面冒烟 | `e2e/ui_smoke.py` | 登录 + 8 个保留页面渲染 |
| 性能冒烟 | `perf/locustfile.py` | 登录 + 主要只读列表接口短时并发 |
| 依赖安全 | `security/osv_scan.py` | Gradle 运行时依赖的 OSV 漏洞扫描 |
| 语音 / 复盘 | 待补 | 自动评分聚合、评估详情 |

## 前置条件

- 后端已启动：`http://localhost:8080`
- 依赖服务可用：PostgreSQL、Redis、MinIO
- 语音监考 / 录音导入用例需要 Redis 与 MinIO
- 语音/复盘用例后续需要可用的 LLM Provider，或使用 Mock LLM
- Python 3.10+

## 无 Key 运行（Mock LLM）

如果本地没有可用的 LLM Key，或者希望测试确定性执行，先启动 mock：

```bash
python agent-tests/mock-llm/server.py
```

然后把数据库中默认 Provider 切到 **LM Studio**（设置页），或者在 pytest 里显式指定：

```bash
TEST_LLM_PROVIDER=lmstudio pytest -m slow
```

Mock 复用数据库里已有的 `lmstudio` provider（`http://localhost:1234`），不需要改 provider 配置。

## 安装与运行

```bash
cd agent-tests
python -m venv .venv
source .venv/Scripts/activate   # Git Bash；PowerShell 用 .venv\Scripts\Activate.ps1
pip install -r requirements.txt
```

快速回归（不需要 Redis / LLM）：

```bash
pytest -m "not slow"
```

完整执行（包含语音监考等 slow 用例）：

```bash
pytest -m slow
```

全部执行：

```bash
pytest
```

性能冒烟（需要 Locust，且后端依赖可用）：

```bash
pip install -r agent-tests/perf/requirements.txt
locust -f agent-tests/perf/locustfile.py \
  --headless -u 10 -r 2 -t 30s --host http://localhost:8080
```

详见 [perf/README.md](perf/README.md)。

页面级浏览器冒烟（需要前后端已启动）：

```bash
pip install -r agent-tests/e2e/requirements.txt
python -m playwright install chromium
python agent-tests/e2e/ui_smoke.py
```

详见 [e2e/README.md](e2e/README.md)。

后端依赖漏洞扫描：

```bash
python agent-tests/security/osv_scan.py
```

详见 [security/README.md](security/README.md)。

## 环境变量

| 变量 | 默认值 | 说明 |
|---|---|---|
| `BASE_URL` | `http://localhost:8080` | 后端地址 |
| `TEST_USERNAME` | `agent_tests_user` | 公共测试账号用户名 |
| `TEST_PASSWORD` | `AgentTest123` | 公共测试账号密码 |

示例：

```bash
BASE_URL=http://localhost:8080 pytest -m "not slow"
```

## 测试数据说明

- `conftest.py` 会自动注册 `agent_tests_user`；已存在则直接登录，不重复造账号。
- `test_auth.py` 每次会注册一个唯一用户名（带随机后缀），用于验证注册流程。
- 后续语音用例会在模块结束时删除自己创建的会话。

## 环境相关行为

- `/actuator/health` 会检查 PostgreSQL、Redis、MinIO；依赖未启动时返回 503，对应用例自动 `skip` 并提示原因。
- `/actuator/info` 未认证即可访问，用于判断后端进程是否可达。
- `/v3/api-docs` 在当前安全配置下需要登录，用例会带上 token。
- 后续语音用例会先检查 Redis 连通性；Redis 未启动时自动 `skip`，不会把环境问题误报成代码失败。

## 暂未覆盖

- 前端 UI / 浏览器测试
- 语音评估 / 复盘（待补）
- 错题自动聚合（评分 < 60）的带评估数据用例
- 知识库向量化 / RAG（已移除）
- LLM 输出质量的断言（当前只验证接口结构）
