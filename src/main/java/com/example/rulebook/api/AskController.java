package com.example.rulebook.api;

import com.example.rulebook.api.Dtos.AskRequest;
import com.example.rulebook.api.Dtos.AskResponse;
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

    public AskController(Rulebook rulebook, AskService askService) {
        this.rulebook = rulebook;
        this.askService = askService;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "docs", rulebook.docs().size());
    }

    @PostMapping("/ask")
    public AskResponse ask(@Valid @RequestBody AskRequest request) {
        return askService.ask(request.question().strip());
    }
}
