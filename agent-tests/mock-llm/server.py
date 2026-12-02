#!/usr/bin/env python3
"""OpenAI 兼容的 Mock LLM 服务。

用途：
- 无 API Key 时演示文字面试；
- pytest / CI 确定性执行；
- 不消耗真实 LLM 额度。

默认监听 1234，正好复用项目数据库里已有的 lmstudio provider
（base-url: http://localhost:1234）。

启动：
    python agent-tests/mock-llm/server.py
"""

import json
import os
import re
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

sys.stdout.reconfigure(encoding="utf-8", errors="replace")

PORT = int(os.getenv("MOCK_LLM_PORT", "1234"))
MODEL = os.getenv("MOCK_LLM_MODEL", "mock-model")


def _question_payload(user_text: str) -> str:
    match = re.search(
        r"共\s*(\d+)\s*个主问题|(\d+)\s*(?:questions|道题)",
        user_text,
        re.IGNORECASE,
    )
    count = 3
    if match:
        count = int(match.group(1) or match.group(2))
    count = max(1, min(count, 12))

    questions = []
    for index in range(count):
        questions.append(
            {
                "question": (
                    f"Mock 题目 {index + 1}：请结合你的项目经历，说明线程池、"
                    "缓存和并发控制的实际用法，以及线上出现问题时的排查思路。"
                ),
                "type": "JAVA",
                "category": "Java",
                "topicSummary": f"Mock知识点{index + 1}",
                "followUps": [
                    f"如果线上出现任务堆积，你会如何定位并处置？（Mock 追问 {index + 1}）"
                ],
            }
        )
    return json.dumps({"questions": questions}, ensure_ascii=False)


def _batch_report_payload(user_text: str) -> str:
    count = max(1, user_text.count("问题"))
    evaluations = [
        {
            "questionIndex": index,
            "score": 70,
            "feedback": "Mock 评估：回答覆盖了基本要点，底层原理和线上案例还可以继续补充。",
            "referenceAnswer": "Mock 参考答案：从原理、边界条件和线上排查三个层面回答。",
            "keyPoints": ["原理", "边界条件", "线上排查"],
        }
        for index in range(count)
    ]
    return json.dumps(
        {
            "overallScore": 70,
            "overallFeedback": "Mock 总评：整体基础扎实，建议补充底层原理和量化结果。",
            "strengths": ["表达清晰", "有项目经验"],
            "improvements": ["补充底层原理", "补充量化结果"],
            "questionEvaluations": evaluations,
        },
        ensure_ascii=False,
    )


def _summary_payload() -> str:
    return json.dumps(
        {
            "overallFeedback": "Mock 总结：整体表现稳定，建议继续打磨底层原理和项目细节。",
            "strengths": ["回答有条理", "能结合项目"],
            "improvements": ["补充底层原理", "准备量化数据"],
        },
        ensure_ascii=False,
    )


def decide_content(system_text: str, user_text: str) -> str:
    combined = f"{system_text}\n{user_text}"

    if "Reply with OK only" in user_text:
        return "OK"
    if "questionEvaluations" in combined:
        return _batch_report_payload(user_text)
    if "overallFeedback" in combined and "questions" not in combined:
        return _summary_payload()
    if (
        "questions 数组" in combined
        or "QuestionListDTO" in combined
        or '"questions"' in combined
        or "出题" in combined
        or "面试题" in combined
    ):
        return _question_payload(user_text)
    return "OK"


class MockHandler(BaseHTTPRequestHandler):
    server_version = "MockLLM/1.0"

    def log_message(self, fmt, *args):
        print(f"[mock-llm] {self.address_string()} {fmt % args}", flush=True)

    def _send_json(self, payload: dict, status: int = 200):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path in ("/health", "/v1/models"):
            self._send_json({"status": "ok", "object": "list", "data": [{"id": MODEL}]})
        else:
            self._send_json({"error": "not found"}, 404)

    def do_OPTIONS(self):
        self.send_response(204)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "*")
        self.send_header("Access-Control-Allow-Methods", "POST, GET, OPTIONS")
        self.end_headers()

    def do_POST(self):
        if not self.path.endswith("/chat/completions"):
            self._send_json({"error": "not found"}, 404)
            return

        length = int(self.headers.get("Content-Length", "0"))
        raw = self.rfile.read(length).decode("utf-8", errors="replace")
        try:
            request = json.loads(raw)
        except json.JSONDecodeError:
            self._send_json({"error": "invalid json"}, 400)
            return

        system_text = ""
        user_text = ""
        for message in request.get("messages", []):
            role = message.get("role", "")
            content = message.get("content", "")
            if isinstance(content, list):
                content = "".join(
                    part.get("text", "") for part in content if isinstance(part, dict)
                )
            if role == "system":
                system_text += str(content)
            elif role == "user":
                user_text += str(content)

        content = decide_content(system_text, user_text)
        print(
            f"[mock-llm] matched content len={len(content)} "
            f"stream={bool(request.get('stream'))}",
            flush=True,
        )

        if request.get("stream"):
            self.send_response(200)
            self.send_header("Content-Type", "text/event-stream; charset=utf-8")
            self.send_header("Cache-Control", "no-cache")
            self.end_headers()
            chunk = {
                "id": "chatcmpl-mock",
                "object": "chat.completion.chunk",
                "model": MODEL,
                "choices": [
                    {
                        "index": 0,
                        "delta": {"role": "assistant", "content": content},
                        "finish_reason": None,
                    }
                ],
            }
            done = {
                "id": "chatcmpl-mock",
                "object": "chat.completion.chunk",
                "model": MODEL,
                "choices": [{"index": 0, "delta": {}, "finish_reason": "stop"}],
            }
            self.wfile.write(f"data: {json.dumps(chunk, ensure_ascii=False)}\n\n".encode())
            self.wfile.write(f"data: {json.dumps(done, ensure_ascii=False)}\n\n".encode())
            self.wfile.write(b"data: [DONE]\n\n")
            self.wfile.flush()
            return

        self._send_json(
            {
                "id": "chatcmpl-mock",
                "object": "chat.completion",
                "model": MODEL,
                "choices": [
                    {
                        "index": 0,
                        "message": {"role": "assistant", "content": content},
                        "finish_reason": "stop",
                    }
                ],
                "usage": {"prompt_tokens": 10, "completion_tokens": 10, "total_tokens": 20},
            }
        )


def main():
    server = ThreadingHTTPServer(("127.0.0.1", PORT), MockHandler)
    print(f"[mock-llm] listening on http://127.0.0.1:{PORT}", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("[mock-llm] stopped", flush=True)


if __name__ == "__main__":
    main()
