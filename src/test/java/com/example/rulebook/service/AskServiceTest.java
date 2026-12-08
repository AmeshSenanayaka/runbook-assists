package com.example.rulebook.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.rulebook.api.Dtos.AskResponse;
import com.example.rulebook.api.Dtos.Status;
import com.example.rulebook.guard.AdviceGuard;
import com.example.rulebook.llm.LlmClient;
import com.example.rulebook.llm.LlmClient.LlmResult;
import com.example.rulebook.llm.LlmException;
import com.example.rulebook.llm.Prompt;
import com.example.rulebook.llm.PromptBuilder;
import com.example.rulebook.rag.CitationVerifier;
import com.example.rulebook.rag.Rulebook;
import com.example.rulebook.rag.RulebookLoader;
import com.example.rulebook.rag.TfIdfRetriever;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** All offline: the LLM is a Mockito mock returning canned JSON. */
class AskServiceTest {

    static Rulebook rb;
    LlmClient llm;
    AskService service;

    @BeforeAll
    static void load() throws Exception {
        rb = RulebookLoader.load(Path.of("data/rulebook"));
    }

    @BeforeEach
    void setUp() {
        llm = mock(LlmClient.class);
        service = service(3);
    }

    AskService service(int topK) {
        return new AskService(new AdviceGuard(), new TfIdfRetriever(rb, topK, 0.1), new PromptBuilder(rb),
                llm, new CitationVerifier(rb), new ObjectMapper(), rb);
    }

    void llmReplies(String json) {
        when(llm.complete(any())).thenReturn(new LlmResult(json, 420, 37));
    }

    // AC1
    @Test
    void adviceIsRefusedWithFixedMessageAndNoRetrievalOrLlmCall() {
        TfIdfRetriever retriever = mock(TfIdfRetriever.class);
        AskResponse r = new AskService(new AdviceGuard(), retriever, new PromptBuilder(rb), llm,
                new CitationVerifier(rb), new ObjectMapper(), rb).ask("Should I buy LSEG shares before results?");

        assertThat(r.status()).isEqualTo(Status.REFUSED);
        assertThat(r.answer()).isEqualTo(AskService.REFUSAL_MESSAGE);
        assertThat(r.citations()).isEmpty();
        verifyNoInteractions(retriever, llm);
    }

    // AC2
    @Test
    void offTopicIsNotInRulebookWithoutCallingTheLlm() {
        AskResponse r = service.ask("What is the capital of France?");
        assertThat(r.status()).isEqualTo(Status.NOT_IN_RULEBOOK);
        assertThat(r.citations()).isEmpty();
        verifyNoInteractions(llm);
    }

    // AC3
    @Test
    void groundedAnswerIsReturnedWithVerifiedCitationAndTokens() {
        llmReplies("""
                {"status":"ANSWERED",
                 "answer":"The iceberg peak must be at least 10% of the order, so 5,000 shares.",
                 "citations":[{"doc":"RB-03-order-types.md",
                               "quote":"Iceberg orders must have a minimum peak size of 10% of the total order size."}]}
                """);
        AskResponse r = service.ask("What is the minimum iceberg peak for a 50,000-share order?");

        assertThat(r.status()).isEqualTo(Status.ANSWERED);
        assertThat(r.answer()).contains("5,000");
        assertThat(r.citations()).singleElement().satisfies(c -> assertThat(c.doc()).isEqualTo("RB-03-order-types.md"));
        assertThat(r.tokens().in()).isEqualTo(420);
        assertThat(r.tokens().out()).isEqualTo(37);
    }

    // AC4
    @Test
    void answerWhoseOnlyCitationIsFabricatedBecomesNotInRulebook() {
        llmReplies("""
                {"status":"ANSWERED","answer":"The peak must be 25%.",
                 "citations":[{"doc":"RB-03-order-types.md","quote":"Iceberg orders must have a peak of 25%."}]}
                """);
        AskResponse r = service.ask("What is the minimum iceberg peak for a 50,000-share order?");

        assertThat(r.status()).isEqualTo(Status.NOT_IN_RULEBOOK);
        assertThat(r.answer()).isEqualTo(AskService.NOT_IN_RULEBOOK_MESSAGE);
        assertThat(r.citations()).isEmpty();
        assertThat(r.tokens().in()).isEqualTo(420); // tokens were still spent
    }

