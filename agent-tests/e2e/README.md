# 浏览器冒烟

用 Playwright 打开真实前端，验证登录和保留页面能否正常渲染。

## 前置条件

- 后端已启动：`http://localhost:8080`
- 前端已启动：`http://localhost:5173`
- 测试账号已存在（默认 `agent_tests_user` / `AgentTest123`）

## 安装

```bash
pip install -r agent-tests/e2e/requirements.txt
python -m playwright install chromium
```

## 运行

```bash
python agent-tests/e2e/ui_smoke.py
```

自定义地址或账号：

```bash
FRONTEND_URL=http://localhost:5173 \
TEST_USERNAME=agent_tests_user \
TEST_PASSWORD=AgentTest123 \
python agent-tests/e2e/ui_smoke.py
```

## 覆盖页面

| 路径 | 断言 |
|---|---|
| `/login` | 登录成功并跳转 `/history` |
| `/history` | 简历管理 |
| `/resume-rewrite` | 简历改稿工坊 |
| `/voice-interview` | 未配置时的开始页 |
| `/interviews` | 面试记录 |
| `/wrong-questions` | 错题清单 |
| `/audio-import` | 录音复盘 |
| `/interview-schedule` | 日历视图与添加面试 |
| `/settings` | 系统设置 |

## 不覆盖

- 真实麦克风 / 摄像头权限
- MediaPipe 人脸检测与离屏抓拍（需要假摄像头，见手工 E2E）
- 语音面试实时对话、录音转写
- 评估生成与错题自动聚合
