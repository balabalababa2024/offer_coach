# 二次开发说明

本项目基于 [Snailclimb/interview-guide](https://github.com/Snailclimb/interview-guide)（AGPL-3.0）二次开发。
原项目的架构、教程和基础业务能力归原作者所有；本文档只记录**我在原项目之上新增/改造的内容**。

- 基线：原项目本地 commit `8c80a19`
- 许可证：AGPL-3.0，详见 [LICENSE](LICENSE)

## 原项目已有能力（非本人实现）

- 简历上传、解析、AI 分析与 PDF 导出
- 文字面试：Skill 驱动出题、追问、异步评估（已在二次开发中移除）
- 语音面试：Qwen ASR/TTS 实时对话
- 知识库与 RAG 问答、pgvector 向量检索（已在二次开发中移除）
- 多 LLM Provider 管理与默认模型切换
- 面试日程、限流、Redis Stream 异步任务、Docker 部署

## 我的增量

### 1. 认证与多用户数据隔离

- 新增 `common/auth`：JWT 签发/校验、`SecurityConfig`、`UserPrincipal`、`Role`、`SecurityUtils`；
- 新增 `modules/auth`：注册、登录、refresh token、`/me`，BCrypt 密码；
- 前端新增登录/注册页、`AuthContext`、`ProtectedRoute`，Axios 注入 Bearer 并处理 401；
- Controller / Service / Repository 引入 `userId`，实现简历、语音面试、日程、录音导入、错题清单的数据隔离。

### 2. 评估链路增强

- `TokenBudgetCalculator`：字符类型加权的 Token 预算估算；
- `CoVeVerificationService`：评估结果 LLM 自校验；
- behavioral / HR Skill 与对应 Prompt 模板；
- `UnifiedEvaluationService` 评估链路增强。

### 3. 简历改稿

- `ResumeRewriteService` / `ResumeRewriteProperties`、改写 API、`ResumeRewritePage`；
- 支持 STAR、量化成果、JD 适配、ATS 优化、综合等模式。

### 4. 异步任务可靠性

- Redis Stream pending 消息恢复；
- `EvaluateStreamProducer/Consumer` 改造，补充评估状态、错误信息与重试计数。

### 5. 工程化

- `application-prod.yml`：生产 profile、actuator 收敛、日志级别；
- Dockerfile / docker-compose / nginx 配置调整；
- `.env.example` 扩展、统一 `ErrorCode` 与 `GlobalExceptionHandler`；
- 前端请求层统一 token 注入与业务错误处理。

### 6. 测试与质量

- `agent-tests/`：pytest + requests 的 API 自动化测试，覆盖冒烟、认证、安全边界、基础业务、日程、语音监考、录音导入、错题清单；
- Mock LLM：OpenAI 兼容的本地 mock 服务，用于无 Key 演示和确定性测试；
- GitHub Actions：后端单测 + 前端构建；
- 全局 `ErrorBoundary`，避免渲染异常导致整页白屏。

### 7. 摄像头监考与行为分

- 前端 `ProctoringCamera`：MediaPipe FaceLandmarker 本机人脸检测，视频不上传；
- 连续 3 秒无人脸：警告、抓拍、上报 `NO_FACE` 事件；
- 每 10 秒定时抓拍 `PERIODIC`，不扣分；
- 后端 `voice_proctor_events` + MinIO 抓拍存储 + `user_consents` 知情同意；
- 行为分规则：100 分起，每次离开画面 -5、封顶 -20，遮挡镜头 -10；
- 综合分：技术分 90% + 行为分 10%，无监考数据时等于技术分；
- 抓拍默认保留 7 天，定时清理，随面试会话删除。

### 8. 外部录音导入

- `audio_imports` 表 + MinIO 音频存储 + Redis Stream 异步转写；
- 转写 Provider 可切换：默认 `mock`，配置 `whisper` 时调用 `asr-service/` 本地 Whisper；
- 前端录音复盘页：上传、状态轮询、转写查看 / 复制 / 删除；
- 用户隔离、音频格式与 50MB 大小校验。

### 9. 日程增强与错题清单

- 日程新增 `jdText`、`resumeId` 字段，表单可关联目标岗位 JD 与简历；
- 日程列表支持一键发起针对性语音模拟面试，自动带入简历与 JD；
- 错题清单自动聚合语音评估中评分 < 60 的题目；
- 支持在评估详情手动标记错题，按错误次数或最近日期排序；
- 新增 `wrong_question_marks` 表，按用户隔离。

### 10. 安全与工程化加固

- 日程数据增加 `userId` 隔离，修复跨用户读取/删除风险；
- 新增安全测试：受保护路由表、JWT 篡改、日程 IDOR；
- 新增 `TraceIdFilter`，日志统一输出 `traceId`，响应回传 `X-Request-Id`；
- 新增 GitHub Actions：后端单测 + 前端构建；
- 新增测试策略、上线检查清单文档；
- 语音 WebSocket 握手增加 JWT 校验和会话归属校验，阻止未登录或跨用户连接；
- 前端依赖升级并清零 `pnpm audit` 漏洞；后端引入 OSV 依赖扫描，升级 Spring Framework、Tomcat、Netty、Jackson、PostgreSQL、Tika、BouncyCastle 等补丁版本后清零。

### 11. 产品裁剪（语音优先）

- 移除文字面试的前端路由、页面、入口和后端接口；
- 移除知识库/问答的前端入口和后端模块；
- 设置页移除向量 Provider / Embedding 配置，只保留聊天模型与语音服务；
- 面试记录改为语音记录 + 复盘入口；
- 简历详情移除文字面试列表，面试次数改为统计语音面试。

## 实验性 / 未启用

以下能力依赖外部密钥或尚未完成端到端验证，默认不作为演示主线：

- 语音面试：依赖 Qwen ASR/TTS Key；
- CoVe 自校验：缺少系统性评测数据，暂不作为效果承诺。

## 运行

见 [README.md](README.md) 的「快速开始」。Mock LLM 与 API 测试的使用方式见 [agent-tests/README.md](agent-tests/README.md)。
