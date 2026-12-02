# 测试策略

## 目标

在有限的应届生项目周期内，优先保证：

1. 认证边界和跨用户越权不可绕过；
2. 语音面试、录音导入、日程、错题清单的核心接口可回归；
3. CI 能拦截后端编译/单测和前端构建问题；
4. 需要外部依赖的慢用例可单独执行，不阻塞快速回归。

## 分层

| 层 | 工具 | 范围 | 命令 |
|---|---|---|---|
| 后端单测 / 集成 | JUnit 5 + Mockito + AssertJ | 行为分计算、存储服务、Provider、核心 Service | `./gradlew :app:test --no-daemon` |
| API 自动化 | pytest + requests | 健康检查、认证、基础业务、安全边界、监考、录音、错题 | `cd agent-tests && pytest -m "not slow"` / `pytest -m slow` |
| 前端构建 | TypeScript + Vite | 类型检查、生产构建 | `cd frontend && pnpm build` |
| 浏览器冒烟 | Playwright | 登录、保留页面渲染 | `python agent-tests/e2e/ui_smoke.py` |
| 依赖安全 | OSV API / pnpm audit | 后端 Gradle 运行时依赖、前端生产依赖 | `python agent-tests/security/osv_scan.py` |
| 手工 E2E | 浏览器 + 假摄像头 | 摄像头监考、语音对话 | 见 README |
| 性能冒烟 | Locust | 登录 + 简历/面试/日程/录音/错题列表 | `locust -f agent-tests/perf/locustfile.py` |

## 用例矩阵

| 模块 | 快速用例 | 慢用例（Redis/MinIO） |
|---|---|---|
| 健康检查 | 进程可达、依赖健康、OpenAPI、traceId | - |
| 认证 | 注册、重复注册、错误密码、登录、`/me`、401 | - |
| 安全 | 受保护路由表、JWT 篡改、日程 IDOR、WebSocket 握手/归属校验 | 语音会话 / 抓拍 / 错题越权（待补） |
| 基础业务 | 简历、技能、日程列表 | - |
| 日程增强 | JD / 简历字段持久化 | - |
| 语音监考 | - | 创建会话、事件、抓拍、同意、删除 |
| 录音导入 | - | 上传、异步转写、列表、删除 |
| 错题清单 | - | 手动标记、按次数/日期排序、取消 |

## CI

`.github/workflows/ci.yml`：

- `backend`：JDK 21，`./gradlew :app:test --no-daemon`；
- `frontend`：pnpm 10，`pnpm install --frozen-lockfile` + `pnpm build`。

API 慢用例依赖 PostgreSQL / Redis / MinIO，当前在本地执行，后续可增加 Compose + API tests job。

## 已知缺口

- 错题清单的“自动聚合评分 < 60”已有 Service 单测，仍缺少带真实评估数据的 API 用例；
- 页面级浏览器冒烟已覆盖；摄像头人脸检测和语音对话仍靠手工/假摄像头验证；
- 录音导入真实 Whisper 转写未纳入自动化；
- 性能冒烟目前只覆盖只读接口；
- 前后端生产依赖已分别通过 OSV / pnpm audit（0 已知漏洞），OWASP ZAP 动态扫描尚未接入。
