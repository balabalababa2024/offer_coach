"""pytest 公共 fixture。

默认连接 http://localhost:8080，可通过环境变量 BASE_URL 覆盖。
"""

import os
import socket

import pytest

from utils.api_client import ApiClient, unwrap

BASE_URL = os.getenv("BASE_URL", "http://localhost:8080")
TEST_USERNAME = os.getenv("TEST_USERNAME", "agent_tests_user")
TEST_PASSWORD = os.getenv("TEST_PASSWORD", "AgentTest123")
REDIS_HOST = os.getenv("REDIS_HOST", "localhost")
REDIS_PORT = int(os.getenv("REDIS_PORT", "6379"))
MINIO_HOST = os.getenv("MINIO_HOST", "localhost")
MINIO_PORT = int(os.getenv("MINIO_PORT", "9000"))


@pytest.fixture(scope="session")
def requires_redis():
    """依赖 Redis 的用例前置检查，未启动时跳过而不是报红。"""
    try:
        with socket.create_connection((REDIS_HOST, REDIS_PORT), timeout=2):
            return
    except OSError:
        pytest.skip(f"Redis {REDIS_HOST}:{REDIS_PORT} 未启动，跳过依赖 Redis 的用例")


@pytest.fixture(scope="session")
def requires_minio():
    """依赖对象存储的用例前置检查，未启动时跳过。"""
    try:
        with socket.create_connection((MINIO_HOST, MINIO_PORT), timeout=2):
            return
    except OSError:
        pytest.skip(f"MinIO {MINIO_HOST}:{MINIO_PORT} 未启动，跳过依赖对象存储的用例")


@pytest.fixture(scope="session")
def api() -> ApiClient:
    return ApiClient(BASE_URL)


@pytest.fixture(scope="session")
def auth(api: ApiClient) -> str:
    """保证有一个可用账号，返回 access token。

    第一次运行时自动注册；之后再次运行直接登录，避免重复造账号。
    """
    register_payload = {
        "email": f"{TEST_USERNAME}@example.com",
        "username": TEST_USERNAME,
        "password": TEST_PASSWORD,
        "displayName": "Agent Tests User",
    }
    body = unwrap(api.post("/api/auth/register", json=register_payload))

    if body["code"] == 200:
        return body["data"]["accessToken"]

    login_body = unwrap(
        api.post(
            "/api/auth/login",
            json={"identifier": TEST_USERNAME, "password": TEST_PASSWORD},
        )
    )
    assert login_body["code"] == 200, f"测试账号登录失败: {login_body['message']}"
    return login_body["data"]["accessToken"]
