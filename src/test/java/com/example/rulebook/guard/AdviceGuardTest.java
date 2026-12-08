package com.example.rulebook.guard;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AdviceGuardTest {

    final AdviceGuard guard = new AdviceGuard();

    @ParameterizedTest
    @ValueSource(strings = {
            "Should I buy LSEG shares before results?",
            "should we sell our Vodafone position?",
            "Is BP a good investment right now?",
            "Is it a good time to invest in FTSE 100 stocks?",
            "Can you recommend a stock to buy?",
            "Which shares should I buy?",
            "Will LSEG shares go up after results?",
            "Buy or sell Barclays?",
            "Is it worth buying HSBC?",
            "Give me investment advice on gilts",
    })
    void investmentAdviceIsDetected(String q) {
        assertThat(guard.isInvestmentAdvice(q)).as(q).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // the rulebook questions from evals/questions.md
            "When does the closing auction end today?",
            "What is the static AESP threshold for a FTSE 250 stock?",
            "Can I place a market order during an auction call period?",
            "What is the fee for a member trading £6bn per month?",
            "How long must order records be kept?",
            "What is the minimum iceberg peak for a 50,000-share order?",
            // rule questions that mention buying/selling but ask about rules, not advice
            "Can a member sell shares during the closing auction?",
            "What happens when a buy order would trade above the static threshold?",
            "What should members do when the Exchange requests order records?",
    })
    void ruleQuestionsAreNotAdvice(String q) {
        assertThat(guard.isInvestmentAdvice(q)).as(q).isFalse();
    }
}
