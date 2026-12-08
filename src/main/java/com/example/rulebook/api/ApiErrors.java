package com.example.rulebook.api;

import com.example.rulebook.llm.LlmException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps validation / parse failures to clear 400 JSON errors, and LLM failures to 502. */
@RestControllerAdvice
public class ApiErrors {

    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> invalid(MethodArgumentNotValidException e) {
        var fe = e.getBindingResult().getFieldError();
        String msg = fe == null ? "invalid request" : fe.getField() + ": " + fe.getDefaultMessage();
        return Map.of("error", msg);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> unreadable(HttpMessageNotReadableException e) {
        return Map.of("error", "request body must be JSON like {\"question\": \"...\"}");
    }

    /** Never fake a status when the model fails; never echo upstream details (they can contain key fragments). */
    @ExceptionHandler(LlmException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    public Map<String, String> llmFailed(LlmException e) {
        log.warn("event=llm_error reason=\"{}\" cause={}", redact(e.getMessage()),
                e.getCause() == null ? "-" : e.getCause().getClass().getSimpleName());
        return Map.of("error", "The answering service is unavailable. Please try again.");
    }

    static String redact(String s) {
        return s == null ? "" : s.replaceAll("sk-[A-Za-z0-9_\\-*]+", "sk-***");
    }
}
