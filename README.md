# runbook-assists — Rulebook Q&A assistant

Spring Boot 3 (Java 21) service that answers market-operations questions **only** from the exchange
rulebook in `data/rulebook/`, with verified citations. See `SPEC.md` for scope and acceptance criteria.

> Status: step 1 (skeleton). `/ask` currently returns a stub; the RAG pipeline lands in later steps.

## Prerequisites
- JDK 21, Maven 3.9+
- An OpenAI API key (only for running against the real LLM; tests run offline with a mocked LLM)

## Configuration (environment variables)
| Variable | Default | Purpose |
|---|---|---|
| `OPENAI_API_KEY` | — | OpenAI key, supplied at runtime only. Never commit it. |
| `LLM_MODEL` | `gpt-4o-mini` | OpenAI chat model |
| `RULEBOOK_DIR` | `data/rulebook` | Folder of rulebook markdown files |
| `RAG_TOP_K` | `3` | Number of retrieved chunks passed to the LLM |
| `RAG_MIN_SCORE` | — | Retrieval score below which the answer is `NOT_IN_RULEBOOK` |

(Variables other than the port are wired up in later steps.)

## Test
```bash
mvn test
```

## Run
```bash
export OPENAI_API_KEY=...   # do not echo or commit
mvn spring-boot:run          # listens on :8080
```

## Call it
```bash
curl -s localhost:8080/health
# {"status":"UP"}

curl -s -X POST localhost:8080/ask \
  -H 'Content-Type: application/json' \
  -d '{"question":"What is the minimum iceberg peak for a 50,000-share order?"}'
# {"answer":"...","citations":[{"doc":"RB-03-order-types.md","quote":"..."}],
#  "status":"ANSWERED","latency_ms":0,"tokens":{"in":0,"out":0}}

# Validation: blank or >1000-char question -> 400
curl -s -X POST localhost:8080/ask -H 'Content-Type: application/json' -d '{"question":""}'
# {"error":"question: must not be blank"}
```

## Response statuses
- `ANSWERED` — grounded answer with at least one verified citation.
- `NOT_IN_RULEBOOK` — the rulebook does not cover the question (no general-knowledge answers).
- `REFUSED` — investment-advice requests, with a fixed message.
