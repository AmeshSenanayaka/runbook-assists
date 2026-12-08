---
name: implement
description: Implement the approved SPEC.md in small test-first steps, running tests after each step. Use after /spec is approved.
---

# /implement — small, verified steps

1. Read `SPEC.md` and `CLAUDE.md`. If there is no approved spec, stop and suggest /spec.
2. For each plan step, in order:
   a. Write or extend the tests for that step's acceptance criteria first.
   b. Write the minimum code to pass them. Follow the existing project style; no new dependencies without asking.
   c. Run the tests (and lint/format if configured). Fix failures. Show the real output summary.
   d. Give a 2-3 line summary: files changed, what was verified, and a suggested commit message.
   e. Pause so the human can review the diff and commit. Continue only when told.
3. Always include: input validation with clear 4xx errors, a `/health` endpoint for services,
   structured logging (no secrets), and config through env vars with sensible defaults.
4. Add or update `README.md`: how to run, test, and call it (curl examples).
5. When finished, list what was skipped versus the spec and what you would do next with more time.
