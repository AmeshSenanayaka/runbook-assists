package com.example.rulebook.llm;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * LLM settings, bound from application.yml (env: OPENAI_API_KEY, LLM_MODEL, LLM_TIMEOUT_SECONDS,
 * LLM_MAX_RETRIES, LLM_MAX_OUTPUT_TOKENS). The key may be empty: the app still starts and /ask returns 502.
 */
@Validated
@ConfigurationProperties(prefix = "llm")
public record LlmProperties(
        String apiKey,
        @NotBlank String model,
        @Min(1) @Max(120) int timeoutSeconds,
        @Min(0) @Max(5) int maxRetries,
        @Min(50) @Max(4000) int maxOutputTokens) {

    /** Never print the key, even via toString() in logs or error messages. */
    @Override
    public String toString() {
        return "LlmProperties[apiKey=" + (hasApiKey() ? "***" : "<unset>") + ", model=" + model
                + ", timeoutSeconds=" + timeoutSeconds + ", maxRetries=" + maxRetries
                + ", maxOutputTokens=" + maxOutputTokens + "]";
    }

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }
}
