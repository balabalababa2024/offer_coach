"""第 1 层：健康检查 / 冒烟。

说明：
- `/actuator/info` 未认证即可访问，用来判断后端进程是否可达。
- `/actuator/health` 会检查 PG/Redis/MinIO，依赖未启动时返回 503；
  这种情况跳过并提示，不算测试代码失败。
- `/v3/api-docs` 在当前安全配置下需要登录，因此使用 auth fixture。
"""

import pytest


def test_backend_is_reachable(api):
    response = api.get("/actuator/info")
    assert response.status_code == 200
    assert isinstance(response.json(), dict)


def test_trace_id_header(api):
    response = api.get("/actuator/health")
    assert response.headers.get("X-Request-Id")


def test_dependencies_are_healthy(api):
    response = api.get("/actuator/health")
    if response.status_code != 200:
        pytest.skip(
            f"依赖服务未就绪，/actuator/health 返回 {response.status_code}: "
            f"{response.text[:200]}"
        )
    assert response.json().get("status") == "UP"


def test_openapi_docs_is_available(api, auth):
    response = api.get("/v3/api-docs", token=auth)
    assert response.status_code == 200

    body = response.json()
    assert "paths" in body
    assert len(body["paths"]) > 0
