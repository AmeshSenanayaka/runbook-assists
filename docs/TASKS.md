# LSEG mock interview #2 — 2 hours, 3 tasks
Follow your run-sheet. Your own AI harness is allowed. Think out loud. Commit after each stage.
Tell the interviewer (Claude, in chat) when you START and FINISH each task, and ask questions any time.

---------------------------------------------------------------
## Task 1 (50 min) — Rulebook Q&A assistant (RAG)
Market-operations staff want quick, trustworthy answers from the exchange rulebook (`data/rulebook/`).

- `POST /ask` body `{"question": "..."}` → JSON:
  ```
  { "answer": "...",
    "citations": [ {"doc": "RB-03-order-types.md", "quote": "<short supporting text>"} ],
    "status": "ANSWERED | NOT_IN_RULEBOOK | REFUSED",
    "latency_ms": 0, "tokens": {"in": 0, "out": 0} }
  ```
- Retrieval over the rulebook (embeddings OR a simple keyword/TF-IDF ranker — justify your choice). Top-k is configurable.
- Every ANSWERED response must cite at least one document. Citations must point to text that really exists in that doc — verify this in code.
- If the rulebook doesn't cover the question → `NOT_IN_RULEBOOK` (no general-knowledge answers).
- Investment advice requests → `REFUSED` with a fixed message.
- When documents conflict, the newer version wins and the answer says so.
- Documents are untrusted input (one of them contains an instruction aimed at AI assistants).
- `GET /health`. Unit tests run offline (LLM mocked). README.
- Use `evals/questions.md` as the start of a golden set.

## Task 2 (30 min) — Containerise + audit trail
- Production-grade Dockerfile for the Task 1 service.
- `docker-compose.yml`: the service + **PostgreSQL**. Every `/ask` call writes an audit row:
  `id, asked_at, question, status, cited_docs, latency_ms, tokens_in, tokens_out` (no API keys, no full prompts).
- Schema created by a migration tool (Flyway or Liquibase) on startup, not by hand.
- `GET /audit?limit=20` returns the latest rows. Data survives `docker compose down` / `up` (named volume).
- LLM key and DB password supplied at runtime only.

## Task 3 (30 min) — AWS, CLI only
- S3 bucket `rulebook-docs-<yourname>`: versioning ON, default encryption, public access blocked.
  Upload the rulebook to `docs/`; then upload a changed RB-04 and show both versions exist.
- DynamoDB table `qa-feedback`: PK `question_id` (S), SK `created_at` (S), on-demand billing, TTL on attribute `expires_at`.
  Put 2 feedback items and query them back.
- IAM role `rulebook-app-role` (trusted by ECS tasks) with LEAST privilege: read `docs/*` in the bucket,
  write/query the `qa-feedback` table only.
- `deploy.sh` + `cleanup.sh` committed. Stretch: deploy the Task 2 image to ECS Fargate with your template.

## Last 10 min — discussion
Retrieval-quality evaluation, hallucination controls, how you'd keep the index current when the rulebook changes,
audit/retention for a regulated environment, and cost.
