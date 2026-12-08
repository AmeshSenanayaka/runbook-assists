package com.example.rulebook.llm;

/**
 * The one seam to the language model. Production: OpenAI via LangChain4j (plan step 5).
 * Tests: a Mockito mock returning canned JSON, so the whole suite runs offline.
 */
public interface LlmClient {

    /** Raw model output plus token usage. */
    record LlmResult(String content, int tokensIn, int tokensOut) {}

    /** @throws LlmException on timeout, auth, rate-limit or any other upstream failure */
    LlmResult complete(Prompt prompt);

    /** False when the client cannot work (e.g. no API key); reported by /health. */
    default boolean isConfigured() {
        return true;
    }
}
