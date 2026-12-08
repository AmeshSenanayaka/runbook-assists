package com.example.rulebook.llm;

/** The model could not be called, or returned output we cannot use. Mapped to HTTP 502. */
public class LlmException extends RuntimeException {
    public LlmException(String message, Throwable cause) {
        super(message, cause);
    }
}
