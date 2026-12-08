---
name: spec
description: Turn an interview task statement into a short, testable spec before any code is written. Use at the start of every task.
---

# /spec — 5-minute spec

Input: the task text (pasted by the user) and the current repo.

1. Read the repo quickly (structure, build file, existing tests). Do NOT write code.
2. Produce a spec of at most ~45 lines with exactly these sections:
   - **Business context** — max 3 lines: who uses it, the business problem it solves, and one success measure
     (e.g. latency, error rate, manual effort saved). Mark guesses as assumptions. This replaces a full BRD in a time box.
   - **Goal** — one sentence.
   - **Scope** — in / out (out = what we deliberately skip given the time box).
   - **Interface** — endpoints / CLI / functions with request, response and error codes; or AWS resources to create.
   - **Data model** — fields and types.
   - **Acceptance criteria** — numbered, each one directly testable (these become the tests).
   - **Assumptions** — each marked so the human can confirm or fix.
   - **Questions for the interviewer** — max 3, only ones that change the design.
   - **Plan** — 3-6 small steps, each ending in something runnable. First step = thinnest end-to-end slice.
3. Save it as `SPEC.md` in the repo root.
4. Stop and wait for the human to approve or edit. Do not start implementing.
