package com.example.rulebook.api;

import com.example.rulebook.api.Dtos.AskRequest;
import com.example.rulebook.api.Dtos.AskResponse;
import com.example.rulebook.api.Dtos.Status;
import com.example.rulebook.api.Dtos.Tokens;
import com.example.rulebook.rag.Rulebook;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AskController {

    private final Rulebook rulebook;

    public AskController(Rulebook rulebook) {
        this.rulebook = rulebook;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "docs", rulebook.docs().size());
    }

    @PostMapping("/ask")
    public AskResponse ask(@Valid @RequestBody AskRequest request) {
        // Stub — replaced by the RAG pipeline in later steps.
        return new AskResponse("Not implemented yet.", List.of(), Status.NOT_IN_RULEBOOK, 0, Tokens.ZERO);
    }
}
