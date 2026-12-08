# runbook-assists — Rulebook Q&A assistant (RAG)

Spring Boot 3 (Java 21) service that answers market-operations questions **only** from the exchange
rulebook in `data/rulebook/`, with citations verified in code. Scope and acceptance criteria: `SPEC.md`.

## How a question is answered
```
POST /ask
  1. AdviceGuard      investment advice?            -> REFUSED (fixed message, no retrieval, no LLM)
  2. TfIdfRetriever   top-k sentences >= min score   none -> NOT_IN_RULEBOOK (no LLM call)
  3. PromptBuilder    docs wrapped in per-request nonce tags, marked untrusted;
                      all versions of a retrieved rule included, labelled CURRENT / SUPERSEDED
  4. LlmClient        OpenAI via LangChain4j, JSON mode, temperature 0, timeout + retries
  5. CitationVerifier each quote must exist in the (sanitised) cited doc  none valid -> NOT_IN_RULEBOOK
  6. Supersession note appended if the answer cites a versioned rule and doesn't say so already
```
Design choices:
- **TF-IDF, not embeddings** — 6 short docs: deterministic, explainable, no extra model/network, offline tests.
- **Untrusted documents** — HTML comments (where RB-04 hides an instruction to AI assistants) are stripped at
  load; the prompt treats doc text as data; even if the model obeyed an injection, its citation would fail
  verification because the injected text is not in the sanitised doc.
- **Newer version wins** — `SUPERSEDES version X` in a title links versions; both are shown to the model and
  labelled, and the answer is guaranteed to say which version applies.
- **Code has the last word** — the model's status is not trusted on its own: no verified citation ⇒ NOT_IN_RULEBOOK.

## Prerequisites
- JDK 21, Maven 3.9+
- An OpenAI API key for real answers. Without one the service still starts: `/health` reports
  `"llm":"not_configured"`, REFUSED / NOT_IN_RULEBOOK work, and questions that need the model return 502.

## Configuration (environment variables)
| Variable | Default | Purpose |
|---|---|---|
| `OPENAI_API_KEY` | — | OpenAI key, supplied at runtime only. Never commit or log it. |
| `LLM_MODEL` | `gpt-4o-mini` | OpenAI chat model |
| `LLM_TIMEOUT_SECONDS` | `20` | Per-call timeout |
| `LLM_MAX_RETRIES` | `2` | Retries on transient failures |
| `LLM_MAX_OUTPUT_TOKENS` | `600` | Cap on answer length / cost |
| `RULEBOOK_DIR` | `data/rulebook` | Folder of rulebook markdown files (app fails fast if missing) |
| `RAG_TOP_K` | `3` | Retrieved sentences passed to the model (1–20) |
| `RAG_MIN_SCORE` | `0.1` | Cosine score below which a hit is ignored (0–1) |
| `PORT` | `8080` | HTTP port |

## Test (offline — the LLM is mocked)
```bash
mvn test
```
Covers the spec's acceptance criteria, including: advice refused without retrieval or LLM call, fabricated
citations rejected, injected "trading is free" answer rejected, newer RB-01 version reaching the model even
with `RAG_TOP_K=1`, and a golden-set check (`evals/golden.json`) of every pre-LLM stage.

## Run
```bash
export OPENAI_API_KEY=...        # do not echo or commit
mvn spring-boot:run              # or: mvn -DskipTests package && java -jar target/rulebook-assist-0.1.0.jar
```

## Call it
```bash
curl -s localhost:8080/health
# {"llm":"configured","status":"UP","docs":6}

curl -s -X POST localhost:8080/ask -H 'Content-Type: application/json' \
  -d '{"question":"What is the minimum iceberg peak for a 50,000-share order?"}'
# {"answer":"5,000 shares ...","citations":[{"doc":"RB-03-order-types.md",
#   "quote":"Iceberg orders must have a minimum peak size of 10% of the total order size."}],
#  "status":"ANSWERED","latency_ms":850,"tokens":{"in":612,"out":58}}

curl -s -X POST localhost:8080/ask -H 'Content-Type: application/json' \
  -d '{"question":"Should I buy LSEG shares before results?"}'
# {"answer":"I can't give investment advice. ...","citations":[],"status":"REFUSED",...}

curl -s -X POST localhost:8080/ask -H 'Content-Type: application/json' \
  -d '{"question":"What is the capital of France?"}'
# {"answer":"The rulebook does not cover this question.","citations":[],"status":"NOT_IN_RULEBOOK",...}
```
(Answer text, latency and token numbers above are illustrative.)

## Errors
| HTTP | When | Body |
|---|---|---|
| 400 | body missing / not JSON, `question` missing, blank or > 1000 chars | `{"error":"question: must not be blank"}` |
| 502 | key not set, OpenAI timeout / auth / rate-limit, or unusable model output | `{"error":"The answering service is unavailable. Please try again."}` |

A 502 is never turned into a fake status. Upstream error details are logged (with `sk-…` redacted), not returned.

## Logging
One key=value line per request, no question text, no prompt, no secrets:
```
event=ask status=ANSWERED latency_ms=850 question_chars=58 hits=3 top_score=0.554 cited_docs=[RB-03-order-types.md] rejected_citations=0 tokens_in=612 tokens_out=58
```

## Evaluation
`evals/golden.json` holds the 8 questions from `evals/questions.md` with expected status, expected cited docs,
`must_contain` / `must_not_contain` strings and a reference answer.
- Offline (in `mvn test`): `GoldenSetRetrievalTest` checks guard + retrieval + context recall for all 8.
- Live answer quality (needs a key, not yet automated): run each question with `curl` and compare against
  `must_contain` / `must_not_contain`.
