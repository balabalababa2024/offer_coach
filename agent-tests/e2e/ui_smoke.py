"""页面级浏览器冒烟。

只验证登录后各保留页面能正常渲染，不做语音/摄像头全链路。

用法：
    pip install -r agent-tests/e2e/requirements.txt
    python -m playwright install chromium
    python agent-tests/e2e/ui_smoke.py
"""

import os
import sys

from playwright.sync_api import expect, sync_playwright

BASE_URL = os.getenv("FRONTEND_URL", "http://localhost:5173")
USERNAME = os.getenv("TEST_USERNAME", "agent_tests_user")
PASSWORD = os.getenv("TEST_PASSWORD", "AgentTest123")

# path -> 页面内必须出现的关键字
PAGES = {
    "/history": ["简历管理"],
    "/resume-rewrite": ["简历改稿工坊"],
    "/voice-interview": ["开始一场语音面试"],
    "/interviews": ["面试记录"],
    "/wrong-questions": ["错题清单"],
    "/audio-import": ["录音复盘"],
    "/interview-schedule": ["日视图", "添加面试"],
    "/settings": ["系统设置"],
}


def run() -> int:
    page_errors: list[str] = []
    failures: list[str] = []

    with sync_playwright() as playwright:
        browser = playwright.chromium.launch()
        page = browser.new_context().new_page()
        page.on("pageerror", lambda error: page_errors.append(str(error)))

        page.goto(f"{BASE_URL}/login", wait_until="networkidle")
        page.fill('input[autocomplete="username"]', USERNAME)
        page.fill('input[autocomplete="current-password"]', PASSWORD)
        page.click('button[type="submit"]')
        page.wait_for_url("**/history", timeout=20000)
        print(f"PASS /login -> {page.url}")

        main = page.locator("main").first
        for path, keywords in PAGES.items():
            try:
                page.goto(f"{BASE_URL}{path}", wait_until="networkidle")
                for keyword in keywords:
                    expect(main).to_contain_text(keyword, timeout=10000)
                print(f"PASS {path}")
            except Exception as error:  # noqa: BLE001 - 汇总所有页面失败再统一退出
                failures.append(f"{path}: {error}")
                print(f"FAIL {path}: {error}")

        browser.close()

    if page_errors:
        for error in page_errors:
            print(f"PAGE ERROR: {error}", file=sys.stderr)
        failures.append(f"{len(page_errors)} 个未捕获页面异常")

    print(f"\n{len(PAGES) - len(failures)}/{len(PAGES)} 页面通过")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(run())
