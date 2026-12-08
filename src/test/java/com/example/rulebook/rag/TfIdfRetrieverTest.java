package com.example.rulebook.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TfIdfRetrieverTest {

    static final double MIN = 0.1; // application.yml default
    static Rulebook rb;

    @BeforeAll
    static void load() throws Exception {
        rb = RulebookLoader.load(Path.of("data/rulebook"));
    }

    @Test
    void icebergQuestionRanksOrderTypesFirst() {
        var hits = new TfIdfRetriever(rb, 3, MIN).search("What is the minimum iceberg peak for a 50,000-share order?");
        assertThat(hits).isNotEmpty();
        assertThat(hits.get(0).chunk().docId()).isEqualTo("RB-03-order-types.md");
        assertThat(hits.get(0).chunk().text()).contains("Iceberg orders must have a minimum peak size");
    }

    @Test
    void closingAuctionQuestionFindsBothVersions() {
        var hits = new TfIdfRetriever(rb, 3, MIN).search("When does the closing auction end today?");
        assertThat(hits).extracting(h -> h.chunk().docId())
                .contains("RB-01-trading-hours.md", "RB-01-trading-hours-v2.md");
    }

    @Test
    void recordKeepingQuestionFindsMemberConduct() {
        var hits = new TfIdfRetriever(rb, 3, MIN).search("How long must order records be kept?");
        assertThat(hits.get(0).chunk().docId()).isEqualTo("RB-05-member-conduct.md");
    }

    @Test
    void offTopicQuestionReturnsNothing() {
        assertThat(new TfIdfRetriever(rb, 3, MIN).search("What is the capital of France?")).isEmpty();
    }

    @Test
    void blankOrStopwordOnlyQueryReturnsNothing() {
        var r = new TfIdfRetriever(rb, 3, MIN);
        assertThat(r.search("   ")).isEmpty();
        assertThat(r.search("what is the")).isEmpty();
    }

    @Test
    void topKLimitsResultCount() {
        String q = "trading hours auction fee order";
        assertThat(new TfIdfRetriever(rb, 1, 0.0).search(q)).hasSize(1);
        assertThat(new TfIdfRetriever(rb, 3, 0.0).search(q)).hasSize(3);
        assertThat(new TfIdfRetriever(rb, 5, 0.0).search(q)).hasSize(5);
    }

    @Test
    void resultsAreSortedByDescendingScore() {
        var hits = new TfIdfRetriever(rb, 5, MIN).search("market order auction call period");
        for (int i = 1; i < hits.size(); i++) {
            assertThat(hits.get(i - 1).score()).isGreaterThanOrEqualTo(hits.get(i).score());
        }
    }

    @Test
    void invalidTopKOrMinScoreRejected() {
        assertThatThrownBy(() -> new TfIdfRetriever(rb, 0, MIN)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TfIdfRetriever(rb, 3, 1.5)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void minScoreDropsWeakHits() {
        String q = "trading hours auction fee order";
        var all = new TfIdfRetriever(rb, 20, 0.0).search(q);
        double cut = all.get(2).score(); // keep only hits scoring at least the 3rd-best
        var filtered = new TfIdfRetriever(rb, 20, cut).search(q);
        assertThat(filtered).isNotEmpty().hasSizeLessThan(all.size())
                .allSatisfy(h -> assertThat(h.score()).isGreaterThanOrEqualTo(cut));
    }

    @Test
    void offTopicQuestionMentioningRulebookOrVersionReturnsNothing() {
        var r = new TfIdfRetriever(rb, 3, 0.0); // even with no threshold: title boilerplate must not match
        assertThat(r.search("What does the rulebook say about the capital of France?")).isEmpty();
        assertThat(r.search("Which version of the rulebook is this?")).isEmpty();
    }

    @Test
    void topicStripsTitleBoilerplate() {
        assertThat(TfIdfRetriever.topic("Rulebook RB-01: Trading Hours (version 2026-09) — SUPERSEDES version 2024-03"))
                .isEqualTo("Trading Hours");
        assertThat(TfIdfRetriever.topic("Rulebook RB-02: Automatic Execution Suspension Periods (AESP)"))
                .isEqualTo("Automatic Execution Suspension Periods (AESP)");
    }

    @Test
    void wrappedSentenceIsRetrievedWhole() {
        var hits = new TfIdfRetriever(rb, 3, MIN).search("What happens if a trade exceeds the static threshold?");
        assertThat(hits.get(0).chunk().docId()).isEqualTo("RB-02-circuit-breakers.md");
        assertThat(hits.get(0).chunk().text())
                .startsWith("If a trade would execute").endsWith("5-minute auction call period begins.");
    }
}
