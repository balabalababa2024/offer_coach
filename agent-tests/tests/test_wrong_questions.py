"""错题清单：手动标记、按次数/日期排序、取消标记（需要 Redis）。"""

import pytest

from utils.api_client import unwrap

pytestmark = pytest.mark.slow


def test_manual_wrong_question_flow(api, auth, requires_redis):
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
        mark_body = unwrap(
            api.post(
                "/api/voice-interview/wrong-questions",
                token=auth,
                json={
                    "sessionId": session_id,
                    "questionIndex": 0,
                    "question": "请说明 ThreadLocal 的内存泄漏场景。",
                    "category": "Java",
                },
            )
        )
        assert mark_body["code"] == 200

        by_count = unwrap(
            api.get("/api/voice-interview/wrong-questions?sort=count", token=auth)
        )
        assert by_count["code"] == 200
        assert any(
            item["question"] == "请说明 ThreadLocal 的内存泄漏场景。"
            and item["manual"] is True
            for item in by_count["data"]
        )

        by_date = unwrap(
            api.get("/api/voice-interview/wrong-questions?sort=date", token=auth)
        )
        assert by_date["code"] == 200

        unmark = unwrap(
            api.delete(
                f"/api/voice-interview/wrong-questions/{session_id}/0",
                token=auth,
            )
        )
        assert unmark["code"] == 200
    finally:
        api.delete(f"/api/voice-interview/sessions/{session_id}", token=auth)
