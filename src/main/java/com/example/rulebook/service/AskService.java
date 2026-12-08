package com.example.rulebook.service;

import com.example.rulebook.api.Dtos.AskResponse;
import com.example.rulebook.api.Dtos.Citation;
import com.example.rulebook.api.Dtos.Status;
import com.example.rulebook.api.Dtos.Tokens;
import com.example.rulebook.guard.AdviceGuard;
import com.example.rulebook.llm.LlmClient;
import com.example.rulebook.llm.LlmClient.LlmResult;
import com.example.rulebook.llm.LlmException;
import com.example.rulebook.llm.Prompt;
import com.example.rulebook.llm.PromptBuilder;
import com.example.rulebook.rag.CitationVerifier;
import com.example.rulebook.rag.Rulebook;
import com.example.rulebook.rag.RulebookDoc;
import com.example.rulebook.rag.TfIdfRetriever;
import com.example.rulebook.rag.TfIdfRetriever.ScoredChunk;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The /ask pipeline:
 * advice guard -> retrieval (min-score) -> prompt (versions expanded, docs delimited) -> LLM
 * -> citation verification -> supersession note.
 *
 * <p>Code, not the model, has the last word: no verified citation means NOT_IN_RULEBOOK.
 */
@Service
public class AskService {

    public static final String REFUSAL_MESSAGE = "I can't give investment advice. I can only answer questions "
            + "about the exchange rulebook's rules and procedures.";
    public static final String NOT_IN_RULEBOOK_MESSAGE = "The rulebook does not cover this question.";

    private static final Logger log = LoggerFactory.getLogger(AskService.class);

    /** What we ask the model to return (see PromptBuilder). Unknown fields are ignored. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ModelAnswer(String status, String answer, List<Citation> citations) {}

    private final AdviceGuard adviceGuard;
    private final TfIdfRetriever retriever;
    private final PromptBuilder promptBuilder;
    private final LlmClient llm;
    private final CitationVerifier verifier;
    private final ObjectMapper json;
    private final Rulebook rulebook;

    public AskService(AdviceGuard adviceGuard, TfIdfRetriever retriever, PromptBuilder promptBuilder, LlmClient llm,
                      CitationVerifier verifier, ObjectMapper json, Rulebook rulebook) {
        this.adviceGuard = adviceGuard;
        this.retriever = retriever;
        this.promptBuilder = promptBuilder;
        this.llm = llm;
        this.verifier = verifier;
        this.json = json;
        this.rulebook = rulebook;
    }

    public AskResponse ask(String question) {
        long start = System.nanoTime();

        if (adviceGuard.isInvestmentAdvice(question)) {
            return done(start, question, REFUSAL_MESSAGE, List.of(), Status.REFUSED, List.of(), Tokens.ZERO, 0);
        }

        List<ScoredChunk> hits = retriever.search(question);
        if (hits.isEmpty()) {
            return done(start, question, NOT_IN_RULEBOOK_MESSAGE, List.of(), Status.NOT_IN_RULEBOOK, hits,
                    Tokens.ZERO, 0);
        }

        Prompt prompt = promptBuilder.build(question, hits);
        LlmResult result = llm.complete(prompt); // LlmException -> 502
        Tokens tokens = new Tokens(result.tokensIn(), result.tokensOut());
        ModelAnswer model = parse(result.content());

        List<Citation> claimed = model.citations() == null ? List.of() : model.citations();
        List<Citation> verified = verifier.verify(claimed, prompt.contextDocIds());
        int rejected = claimed.size() - verified.size();

        if (!Status.ANSWERED.name().equals(model.status()) || verified.isEmpty()
                || model.answer() == null || model.answer().isBlank()) {
            return done(start, question, NOT_IN_RULEBOOK_MESSAGE, List.of(), Status.NOT_IN_RULEBOOK, hits, tokens,
                    rejected);
        }
        return done(start, question, withSupersessionNote(model.answer().strip(), verified), verified,
                Status.ANSWERED, hits, tokens, rejected);
    }

    private ModelAnswer parse(String content) {
        String body = content == null ? "" : content.strip();
        if (body.startsWith("```")) { // tolerate a markdown code fence around the JSON
            body = body.replaceFirst("^```[a-zA-Z]*\\s*", "").replaceFirst("\\s*```$", "");
        }
        try {
            return Objects.requireNonNull(json.readValue(body, ModelAnswer.class));
        } catch (JsonProcessingException | NullPointerException e) {
            throw new LlmException("LLM returned output that is not the expected JSON", e);
        }
    }

    /**
     * Guarantees the answer says when a newer version applies, even if the model forgot.
     * Added once, only if the answer does not already mention supersession.
     */
    private String withSupersessionNote(String answer, List<Citation> cited) {
        if (answer.toLowerCase(Locale.ROOT).contains("supersede")) {
            return answer;
        }
        return cited.stream().map(c -> rulebook.doc(c.doc())).distinct()
                .map(AskService::supersessionNote)
                .filter(Objects::nonNull)
                .findFirst()
                .map(note -> answer + " " + note)
                .orElse(answer);
    }

    private static String supersessionNote(RulebookDoc d) {
        if (d.supersedes() != null) {
            return "Note: %s version %s supersedes version %s.".formatted(d.ruleId(), d.version(), d.supersedes());
        }
        if (d.isSuperseded()) {
            return "Note: %s version %s is superseded by version %s; where they differ, the newer version applies."
                    .formatted(d.ruleId(), d.version(), d.supersededBy());
        }
        return null;
    }

    private AskResponse done(long start, String question, String answer, List<Citation> citations, Status status,
                             List<ScoredChunk> hits, Tokens tokens, int rejectedCitations) {
        long latencyMs = (System.nanoTime() - start) / 1_000_000;
        // Structured, no question text (may contain client details), no prompt, no secrets.
        log.info("event=ask status={} latency_ms={} question_chars={} hits={} top_score={} cited_docs={} "
                        + "rejected_citations={} tokens_in={} tokens_out={}",
                status, latencyMs, question.length(), hits.size(),
                hits.isEmpty() ? "-" : String.format("%.3f", hits.get(0).score()),
                citations.stream().map(Citation::doc).distinct().toList(), rejectedCitations, tokens.in(),
                tokens.out());
        return new AskResponse(answer, citations, status, latencyMs, tokens);
    }
}
