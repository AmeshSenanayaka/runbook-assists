package com.example.rulebook.config;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** RAG settings, bound from application.yml (which reads env vars RULEBOOK_DIR, RAG_TOP_K, RAG_MIN_SCORE). */
@Validated
@ConfigurationProperties(prefix = "rag")
public record RagProperties(
        @NotBlank String rulebookDir,
        @Min(1) @Max(20) int topK,
        @DecimalMin("0.0") @DecimalMax("1.0") double minScore) {}
