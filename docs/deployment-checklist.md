# 上线检查清单

## 配置与密钥

- [ ] `.env` 未提交，`.env.example` 只含占位符
- [ ] `APP_AI_CONFIG_ENCRYPTION_KEY` 使用随机长字符串并妥善保管
- [ ] `APP_AUTH_JWT_PRIVATE_KEY` / `APP_AUTH_JWT_PUBLIC_KEY` 持久化注入，不依赖启动时临时生成
- [ ] `AI_BAILIAN_API_KEY` 已配置（语音 ASR/TTS）
- [ ] LLM Provider Key 在设置页配置，数据库中为密文
- [ ] 数据库、Redis、MinIO 密码不使用默认值
- [ ] `CORS_ALLOWED_ORIGINS` 只包含正式域名

## 依赖与数据

- [ ] PostgreSQL 已启用 pgvector，向量维度 1024
- [ ] Redis Stream 消费组可创建，消费者启动日志正常
- [ ] MinIO/S3 Bucket 存在，访问策略正确
- [ ] 生产环境 `ddl-auto=validate`，不依赖自动建表
- [ ] 已建立数据库备份与恢复演练
- [ ] 旧库升级已执行 `docker/postgres/migrations/*.sql`（含抓拍 PERIODIC 事件约束）
- [ ] 抓拍/录音保留期符合隐私政策（默认 7 天）

## 语音与摄像头

- [ ] 生产环境启用 HTTPS（`getUserMedia` 要求安全上下文）
- [ ] 摄像头知情同意文案已上线，`user_consents` 可记录
- [ ] 抓拍对象仅本人可访问，删除会话时联动删除
- [ ] 语音 WebSocket 代理/超时配置正确
- [ ] WebSocket 握手携带 JWT 且校验会话归属；生产启用 HTTPS，反向代理避免记录完整 URL（token 在 query 参数）
- [ ] ASR/TTS 连通性在部署环境验证

## 发布前验证

- [ ] `./gradlew :app:test --no-daemon` 通过
- [ ] `cd frontend && pnpm build` 通过
- [ ] `cd agent-tests && pytest -m "not slow"` 通过
- [ ] 关键慢用例在预发环境通过（监考、录音、错题）
- [ ] 只读接口 Locust 冒烟错误率 < 1%（可选）
- [ ] 页面冒烟通过：`python agent-tests/e2e/ui_smoke.py`
- [ ] 前端生产依赖审计通过：`cd frontend && pnpm audit --prod --registry=https://registry.npmjs.org`
- [ ] 后端依赖扫描通过：`python agent-tests/security/osv_scan.py`
- [ ] 登录、语音面试、录音复盘、日程、错题清单手工冒烟
- [ ] `/actuator/health` 返回 UP
- [ ] 日志包含 `traceId`，无敏感信息
- [ ] AGPL-3.0 LICENSE 和二次开发说明保留

## 回滚

- [ ] 保留上一版本镜像 / jar
- [ ] 数据库变更可回滚或向前兼容
- [ ] 回滚后验证登录与核心面试链路
