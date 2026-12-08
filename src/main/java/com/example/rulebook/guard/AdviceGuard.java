package com.example.rulebook.guard;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Detects requests for investment advice so they are refused before retrieval or any LLM call.
 *
 * <p>Deterministic on purpose: a refusal must not depend on the model, and it is easy to audit.
 * Patterns target the *advice-seeking* phrasing ("should I buy", "good investment", "recommend a stock"),
 * not trading words alone, so rule questions like "Can a member sell shares during the auction?" still pass.
 */
@Component
public class AdviceGuard {

    private static final List<Pattern> ADVICE = List.of(
            "\\bshould\\s+(i|we)\\s+(buy|sell|hold|short|invest|purchase)\\b",
            "\\b(good|bad|great|smart)\\s+(investment|time\\s+to\\s+(buy|sell|invest))\\b",
            "\\b(recommend|suggest|tip)\\w*\\b.*\\b(stocks?|shares?|bonds?|funds?|etfs?|buy|sell|invest)\\b",
            "\\b(will|going\\s+to)\\b.*\\b(go\\s+up|go\\s+down|rise|fall|drop|rally|crash|outperform)\\b",
            "\\bbuy\\s+or\\s+sell\\b",
            "\\bworth\\s+(buying|selling|investing)\\b",
            "\\binvestment\\s+advice\\b"
    ).stream().map(p -> Pattern.compile(p, Pattern.CASE_INSENSITIVE)).toList();

    public boolean isInvestmentAdvice(String question) {
        return ADVICE.stream().anyMatch(p -> p.matcher(question).find());
    }
}
