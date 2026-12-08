---
name: arch-diagram
description: Create or update docs/architecture.md with a one-screen Mermaid architecture diagram and key design decisions. Use after /spec, and again when the design changes.
---

# /arch-diagram — one-screen architecture (~2 min)

1. Read TASKS.md (all tasks, not just the current one), SPEC.md and the current code, so the diagram covers the whole system.
2. Write `docs/architecture.md` containing:
   - **Mermaid `flowchart LR`** with at most ~15 nodes. Group with `subgraph` (e.g. Client, Service, Data/Cache, AWS).
     Label the edges with the protocol or event (HTTP POST, S3 event, SQS message). Show trust boundaries and where validation happens.
     Use plain node ids and quote labels that contain special characters, so it renders without errors.
   - **Key decisions** — 5 bullets max, each "decision → why" (e.g. schema validation, cache key = text hash, DLQ, least-privilege IAM, untrusted input).
   - **Not built / next steps** — 3 bullets max (scaling, observability, evals in CI).
3. If the file already exists, update it — don't rewrite unchanged parts. Mark what is built versus planned
   (e.g. a dashed edge or a "(planned)" label).
4. Check the Mermaid syntax is valid (balanced brackets, no reserved words like `end` as node ids).
5. Keep it on one screen. Stop and let the human correct it.
