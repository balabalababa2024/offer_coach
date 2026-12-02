"""安全基础：未授权路由、JWT 篡改、跨用户越权（IDOR）。"""

import uuid

import pytest

from utils.api_client import unwrap

PROTECTED_ENDPOINTS = [
    "/api/resumes",
    "/api/interview/skills",
    "/api/voice-interview/sessions",
    "/api/voice-interview/imports",
    "/api/voice-interview/wrong-questions",
    "/api/interview-schedule",
    "/api/llm-provider/list",
]


@pytest.mark.parametrize("path", PROTECTED_ENDPOINTS)
def test_protected_endpoints_require_token(api, path):
    body = unwrap(api.get(path))
    assert body["code"] == 401, f"{path} 未拦截未登录请求"


def test_tampered_token_is_rejected(api, auth):
    token = auth[:-2] + ("aa" if not auth.endswith("aa") else "bb")
    body = unwrap(api.get("/api/resumes", token=token))
    assert body["code"] == 401


def test_schedule_idor_is_blocked(api, auth):
    create_body = unwrap(
        api.post(
            "/api/interview-schedule",
            token=auth,
            json={
                "companyName": "IDOR 测试公司",
                "position": "Java 后端",
                "interviewTime": "2026-12-20T10:00:00",
                "interviewType": "VIDEO",
                "roundNumber": 1,
                "jdText": "用于验证跨用户访问",
            },
        )
    )
    assert create_body["code"] == 200, create_body["message"]
    schedule_id = create_body["data"]["id"]

    suffix = uuid.uuid4().hex[:8]
    other = unwrap(
        api.post(
            "/api/auth/register",
            json={
                "email": f"idor_{suffix}@example.com",
                "username": f"idor_{suffix}",
                "password": "IdorTest123",
                "displayName": "IDOR User",
            },
        )
    )
    assert other["code"] == 200
    other_token = other["data"]["accessToken"]

    try:
        # 其他用户读取 / 删除都应表现为资源不存在
        read_body = unwrap(
            api.get(f"/api/interview-schedule/{schedule_id}", token=other_token)
        )
        assert read_body["code"] == 9001

        delete_body = unwrap(
            api.delete(f"/api/interview-schedule/{schedule_id}", token=other_token)
        )
        assert delete_body["code"] == 9001

        # 原用户仍然可以正常读取
        owner_body = unwrap(
            api.get(f"/api/interview-schedule/{schedule_id}", token=auth)
        )
        assert owner_body["code"] == 200
    finally:
        api.delete(f"/api/interview-schedule/{schedule_id}", token=auth)
