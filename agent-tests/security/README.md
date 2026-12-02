# 依赖漏洞扫描

当前覆盖：

- 后端 Gradle 运行时依赖：本目录的 `osv_scan.py`，通过 OSV API 查询 Maven 漏洞；
- 前端生产依赖：`cd frontend && pnpm audit --prod --registry=https://registry.npmjs.org`。

## 后端扫描

```bash
python agent-tests/security/osv_scan.py
```

脚本会执行 `./gradlew :app:dependencies --configuration runtimeClasspath`，解析实际解析后的版本，再批量查询 OSV。

也可以先保存依赖树，避免重复执行 Gradle：

```bash
./gradlew :app:dependencies --configuration runtimeClasspath --no-daemon \
  > .data/gradle-deps.txt
python agent-tests/security/osv_scan.py --deps .data/gradle-deps.txt
```

退出码：

- `0`：未发现已知漏洞
- `1`：发现漏洞（输出包名、版本、OSV 编号和摘要）

## 注意

- OSV 只覆盖有公开漏洞记录的依赖，不等价于完整安全评估；
- 命中后先确认调用路径和实际影响，再决定升级或接受风险；
- 扫描需要访问 `https://api.osv.dev`。