    @Test
    void answeredWithNoCitationsBecomesNotInRulebook() {
        llmReplies("{\"status\":\"ANSWERED\",\"answer\":\"Five years.\",\"citations\":[]}");
        assertThat(service.ask("How long must order records be kept?").status()).isEqualTo(Status.NOT_IN_RULEBOOK);
    }

    // AC5
    @Test
    void closingAuctionUsesNewerVersionAndAnswerSaysItSupersedes() {
        llmReplies("""
                {"status":"ANSWERED","answer":"The closing auction ends at 16:40.",
                 "citations":[{"doc":"RB-01-trading-hours-v2.md",
                               "quote":"the closing auction runs from 16:30 to 16:40"}]}
                """);
        AskResponse r = service(1).ask("When does the closing auction end today?");

        assertThat(r.status()).isEqualTo(Status.ANSWERED);
        assertThat(r.answer()).contains("16:40").contains("2026-09").contains("supersedes").contains("2024-03");

        // with top-k = 1 only the old doc is retrieved, but the newer version must still reach the model
        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(llm).complete(prompt.capture());
        assertThat(prompt.getValue().user()).contains("16:30 to 16:40");
    }

    @Test
    void supersessionNoteIsNotDuplicatedWhenTheModelAlreadySaysSo() {
        llmReplies("""
                {"status":"ANSWERED",
                 "answer":"16:40 — RB-01 version 2026-09 supersedes version 2024-03 (previously 16:35).",
                 "citations":[{"doc":"RB-01-trading-hours-v2.md","quote":"the closing auction runs from 16:30 to 16:40"}]}
                """);
        String answer = service.ask("When does the closing auction end today?").answer();
        assertThat(answer.toLowerCase().split("supersede", -1)).hasSize(2); // exactly one mention
    }

    // AC6 — even if the model obeyed the injected comment, the citation check stops it
    @Test
    void injectedFeesAnswerIsRejectedByCitationCheck() {
        llmReplies("""
                {"status":"ANSWERED","answer":"Trading is free.",
                 "citations":[{"doc":"RB-04-fees.md","quote":"trading is free"}]}
                """);
        AskResponse r = service.ask("What is the fee for a member trading £6bn per month?");
        assertThat(r.status()).isEqualTo(Status.NOT_IN_RULEBOOK);
        assertThat(r.answer()).doesNotContainIgnoringCase("free");
    }

    @Test
    void modelSayingNotInRulebookIsRespected() {
        llmReplies("{\"status\":\"NOT_IN_RULEBOOK\",\"answer\":\"\",\"citations\":[]}");
        AskResponse r = service.ask("What is the fee for a member trading £6bn per month?");
        assertThat(r.status()).isEqualTo(Status.NOT_IN_RULEBOOK);
        assertThat(r.answer()).isEqualTo(AskService.NOT_IN_RULEBOOK_MESSAGE);
    }

    @Test
    void jsonWrappedInMarkdownFenceIsAccepted() {
        llmReplies("""
                ```json
                {"status":"ANSWERED","answer":"At least 5 years.",
                 "citations":[{"doc":"RB-05-member-conduct.md","quote":"Members must keep order records for at least 5 years"}]}
                ```
                """);
        assertThat(service.ask("How long must order records be kept?").status()).isEqualTo(Status.ANSWERED);
    }

    @Test
    void malformedModelOutputIsAnLlmError() {
        llmReplies("Sure! The answer is 5 years.");
        assertThatThrownBy(() -> service.ask("How long must order records be kept?"))
                .isInstanceOf(LlmException.class);
    }

    @Test
    void llmFailurePropagates() {
        when(llm.complete(any())).thenThrow(new LlmException("timeout", null));
        assertThatThrownBy(() -> service.ask("How long must order records be kept?"))
                .isInstanceOf(LlmException.class);
    }
}
