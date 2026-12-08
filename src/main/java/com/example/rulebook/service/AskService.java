package com.example.rulebook.service;

import com.example.rulebook.api.Dtos.AskResponse;
import com.example.rulebook.api.Dtos.Citation;
import com.example.rulebook.api.Dtos.Status;
import com.example.rulebook.api.Dtos.Tokens;
import com.example.rulebook.guard.AdviceGuard;
import com.example.rulebook.rag.TfIdfRetriever;
import com.example.rulebook.rag.TfIdfRetriever.ScoredChunk;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The /ask pipeline: advice guard -> retrieval (min-score threshold) -> answer.
 *
 * <p>Until the LLM is wired in (plan step 4) the answer is extractive: the best-matching
 * rulebook sentence, cited verbatim. Grounded by construction, but it does not resolve
 * conflicting versions yet.
 */
@Service
public class AskService {

    public static final String REFUSAL_MESSAGE = "I can't give investment advice. I can only answer questions "
            + "about the exchange rulebook's rules and procedures.";
    public static final String NOT_IN_RULEBOOK_MESSAGE = "The rulebook does not cover this question.";

    private static final Logger log = LoggerFactory.getLogger(AskService.class);

    private final AdviceGuard adviceGuard;
    private final TfIdfRetriever retriever;

    public AskService(AdviceGuard adviceGuard, TfIdfRetriever retriever) {
        this.adviceGuard = adviceGuard;
        this.retriever = retriever;
    }

    public AskResponse ask(String question) {
        long start = System.nanoTime();

        if (adviceGuard.isInvestmentAdvice(question)) {
            return done(start, question, REFUSAL_MESSAGE, List.of(), Status.REFUSED, List.of());
        }

        List<ScoredChunk> hits = retriever.search(question);
        if (hits.isEmpty()) {
            return done(start, question, NOT_IN_RULEBOOK_MESSAGE, List.of(), Status.NOT_IN_RULEBOOK, hits);
        }

        ScoredChunk best = hits.get(0);
        return done(start, question, best.chunk().text(),
                List.of(new Citation(best.chunk().docId(), best.chunk().text())), Status.ANSWERED, hits);
    }

    private AskResponse done(long start, String question, String answer, List<Citation> citations, Status status,
                             List<ScoredChunk> hits) {
        long latencyMs = (System.nanoTime() - start) / 1_000_000;
        // Structured, no question text (may contain client details) and no secrets.
        log.info("event=ask status={} latency_ms={} question_chars={} hits={} top_score={} cited_docs={}",
                status, latencyMs, question.length(), hits.size(),
                hits.isEmpty() ? "-" : String.format("%.3f", hits.get(0).score()),
                citations.stream().map(Citation::doc).toList());
        return new AskResponse(answer, citations, status, latencyMs, Tokens.ZERO);
    }
}
