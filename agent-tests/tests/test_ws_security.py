"""WebSocket 鉴权：握手必须带 token，且只能连接自己的面试会话。"""

import os
import uuid
from urllib.parse import quote

import pytest
from websockets.exceptions import ConnectionClosed, InvalidStatus
from websockets.sync.client import connect

from utils.api_client import unwrap

pytestmark = pytest.mark.slow

WS_BASE = os.getenv("WS_BASE_URL", "ws://localhost:8080")


def _create_session(api, token):
    body = unwrap(
        api.post(
            "/api/voice-interview/sessions",
            token=token,
            json={
                "skillId": "java-backend",
                "difficulty": "mid",
                "techEnabled": True,
                "projectEnabled": True,
                "hrEnabled": True,
                "plannedDuration": 15,
            },
        )
    )
    assert body["code"] == 200, body["message"]
    return body["data"]["sessionId"]


def _register_other_user(api):
    suffix = uuid.uuid4().hex[:8]
    body = unwrap(
        api.post(
            "/api/auth/register",
            json={
                "email": f"ws_{suffix}@example.com",
                "username": f"ws_{suffix}",
                "password": "WsTest123",
                "displayName": "WS User",
            },
        )
    )
    assert body["code"] == 200
    return body["data"]["accessToken"]


def test_websocket_handshake_requires_token(api, auth):
    session_id = _create_session(api, auth)
    try:
        with pytest.raises(InvalidStatus) as error:
            with connect(
                f"{WS_BASE}/ws/voice-interview/{session_id}",
                open_timeout=10,
            ):
                pass
        assert error.value.response.status_code == 401
    finally:
        api.delete(f"/api/voice-interview/sessions/{session_id}", token=auth)


def test_websocket_rejects_other_users_session(api, auth):
    session_id = _create_session(api, auth)
    other_token = _register_other_user(api)
    try:
        with connect(
            f"{WS_BASE}/ws/voice-interview/{session_id}?token={quote(other_token)}",
            open_timeout=10,
        ) as websocket:
            with pytest.raises(ConnectionClosed) as error:
                websocket.recv(timeout=10)
            assert error.value.rcvd.code == 1008
    finally:
        api.delete(f"/api/voice-interview/sessions/{session_id}", token=auth)
