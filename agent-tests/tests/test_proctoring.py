"""语音面试摄像头监考接口（需要 Redis + MinIO）。

覆盖：创建语音会话、上报告知事件与抓拍、查询事件、知情同意、删除会话清理。
"""

import pytest

from utils.api_client import unwrap

pytestmark = pytest.mark.slow


def test_proctoring_event_flow(api, auth, requires_redis, requires_minio):
    create_body = unwrap(
        api.post(
            "/api/voice-interview/sessions",
            token=auth,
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
    assert create_body["code"] == 200, create_body["message"]
    session_id = create_body["data"]["sessionId"]

    try:
        event_body = unwrap(
            api.post(
                f"/api/voice-interview/sessions/{session_id}/proctor-events",
                token=auth,
                files={"snapshot": ("snapshot.jpg", b"fake-jpeg-bytes", "image/jpeg")},
                data={
                    "eventType": "NO_FACE",
                    "durationMs": "3500",
                    "confidence": "0.9",
                },
            )
        )
        assert event_body["code"] == 200
        assert event_body["data"]["eventType"] == "NO_FACE"
        assert event_body["data"]["snapshotAvailable"] is True

        list_body = unwrap(
            api.get(
                f"/api/voice-interview/sessions/{session_id}/proctor-events",
                token=auth,
            )
        )
        assert list_body["code"] == 200
        assert len(list_body["data"]) == 1

        consent_body = unwrap(
            api.post(
                "/api/voice-interview/consent",
                token=auth,
                json={"type": "CAMERA", "version": "test"},
            )
        )
        assert consent_body["code"] == 200

        latest_consent = unwrap(
            api.get("/api/voice-interview/consent?type=CAMERA", token=auth)
        )
        assert latest_consent["code"] == 200
        assert latest_consent["data"]["type"] == "CAMERA"
    finally:
        api.delete(
            f"/api/voice-interview/sessions/{session_id}",
            token=auth,
        )
