---
name: pr-review
description: One-pass review of the current changes like a tech lead reviewing a PR. Use before declaring a task done.
---

# /pr-review — one pass, short list

1. Look at the change set: `git diff` against the base branch, plus untracked files. If there is no git, review the files changed this task.
2. Check, in this order:
   - **Correctness** — does it meet every acceptance criterion in SPEC.md? Edge cases: empty, invalid, not found, concurrency.
   - **Security** — secrets in code or logs, input validation, injection (SQL, shell, prompt), least-privilege IAM, a non-root container.
   - **Tests** — are criteria covered? Do they pass? Run them.
   - **Operability** — logging, health check, timeouts and retries on external calls, config through env.
   - **Readability** — naming, dead code, leftover TODOs or debug prints.
3. Output at most 10 findings as a table: severity (blocker / should / nit), file:line, issue, suggested fix.
4. Do NOT edit files. The human picks which findings to fix; then fix only those.
5. End with one line: "Ready to ship: yes/no — reason".
