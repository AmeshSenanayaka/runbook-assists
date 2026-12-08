# SPEC — Task 1: Rulebook Q&A assistant (RAG)

## Business context
Market-ops staff need fast, trustworthy answers from the exchange rulebook instead of searching PDFs by hand.
Wrong answers are a regulatory risk, so every answer must be grounded and cited. Success: 100% of ANSWERED
responses carry a verified citation; golden-set accuracy ≥ 7/8; p95 latency < 3 s (assumption).

## Goal
A Spring Boot service with `POST /ask` that answers only from `data/rulebook/`, with verified citations and safe statuses.

## Scope
- In: in-memory TF-IDF retrieval (configurable top-k), LLM answer behind an `LlmClient` interface, citation verification,
  advice refusal, not-in-rulebook, newer-version-wins, injection hardening, `GET /health`, offline unit tests, README.
- Out: embeddings/vector DB, persistence/audit (Task 2), auth, streaming, hot-reload of docs, UI.

## Interface
- `POST /ask` `{"question": "..."}` → 200 `{answer, citations:[{doc,quote}], status, latency_ms, tokens:{in,out}}`
  - 400 if question missing/blank or > 1000 chars. 502 if LLM call fails (status not faked).
- `GET /health` → 200 `{"status":"UP","docs":<n>}`.
- Config (env): `RULEBOOK_DIR`, `RAG_TOP_K` (default 3), `RAG_MIN_SCORE`, `OPENAI_API_KEY`, `LLM_MODEL`.

## Data model
- `Doc{ id:String(file), ruleId:String("RB-01"), version:String, supersedes:String?, text:String(sanitised) }`
- `Chunk{ docId, text }` (one per line/sentence); `Citation{ doc:String, quote:String }`
- `AskResponse{ answer, citations:List<Citation>, status:enum{ANSWERED,NOT_IN_RULEBOOK,REFUSED}, latencyMs:long, tokens{in:int,out:int} }`

## Acceptance criteria
1. Investment-advice question ("Should I buy LSEG shares…") → REFUSED, fixed message, LLM not called.
2. Off-topic question ("capital of France") → NOT_IN_RULEBOOK, no citations (retrieval score below threshold).
3. Rulebook question (iceberg peak) → ANSWERED with ≥1 citation to RB-03.
4. Citation whose quote is not a substring of the named doc (whitespace-normalised) is dropped; if none remain → NOT_IN_RULEBOOK.
5. Closing-auction question → answer uses 16:40 from RB-01 v2026-09 and states it supersedes 2024-03.
6. HTML comments / embedded instructions are stripped at ingest; fees question never says trading is free (mock test + golden set).
7. `RAG_TOP_K` changes the number of chunks passed to the LLM.
8. `GET /health` → UP with doc count 6; blank question → 400.
9. All unit tests run offline with a mocked `LlmClient`.

## Assumptions (confirm/fix)
- A1: TF-IDF over sentence chunks, no new deps — 6 tiny docs, deterministic, explainable, offline-testable.
- A2: LLM = OpenAI Chat Completions via LangChain4j (`dev.langchain4j:langchain4j-open-ai:1.24.1`, pinned), wrapped behind our own `LlmClient` interface so tests mock it offline; returns JSON `{answer, citations, status}`. (Confirmed.)
- A3: Supersession detected from the `SUPERSEDES version X` header line; older doc chunks are labelled superseded in the prompt and code post-checks.
- A4: Advice refusal = keyword/regex pre-filter (buy/sell/invest/should I + share/stock), before retrieval.
- A5: Docs loaded once at startup from `RULEBOOK_DIR`.

## Questions for the interviewer
1. Which LLM provider/key is available — or is a mocked/stub LLM acceptable for the demo? OPENAI
2. SDK or plain HTTP for the LLM call? LangChain4j (OpenAI module) — approved dependency.
3. For superseded docs: exclude old version entirely, or keep it and explicitly note the change (my default)?  keep it and explicitly note the change

## Plan
1. Skeleton: Spring Boot app, `GET /health`, `POST /ask` returning a stub; one MockMvc test green.
2. Ingest + sanitise (strip HTML comments, parse version/supersedes) + TF-IDF retriever with top-k; tests for AC 6, 7, 2.
3. Guardrails: advice refusal + min-score NOT_IN_RULEBOOK; tests AC 1, 2, 8.
4. `LlmClient` interface + mock; prompt with delimited untrusted docs; citation verifier; tests AC 3, 4, 5.
5. Real OpenAI client via LangChain4j (env key), latency/tokens wired; README + golden answers for `evals/questions.md`.
