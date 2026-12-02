"""第 3 层：基础业务接口。

覆盖：简历列表、面试方向（Skill）列表、知识库列表、面试日程列表。
这些接口不依赖 LLM，适合作为每次提交后的快速回归。
"""

from utils.api_client import unwrap


def test_resume_list(api, auth):
    body = unwrap(api.get("/api/resumes", token=auth))
    assert body["code"] == 200
    assert isinstance(body["data"], list)


def test_skill_list(api, auth):
    body = unwrap(api.get("/api/interview/skills", token=auth))
    assert body["code"] == 200

    skills = body["data"]
    assert len(skills) >= 1
    assert {"id", "name", "categories"} <= set(skills[0].keys())


def test_interview_schedule_list(api, auth):
    body = unwrap(api.get("/api/interview-schedule", token=auth))
    assert body["code"] == 200
    assert isinstance(body["data"], list)
