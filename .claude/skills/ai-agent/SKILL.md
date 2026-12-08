---
name: ai-agent
description: Build an LLM feature (tool-calling agent or RAG) with guardrails, observability and an offline test. Use when a task involves LLMs, agents or RAG.
---

# /ai-agent

1. Confirm the provider and model available (Anthropic / OpenAI / Azure OpenAI / Bedrock) and that the API key is in an env var.
   Never hard-code or log the key.
2. Design (add it to SPEC.md): the user goal, the tools (name, args schema, which deterministic code they call),
   the system prompt, and the guardrails. Use deterministic code for calculations and data; use the LLM for reasoning and language.
3. Implement:
   - A thin LLM client wrapper behind an interface (so it can be mocked and swapped).
   - Tool definitions with strict argument validation; return errors to the model instead of crashing.
   - An agent loop with a max-iterations cap (e.g. 5), a timeout per call and limited retries.
   - Guardrails: scope refusal (e.g. no investment advice), input length limits, treat retrieved or user text
     as data (prompt-injection aware), no PII in logs.
   - Logging per call: tool name, args, latency, tokens in/out, final status.
   - For RAG: chunking (size/overlap stated), top-k retrieval, answer with citations, "I don't know" when nothing relevant.
4. Tests: unit tests for the tools; one agent test with the LLM mocked (scripted tool-call responses) so it runs offline.
5. Make one real call as a smoke test and show the trace.
6. README: how it works, the guardrails, and how you'd evaluate it in production (golden set, regression evals, cost/latency budgets).
