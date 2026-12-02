"""第 2 层：认证与权限边界。

覆盖：注册、重复注册、错误密码、正确登录、带 token 访问 /me、无 token 访问受保护接口。
"""

import uuid

from utils.api_client import unwrap


def test_register_login_and_current_user(api):
    suffix = uuid.uuid4().hex[:8]
    username = f"pytest_{suffix}"
    email = f"{username}@example.com"
    password = "Pytest123"

    payload = {
        "email": email,
        "username": username,
        "password": password,
        "displayName": "Pytest User",
    }

    # 1. 注册成功，拿到 token
    register_body = unwrap(api.post("/api/auth/register", json=payload))
    assert register_body["code"] == 200, register_body["message"]
    token = register_body["data"]["accessToken"]
    assert token

    # 2. 带 token 获取当前用户
    me_body = unwrap(api.get("/api/auth/me", token=token))
    assert me_body["code"] == 200
    assert me_body["data"]["username"] == username
    assert me_body["data"]["email"] == email

    # 3. 同一账号重复注册应被拒绝
    duplicate_body = unwrap(api.post("/api/auth/register", json=payload))
    assert duplicate_body["code"] == 12002

    # 4. 错误密码登录失败
    wrong_password_body = unwrap(
        api.post(
            "/api/auth/login",
            json={"identifier": username, "password": "WrongPass123"},
        )
    )
    assert wrong_password_body["code"] == 12003

    # 5. 正确密码再次登录成功
    login_body = unwrap(
        api.post(
            "/api/auth/login",
            json={"identifier": username, "password": password},
        )
    )
    assert login_body["code"] == 200
    assert login_body["data"]["accessToken"]


def test_protected_endpoint_without_token_returns_401(api):
    body = unwrap(api.get("/api/resumes"))
    assert body["code"] == 401
    assert body["success"] is False
