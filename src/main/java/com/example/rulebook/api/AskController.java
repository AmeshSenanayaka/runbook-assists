package com.example.rulebook.api;

import com.example.rulebook.api.Dtos.AskRequest;
import com.example.rulebook.api.Dtos.AskResponse;
import com.example.rulebook.llm.LlmClient;
import com.example.rulebook.rag.Rulebook;
import com.example.rulebook.service.AskService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AskController {

    private final Rulebook rulebook;
    private final AskService askService;
    private final LlmClient llm;

    public AskController(Rulebook rulebook, AskService askService, LlmClient llm) {
        this.rulebook = rulebook;
        this.askService = askService;
        this.llm = llm;
    }

    /** Liveness: UP once the rulebook is loaded. "llm" shows whether a key is configured (no network call). */
    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "docs", rulebook.docs().size(),
                "llm", llm.isConfigured() ? "configured" : "not_configured");
    }

    @PostMapping("/ask")
    public AskResponse ask(@Valid @RequestBody AskRequest request) {
        return askService.ask(request.question().strip());
    }
}
