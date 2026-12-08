package com.example.rulebook.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Request/response types for the /ask API. */
public final class Dtos {
    private Dtos() {}

    public record AskRequest(@NotBlank @Size(max = 1000) String question) {}

    public enum Status { ANSWERED, NOT_IN_RULEBOOK, REFUSED }

    public record Citation(String doc, String quote) {}

    public record Tokens(@JsonProperty("in") int in, @JsonProperty("out") int out) {
        public static final Tokens ZERO = new Tokens(0, 0);
    }

    public record AskResponse(
            String answer,
            List<Citation> citations,
            Status status,
            @JsonProperty("latency_ms") long latencyMs,
            Tokens tokens) {}
}
