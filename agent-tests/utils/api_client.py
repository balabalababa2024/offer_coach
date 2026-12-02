"""简单的 API 客户端封装。

被测后端的约定是：HTTP 状态码统一 200，业务结果放在 {"code", "message", "data"} 里。
所以这里只负责发请求，业务断言交给测试用例。
"""

import requests


class ApiClient:
    def __init__(self, base_url: str, timeout: int = 180):
        self.base_url = base_url.rstrip("/")
        self.timeout = timeout

    def _headers(self, token: str | None) -> dict:
        headers = {"Content-Type": "application/json"}
        if token:
            headers["Authorization"] = f"Bearer {token}"
        return headers

    def request(self, method: str, path: str, token: str | None = None, **kwargs) -> requests.Response:
        headers: dict = {}
        if token:
            headers["Authorization"] = f"Bearer {token}"
        # multipart 请求交给 requests 自动生成 boundary，不能强塞 application/json
        if "files" not in kwargs and "data" not in kwargs:
            headers["Content-Type"] = "application/json"
        headers.update(kwargs.pop("headers", {}))
        return requests.request(
            method,
            f"{self.base_url}{path}",
            headers=headers,
            timeout=self.timeout,
            **kwargs,
        )

    def get(self, path: str, token: str | None = None, **kwargs) -> requests.Response:
        return self.request("GET", path, token=token, **kwargs)

    def post(self, path: str, token: str | None = None, json=None, **kwargs) -> requests.Response:
        return self.request("POST", path, token=token, json=json, **kwargs)

    def put(self, path: str, token: str | None = None, json=None, **kwargs) -> requests.Response:
        return self.request("PUT", path, token=token, json=json, **kwargs)

    def delete(self, path: str, token: str | None = None, **kwargs) -> requests.Response:
        return self.request("DELETE", path, token=token, **kwargs)


def unwrap(response: requests.Response) -> dict:
    """校验 HTTP 200，并返回后端统一的 Result 结构。"""
    assert response.status_code == 200, (
        f"HTTP {response.status_code}: {response.text[:300]}"
    )
    body = response.json()
    assert "code" in body, f"响应不是 Result 结构: {body}"
    return body
