"""外部录音导入与转写（需要 Redis + MinIO；默认 Mock 转写）。"""

import time

import pytest

from utils.api_client import unwrap

pytestmark = pytest.mark.slow


def test_audio_import_transcription_flow(api, auth, requires_redis, requires_minio):
    upload_body = unwrap(
        api.post(
            "/api/voice-interview/imports",
            token=auth,
            files={"file": ("interview.mp3", b"fake-audio-bytes", "audio/mpeg")},
        )
    )
    assert upload_body["code"] == 200, upload_body["message"]
    import_id = upload_body["data"]["id"]

    try:
        detail = upload_body["data"]
        for _ in range(20):
            if detail["status"] == "COMPLETED":
                break
            time.sleep(1)
            detail = unwrap(
                api.get(f"/api/voice-interview/imports/{import_id}", token=auth)
            )["data"]

        assert detail["status"] == "COMPLETED", detail.get("error")
        assert detail["transcript"]

        list_body = unwrap(api.get("/api/voice-interview/imports", token=auth))
        assert list_body["code"] == 200
        assert any(item["id"] == import_id for item in list_body["data"])
    finally:
        api.delete(f"/api/voice-interview/imports/{import_id}", token=auth)
