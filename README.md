# 面试复盘 · AI 语音面试教练

[![CI](https://github.com/balabalababa2024/offer_coach/actions/workflows/ci.yml/badge.svg)](https://github.com/balabalababa2024/offer_coach/actions/workflows/ci.yml)

> 基于 [Snailclimb/interview-guide](https://github.com/Snailclimb/interview-guide)（AGPL-3.0）二次开发，聚焦 **语音面试 + 复盘闭环**。

## 项目定位

这是一个面向求职者的 AI 语音面试练习平台。相比原项目，本项目做了产品化裁剪和重做：

- **保留**：账号登录、简历管理/分析、简历润色、语音面试、面试记录与复盘、面试日程、模型服务设置。
- **移除**：文字面试模块、知识库 / RAG / 问答助手。
- **重做**：暖黄绿视觉体系、语音优先的导航与配置入口、面试记录只展示语音面试。
- **新增**：摄像头抓拍与离屏检测、录音导入与转写、日程 JD/简历联动、错题清单。

## 当前功能

### 账号与数据隔离

- JWT 注册 / 登录 / refresh / me
- Spring Security 保护业务接口
- 简历、语音面试、日程等数据按用户隔离
- 语音 WebSocket 握手校验 JWT，并校验会话归属

### 简历

- PDF / DOCX / DOC / TXT 上传与解析
- AI 简历分析、评分与 PDF 导出
- 简历润色工坊：STAR、量化成果、JD 适配、ATS 优化等模式

### 语音面试

- 基于面试方向、难度、计划时长发起
- 支持基于简历发起
- 支持自定义 JD
- 实时语音对话、阶段推进、暂停 / 恢复
- 摄像头监考：本机人脸检测，离开画面 3 秒警告并抓拍，每 10 秒定时抓拍
- 行为分：技术分 90% + 行为分 10%，离开画面每次扣 5 分（封顶 20）
- 人脸检测使用 MediaPipe FaceLandmarker，WASM 与模型随仓库放在 `frontend/public/mediapipe` 和 `frontend/public/models`，离线可用
- 面试完成后异步生成评估与复盘

### 录音复盘

- 上传外部面试录音（mp3 / wav / m4a / aac / ogg / webm / flac，最大 50MB）
- Redis Stream 异步转写，前端轮询状态
- 默认 Mock 转写，可切换本地 Whisper 服务
- 真实转写需启动 `asr-service/` 并配置 `APP_TRANSCRIPTION_PROVIDER=whisper`
- 转写结果落库、按用户隔离、支持删除
- 在录音复盘页查看、复制转写文本

### 面试记录与复盘

- 语音面试历史
- 评估状态轮询
- 复盘详情：总分、优势、改进建议、逐题反馈与参考答案

### 错题清单

- 自动汇总语音评估中评分 < 60 的题目
- 支持在评估详情里手动标记错题
- 按错误次数或最近日期排序

### 面试日程

- 邀请解析、日历视图、状态流转
- 关联目标岗位 JD 与简历
- 从日程直接发起针对性语音模拟面试（带上简历与 JD）

### Mock LLM

`agent-tests/mock-llm/` 提供一个 OpenAI 兼容的本地 Mock 服务（端口 1234），用于：

- 无 LLM Key 时演示评估链路
- pytest / CI 确定性执行
- 不消耗真实模型额度

> Mock 只替代 LLM 推理，不替代语音 ASR/TTS。语音面试仍需要可用的 `AI_BAILIAN_API_KEY`。

## 技术栈

| 层 | 技术 |
|---|---|
| 后端 | Java 21、Spring Boot 4.1、Spring AI 2.0、Spring Security、JPA |
| 数据库 | PostgreSQL 17 + pgvector |
| 缓存 / 异步 | Redis / Redisson / Redis Stream |
| 存储 | MinIO / S3 兼容对象存储 |
| 前端 | React 18、TypeScript、Vite、TailwindCSS 4、lucide-react |
| 测试 | JUnit 5 / Mockito / AssertJ、pytest + requests、Playwright |
| 部署 | Docker Compose、Nginx |

## 快速开始

### 1. 环境要求

- JDK 21
- Node.js 20+、pnpm 10+
- PostgreSQL 17（需 pgvector）
- Redis 7（或 Memurai）
- MinIO（或 RustFS 等 S3 兼容存储）

### 2. 配置环境变量

```bash
cp .env.example .env
```

至少填写：

- `AI_BAILIAN_API_KEY`：语音面试 ASR/TTS 必需
- `POSTGRES_*`、`REDIS_*`、`APP_STORAGE_*`：本地依赖连接信息
- `APP_AI_CONFIG_ENCRYPTION_KEY`：Provider API Key 加密密钥

`.env` 已被 `.gitignore` 忽略，不要提交到仓库。

### 3. 启动依赖

使用 Docker 只启动依赖服务：

```bash
docker compose up -d postgres redis minio createbuckets
```

也可以使用本机 PostgreSQL / Redis / MinIO，按 `.env` 修改连接配置。

### 4. 启动后端

```bash
./gradlew :app:bootRun
```

默认地址：`http://localhost:8080`

### 5. 启动前端

```bash
cd frontend
pnpm install
pnpm dev
```

默认地址：`http://localhost:5173`

### 6. 演示账号

首次使用请在登录页注册新账号。语音面试需要先在「设置 → 模型服务」配置可用的聊天模型，并确保 `.env` 中语音 Key 可用。

### 7. 可选：本地 Whisper 转写

录音复盘默认使用 Mock 转写，不依赖外部服务。需要真实转写时：

```bash
cd asr-service
python -m venv .venv
source .venv/Scripts/activate
pip install -r requirements.txt
python app.py
```

然后在 `.env` 中设置：

```bash
APP_TRANSCRIPTION_PROVIDER=whisper
APP_TRANSCRIPTION_WHISPER_URL=http://localhost:8090
```

并重启后端。详见 [asr-service/README.md](asr-service/README.md)。

## 测试

```bash
# 后端单元 / 集成测试
./gradlew :app:test --no-daemon

# 前端类型检查与生产构建
cd frontend && pnpm build

# API 自动化测试（需要后端已启动）
cd agent-tests && pytest -m "not slow"

# 需要 Redis + MinIO 的慢用例（语音监考、录音导入）
cd agent-tests && pytest -m slow

# 只读接口性能冒烟（需要 Locust）
locust -f agent-tests/perf/locustfile.py \
  --headless -u 10 -r 2 -t 30s --host http://localhost:8080

# 页面级浏览器冒烟（需要前后端已启动）
python agent-tests/e2e/ui_smoke.py

# 后端 Gradle 依赖漏洞扫描
python agent-tests/security/osv_scan.py
```

API 测试覆盖：

- 健康检查、OpenAPI、`X-Request-Id`
- 注册 / 登录 / JWT / 未授权访问
- 安全边界：受保护路由、JWT 篡改、跨用户日程 IDOR
- 简历、技能、日程列表与 JD/简历关联
- 语音监考、录音导入、错题清单（`-m slow`）

更多说明见 [agent-tests/README.md](agent-tests/README.md)。

## 我的二次开发内容

完整的"原项目能力 vs 我的增量"对照见 [MY_CHANGES.md](MY_CHANGES.md)。核心增量：

- JWT 认证与多用户数据隔离
- 语音优先的产品裁剪（移除文字面试、知识库/问答）
- 面试记录与复盘链路
- 摄像头监考、行为分与知情同意
- 外部录音导入与 Whisper 转写
- 日程 JD/简历关联与一键模拟、错题清单
- 暖黄绿视觉体系
- Mock LLM 与 API 自动化测试
- 生产 profile、异步任务可靠性、统一异常处理

## 目录结构

```text
app/                         Spring Boot 后端
  src/main/java/interview/guide/
    common/                  通用能力：AI、认证、异常、限流、异步
    infrastructure/          文件、导出、Redis、MapStruct 映射
    modules/                 业务模块：auth、resume、interview、voiceinterview、interviewschedule、llmprovider
  src/main/resources/
    prompts/                 Prompt 模板
    skills/                  面试方向定义
frontend/                    React 前端
agent-tests/                 pytest API 测试 + Mock LLM
asr-service/                 可选本地 Whisper 转写服务
docker/                      数据库初始化脚本
```

## 路线图

- [x] 语音优先导航与配置入口
- [x] 暖黄绿主题基础
- [x] 语音面试摄像头抓拍与离屏检测
- [x] 行为分（专注度）并入综合评分
- [x] 外部录音导入与转写（Mock / Whisper Provider）
- [x] 面试日程关联 JD / 简历、一键模拟
- [x] 错题清单（按错误次数 / 日期排序）
- [x] CI 与安全基础测试（受保护路由、JWT 篡改、IDOR）
- [x] 只读接口性能冒烟（Locust）
- [x] 前端生产依赖漏洞清零（`pnpm audit`）
- [x] 页面级浏览器冒烟（Playwright）
- [x] 前后端依赖漏洞扫描（OSV / pnpm audit）
- [ ] 语音/摄像头全链路 E2E

## 文档

- [测试策略](docs/test-strategy.md)
- [上线检查清单](docs/deployment-checklist.md)
- [二次开发说明](MY_CHANGES.md)

## 隐私与合规

语音面试与摄像头抓拍涉及个人信息。当前已实现基础版：

- 开始抓拍前知情同意，记录同意类型、版本与时间
- 只做"人脸是否存在"检测，不做人脸识别或身份识别
- 抓拍仅本人可访问，支持随面试会话删除
- 默认保留 7 天，可通过 `APP_PROCTORING_RETENTION_DAYS` 调整
- 视频不离开浏览器，仅上传截帧；日志不打印图像内容

待完善：MinIO 服务端加密 / 应用层加密、更细粒度的用户删除入口、录音导入的隐私流程。

## 许可证

本项目基于 [Snailclimb/interview-guide](https://github.com/Snailclimb/interview-guide) 二次开发，遵循 **AGPL-3.0**。详见 [LICENSE](LICENSE)。

使用、修改和分发时请保留原项目版权声明、LICENSE 和二次开发说明。
