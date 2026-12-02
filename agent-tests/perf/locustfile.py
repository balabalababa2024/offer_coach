"""只读接口性能冒烟。

覆盖登录后最常用的列表接口，不创建数据，适合在预发/本地做短时压测。

用法：
    pip install -r agent-tests/perf/requirements.txt
    locust -f agent-tests/perf/locustfile.py \
        --headless -u 10 -r 2 -t 30s --host http://localhost:8080
"""

import os

from locust import HttpUser, between, task


class ReadOnlyApiUser(HttpUser):
    host = os.getenv("BASE_URL", "http://localhost:8080")
    wait_time = between(1, 3)

    username = os.getenv("TEST_USERNAME", "agent_tests_user")
    password = os.getenv("TEST_PASSWORD", "AgentTest123")

    def on_start(self):
        response = self.client.post(
            "/api/auth/login",
            json={"identifier": self.username, "password": self.password},
            name="/api/auth/login",
        )
        body = response.json()
        if body.get("code") != 200:
            raise RuntimeError(f"登录失败: {body.get('message')}")
        self.client.headers.update(
            {"Authorization": f"Bearer {body['data']['accessToken']}"}
        )

    def _get(self, path, name):
        with self.client.get(path, name=name, catch_response=True) as response:
            if response.status_code != 200:
                response.failure(f"HTTP {response.status_code}")
                return
            body = response.json()
            if body.get("code") != 200:
                response.failure(f"业务错误 {body.get('code')}: {body.get('message')}")

    @task(5)
    def list_resumes(self):
        self._get("/api/resumes", "简历列表")

    @task(4)
    def list_sessions(self):
        self._get("/api/voice-interview/sessions", "语音面试列表")

    @task(3)
    def list_schedule(self):
        self._get("/api/interview-schedule", "面试日程列表")

    @task(2)
    def list_imports(self):
        self._get("/api/voice-interview/imports", "录音导入列表")

    @task(2)
    def list_wrong_questions(self):
        self._get(
            "/api/voice-interview/wrong-questions?sort=count",
            "错题清单",
        )

    @task(1)
    def list_skills(self):
        self._get("/api/interview/skills", "面试方向列表")

    @task(1)
    def list_providers(self):
        self._get("/api/llm-provider/list", "模型 Provider 列表")
