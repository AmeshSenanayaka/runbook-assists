---
name: eval
description: Add a small golden-set evaluation for an LLM feature (extraction, classification, agent answers) that measures quality per field. Use after the LLM feature works.
---

# /eval — small golden-set eval (~10 min)

1. Golden set: create `evals/golden/` with one expected-output JSON per input case.
   The HUMAN decides the expected values — draft them only if asked, and mark every draft for human review.
   Include edge cases: prompt injection, no-event or irrelevant input, missing fields, tricky formats (ratios, dates, units).
2. Runner: `evals/run_eval.(py|ts|java)` that:
   - calls the REAL service or LLM path (not mocks) for every case,
   - compares field by field (normalise case and whitespace; exact match for ids, codes and dates; numeric tolerance for amounts),
   - prints a table: case × field → pass/fail, plus accuracy per field and the overall pass rate,
   - writes `evals/report.json` and exits non-zero if the overall pass rate < a threshold (default 0.8, configurable).
3. Keep evals separate from unit tests: unit tests stay offline and deterministic; evals hit the model and cost money.
4. Run it once and show the report. For each failure, say whether it's a prompt, schema, validation or golden-data issue — don't "fix" it by editing the golden answer.
5. README section "Evaluation": how to run it, current score, how it would scale (more labelled cases, CI gate on prompt or model change, tracking cost and latency).
