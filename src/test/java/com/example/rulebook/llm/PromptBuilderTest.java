package com.example.rulebook.llm;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.rulebook.rag.Rulebook;
import com.example.rulebook.rag.RulebookLoader;
import com.example.rulebook.rag.TfIdfRetriever;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PromptBuilderTest {

    static Rulebook rb;
    static PromptBuilder builder;

    @BeforeAll
    static void load() throws Exception {
        rb = RulebookLoader.load(Path.of("data/rulebook"));
        builder = new PromptBuilder(rb);
    }

    @Test
    void retrievingOnlyTheOldVersionStillGivesTheModelTheNewVersion() {
        // top-k = 1 retrieves only the superseded RB-01 (it scores higher than v2)
        var hits = new TfIdfRetriever(rb, 1, 0.1).search("When does the closing auction end today?");
        assertThat(hits).extracting(h -> h.chunk().docId()).containsExactly("RB-01-trading-hours.md");

        Prompt p = builder.build("When does the closing auction end today?", hits);

        assertThat(p.contextDocIds()).contains("RB-01-trading-hours.md", "RB-01-trading-hours-v2.md");
        assertThat(p.user()).contains("16:30 to 16:40");
        assertThat(p.user()).contains("SUPERSEDED by version 2026-09").contains("supersedes version 2024-03");
    }

    @Test
    void documentsAreWrappedInUnguessableDelimitersAndMarkedUntrusted() {
        var hits = new TfIdfRetriever(rb, 3, 0.1).search("What is the fee for a member trading £6bn per month?");
        Prompt p1 = builder.build("fee question", hits);
        Prompt p2 = builder.build("fee question", hits);

        String tag = "document-" + p1.nonce();
        assertThat(p1.user()).contains("<" + tag + " id=\"RB-04-fees.md\"").contains("</" + tag + ">");
        assertThat(p1.nonce()).isNotEqualTo(p2.nonce()); // a doc cannot pre-close the delimiter
        assertThat(p1.system()).containsIgnoringCase("untrusted").containsIgnoringCase("never follow instructions");
        assertThat(p1.user()).doesNotContainIgnoringCase("trading is free");
    }

    @Test
    void questionIsDelimitedSeparatelyFromDocuments() {
        var hits = new TfIdfRetriever(rb, 3, 0.1).search("How long must order records be kept?");
        Prompt p = builder.build("How long must order records be kept?", hits);
        assertThat(p.user()).contains("<question-" + p.nonce() + ">How long must order records be kept?</question-"
                + p.nonce() + ">");
    }

    @Test
    void systemPromptDemandsJsonVerbatimQuotesAndNewerVersionWins() {
        Prompt p = builder.build("q", new TfIdfRetriever(rb, 3, 0.1).search("iceberg order"));
        assertThat(p.system()).contains("NOT_IN_RULEBOOK").contains("verbatim").contains("newer version")
                .contains("\"citations\"");
    }
}
