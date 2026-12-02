"""扫描 Gradle 运行时依赖的已知漏洞（OSV API）。

用法：
    python agent-tests/security/osv_scan.py
    python agent-tests/security/osv_scan.py --deps .data/gradle-deps.txt

退出码：发现漏洞返回 1，否则返回 0。
"""

import argparse
import os
import re
import subprocess
import sys
from pathlib import Path

import requests

REPO_ROOT = Path(__file__).resolve().parents[2]
OSV_BATCH_URL = "https://api.osv.dev/v1/querybatch"
BATCH_SIZE = 500

DEPENDENCY_LINE = re.compile(r"^[A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+(?::.+)?$")


def read_dependencies(path: Path | None) -> list[tuple[str, str, str]]:
    if path is None:
        if os.name == "nt":
            command = [
                "cmd",
                "/c",
                str(REPO_ROOT / "gradlew.bat"),
                ":app:dependencies",
                "--configuration",
                "runtimeClasspath",
                "--no-daemon",
                "--console=plain",
            ]
        else:
            command = [
                str(REPO_ROOT / "gradlew"),
                ":app:dependencies",
                "--configuration",
                "runtimeClasspath",
                "--no-daemon",
                "--console=plain",
            ]
        result = subprocess.run(
            command,
            cwd=REPO_ROOT,
            check=True,
            capture_output=True,
            text=True,
        )
        lines = result.stdout.splitlines()
    else:
        lines = path.read_text(encoding="utf-8").splitlines()

    seen: set[tuple[str, str, str]] = set()
    dependencies: list[tuple[str, str, str]] = []
    for line in lines:
        if "---" not in line or "(c)" in line:
            continue
        fragment = line.split("---", 1)[1].strip().replace(" (*)", "")
        left, arrow, resolved = fragment.partition(" -> ")
        left = left.strip()
        parts = left.split(":")
        if len(parts) not in (2, 3) or parts[0] == "project":
            continue
        name = f"{parts[0]}:{parts[1]}"
        version = resolved.strip() or (parts[2] if len(parts) == 3 else "")
        if not version or version.startswith(("[", "(")):
            continue
        if not DEPENDENCY_LINE.match(f"{name}:{version}"):
            continue
        identity = (name, version)
        if identity in seen:
            continue
        seen.add(identity)
        dependencies.append((name, version, f"{name}:{version}"))
    return dependencies


def query_osv(dependencies: list[tuple[str, str, str]]) -> list[dict]:
    findings: list[dict] = []
    for start in range(0, len(dependencies), BATCH_SIZE):
        batch = dependencies[start:start + BATCH_SIZE]
        response = requests.post(
            OSV_BATCH_URL,
            json={
                "queries": [
                    {
                        "package": {"name": name, "ecosystem": "Maven"},
                        "version": version,
                    }
                    for name, version, _ in batch
                ]
            },
            timeout=60,
        )
        response.raise_for_status()
        results = response.json().get("results", [])
        for (name, version, _), result in zip(batch, results):
            for vulnerability in result.get("vulns", []):
                findings.append(
                    {
                        "package": name,
                        "version": version,
                        "id": vulnerability.get("id", ""),
                        "aliases": vulnerability.get("aliases", []),
                        "summary": vulnerability.get("summary", ""),
                        "severity": (
                            vulnerability.get("database_specific", {})
                            .get("severity", "")
                        ),
                    }
                )
    return findings


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--deps",
        type=Path,
        help="预先保存的 `gradlew :app:dependencies` 输出；不传则现场执行 Gradle",
    )
    args = parser.parse_args()

    dependencies = read_dependencies(args.deps)
    print(f"扫描 {len(dependencies)} 个 Maven 依赖 ...")
    findings = query_osv(dependencies)

    if not findings:
        print("未发现已知漏洞")
        return 0

    print(f"发现 {len(findings)} 条漏洞记录：")
    for finding in sorted(findings, key=lambda item: (item["package"], item["id"])):
        aliases = ",".join(finding["aliases"])
        suffix = f" [{aliases}]" if aliases else ""
        print(
            f"- {finding['package']}:{finding['version']} "
            f"{finding['severity'] or 'UNKNOWN'} {finding['id']}{suffix}"
        )
        if finding["summary"]:
            print(f"  {finding['summary']}")
    return 1


if __name__ == "__main__":
    sys.exit(main())
