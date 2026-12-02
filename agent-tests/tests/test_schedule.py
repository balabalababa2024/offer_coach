"""面试日程：JD / 简历关联字段。"""

from utils.api_client import unwrap


def test_schedule_keeps_jd_and_resume(api, auth):
    payload = {
        "companyName": "测试公司",
        "position": "Java 后端",
        "interviewTime": "2026-12-10T10:00:00",
        "interviewType": "VIDEO",
        "roundNumber": 1,
        "jdText": "负责 Java 后端服务开发，熟悉 Spring Boot、MySQL、Redis。",
        "resumeId": None,
    }
    create_body = unwrap(api.post("/api/interview-schedule", token=auth, json=payload))
    assert create_body["code"] == 200, create_body["message"]
    schedule_id = create_body["data"]["id"]

    try:
        assert create_body["data"]["jdText"] == payload["jdText"]
        assert create_body["data"]["resumeId"] is None

        detail = unwrap(api.get(f"/api/interview-schedule/{schedule_id}", token=auth))
        assert detail["data"]["jdText"] == payload["jdText"]
    finally:
        api.delete(f"/api/interview-schedule/{schedule_id}", token=auth)
