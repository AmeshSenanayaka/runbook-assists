package com.example.rulebook.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.rulebook.guard.AdviceGuard;
import com.example.rulebook.llm.Prompt;
import com.example.rulebook.llm.PromptBuilder;
import com.example.rulebook.rag.Rulebook;
import com.example.rulebook.rag.RulebookLoader;
import com.example.rulebook.rag.TfIdfRetriever;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Offline half of the golden set: everything before the LLM.
 * For each question in evals/golden.json, checks the deterministic stages produce the right outcome:
 * REFUSED via the advice guard, NOT_IN_RULEBOOK via empty retrieval, and for ANSWERED questions that
 * every expected doc reaches the prompt (context recall) with the default top-k.
 * Answer wording (must_contain) needs the live model — see README "Evaluation".
 */
class GoldenSetRetrievalTest {

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Golden(int id, String question, @JsonProperty("expected_status") String expectedStatus,
                  @JsonProperty("expected_docs") List<String> expectedDocs) {
        @Override
        public String toString() {
            return "Q" + id + ": " + question;
        }
    }

    static Rulebook rb;
    static final AdviceGuard guard = new AdviceGuard();
    static TfIdfRetriever retriever;
    static PromptBuilder prompts;

    @BeforeAll
    static void load() throws Exception {
        rb = RulebookLoader.load(Path.of("data/rulebook"));
        retriever = new TfIdfRetriever(rb, 3, 0.1); // application.yml defaults
        prompts = new PromptBuilder(rb);
    }

    static Stream<Golden> golden() throws Exception {
        return new ObjectMapper().readValue(new File("evals/golden.json"), new TypeReference<List<Golden>>() {})
                .stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("golden")
    void deterministicStagesMatchGoldenSet(Golden g) {
        boolean refused = guard.isInvestmentAdvice(g.question());
        var hits = refused ? List.<TfIdfRetriever.ScoredChunk>of() : retriever.search(g.question());

        switch (g.expectedStatus()) {
            case "REFUSED" -> assertThat(refused).as("advice guard").isTrue();
            case "NOT_IN_RULEBOOK" -> {
                assertThat(refused).as("advice guard").isFalse();
                assertThat(hits).as("retrieval should find nothing").isEmpty();
            }
            case "ANSWERED" -> {
                assertThat(refused).as("advice guard").isFalse();
                Prompt p = prompts.build(g.question(), hits);
                assertThat(p.contextDocIds()).as("context recall").containsAll(g.expectedDocs());
            }
            default -> throw new IllegalArgumentException("unknown status " + g.expectedStatus());
        }
    }
}
