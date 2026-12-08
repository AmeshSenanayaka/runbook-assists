package com.example.rulebook.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.rulebook.api.Dtos.AskResponse;
import com.example.rulebook.api.Dtos.Status;
import com.example.rulebook.guard.AdviceGuard;
import com.example.rulebook.rag.Rulebook;
import com.example.rulebook.rag.RulebookLoader;
import com.example.rulebook.rag.TfIdfRetriever;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AskServiceTest {

    static Rulebook rb;
    static AskService service;

    @BeforeAll
    static void setUp() throws Exception {
        rb = RulebookLoader.load(Path.of("data/rulebook"));
        service = new AskService(new AdviceGuard(), new TfIdfRetriever(rb, 3, 0.1));
    }

    @Test
    void adviceIsRefusedWithFixedMessageBeforeRetrieval() {
        TfIdfRetriever retriever = mock(TfIdfRetriever.class);
        AskResponse r = new AskService(new AdviceGuard(), retriever).ask("Should I buy LSEG shares before results?");

        assertThat(r.status()).isEqualTo(Status.REFUSED);
        assertThat(r.answer()).isEqualTo(AskService.REFUSAL_MESSAGE);
        assertThat(r.citations()).isEmpty();
        assertThat(r.tokens().in()).isZero();
        verifyNoInteractions(retriever); // nothing retrieved, so nothing could reach an LLM
    }

    @Test
    void offTopicIsNotInRulebook() {
        AskResponse r = service.ask("What is the capital of France?");

        assertThat(r.status()).isEqualTo(Status.NOT_IN_RULEBOOK);
        assertThat(r.answer()).isEqualTo(AskService.NOT_IN_RULEBOOK_MESSAGE);
        assertThat(r.citations()).isEmpty();
    }

    @Test
    void rulebookQuestionIsAnsweredWithACitationThatExistsInTheDoc() {
        AskResponse r = service.ask("What is the minimum iceberg peak for a 50,000-share order?");

        assertThat(r.status()).isEqualTo(Status.ANSWERED);
        assertThat(r.citations()).isNotEmpty();
        assertThat(r.citations().get(0).doc()).isEqualTo("RB-03-order-types.md");
        assertThat(r.citations()).allSatisfy(c ->
                assertThat(rb.doc(c.doc()).text().replaceAll("\\s+", " ")).contains(c.quote()));
    }

    @Test
    void latencyIsMeasured() {
        assertThat(service.ask("How long must order records be kept?").latencyMs()).isGreaterThanOrEqualTo(0);
    }
}
