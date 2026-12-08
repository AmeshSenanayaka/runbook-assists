package com.example.rulebook.rag;

import com.example.rulebook.api.Dtos.Citation;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Keeps only citations whose quote really exists in the named document.
 *
 * <p>Checked against the <em>sanitised</em> text, so a quote from a stripped injection comment fails.
 * A citation must also name a doc that was in the prompt, and be long enough to be meaningful.
 * Matching ignores whitespace differences only — everything else must be verbatim.
 */
@Component
public class CitationVerifier {

    /** Shorter quotes ("orders", "10%") are too generic to prove anything. */
    static final int MIN_QUOTE_CHARS = 12;
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final Rulebook rulebook;

    public CitationVerifier(Rulebook rulebook) {
        this.rulebook = rulebook;
    }

    /** Returns the valid citations (whitespace-normalised, de-duplicated, original order). */
    public List<Citation> verify(List<Citation> citations, Set<String> contextDocIds) {
        Set<Citation> valid = new LinkedHashSet<>();
        for (Citation c : citations == null ? List.<Citation>of() : citations) {
            if (c == null || c.doc() == null || c.quote() == null || !contextDocIds.contains(c.doc())) {
                continue;
            }
            RulebookDoc doc = rulebook.doc(c.doc());
            String quote = normalise(c.quote());
            if (doc != null && quote.length() >= MIN_QUOTE_CHARS && normalise(doc.text()).contains(quote)) {
                valid.add(new Citation(c.doc(), quote));
            }
        }
        return new ArrayList<>(valid);
    }

    private static String normalise(String s) {
        return WHITESPACE.matcher(s).replaceAll(" ").strip();
    }
}
