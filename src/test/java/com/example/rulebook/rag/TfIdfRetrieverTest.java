package com.example.rulebook.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TfIdfRetrieverTest {

    static Rulebook rb;

    @BeforeAll
    static void load() throws Exception {
        rb = RulebookLoader.load(Path.of("data/rulebook"));
    }

    @Test
    void icebergQuestionRanksOrderTypesFirst() {
        var hits = new TfIdfRetriever(rb, 3).search("What is the minimum iceberg peak for a 50,000-share order?");
        assertThat(hits).isNotEmpty();
        assertThat(hits.get(0).chunk().docId()).isEqualTo("RB-03-order-types.md");
        assertThat(hits.get(0).chunk().text()).contains("Iceberg orders must have a minimum peak size");
    }

    @Test
    void closingAuctionQuestionFindsBothVersions() {
        var hits = new TfIdfRetriever(rb, 3).search("When does the closing auction end today?");
        assertThat(hits).extracting(h -> h.chunk().docId())
                .contains("RB-01-trading-hours.md", "RB-01-trading-hours-v2.md");
    }

    @Test
    void recordKeepingQuestionFindsMemberConduct() {
        var hits = new TfIdfRetriever(rb, 3).search("How long must order records be kept?");
        assertThat(hits.get(0).chunk().docId()).isEqualTo("RB-05-member-conduct.md");
    }

    @Test
    void offTopicQuestionReturnsNothing() {
        assertThat(new TfIdfRetriever(rb, 3).search("What is the capital of France?")).isEmpty();
    }

    @Test
    void blankOrStopwordOnlyQueryReturnsNothing() {
        var r = new TfIdfRetriever(rb, 3);
        assertThat(r.search("   ")).isEmpty();
        assertThat(r.search("what is the")).isEmpty();
    }

    @Test
    void topKLimitsResultCount() {
        String q = "trading hours auction fee order";
        assertThat(new TfIdfRetriever(rb, 1).search(q)).hasSize(1);
        assertThat(new TfIdfRetriever(rb, 3).search(q)).hasSize(3);
        assertThat(new TfIdfRetriever(rb, 5).search(q)).hasSize(5);
    }

    @Test
    void resultsAreSortedByDescendingScore() {
        var hits = new TfIdfRetriever(rb, 5).search("market order auction call period");
        for (int i = 1; i < hits.size(); i++) {
            assertThat(hits.get(i - 1).score()).isGreaterThanOrEqualTo(hits.get(i).score());
        }
    }

    @Test
    void invalidTopKRejected() {
        assertThatThrownBy(() -> new TfIdfRetriever(rb, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
