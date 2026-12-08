package com.example.rulebook.rag;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * In-memory TF-IDF ranker (binary TF x smoothed IDF) with cosine similarity over sentence chunks.
 *
 * <p>Why not embeddings: the corpus is 6 short docs, so a keyword ranker is deterministic,
 * explainable to auditors, needs no extra model or network call, and keeps tests offline.
 * Each chunk is indexed with its doc title so topic words ("Fees", "Order Types") help ranking.
 */
public class TfIdfRetriever {

    public record ScoredChunk(Chunk chunk, double score) {}

    private static final Set<String> STOPWORDS = Set.of(
            "a", "an", "the", "is", "are", "was", "be", "of", "to", "for", "in", "on", "at", "by", "and", "or",
            "what", "when", "how", "which", "who", "does", "do", "can", "i", "my", "me", "we", "you", "it",
            "this", "that", "with", "from", "as", "if", "than", "there", "must", "should", "will", "today");

    private static final Pattern TITLE_BOILERPLATE = Pattern.compile(
            "^\\s*Rulebook\\s+RB-\\d+\\s*:|\\(version\\s+[\\w-]+\\)|—\\s*SUPERSEDES.*$", Pattern.CASE_INSENSITIVE);

    private final List<Chunk> chunks;
    private final List<Map<String, Double>> vectors = new ArrayList<>();
    private final Map<String, Double> idf = new HashMap<>();
    private final int topK;
    private final double minScore;

    /** @param minScore hits scoring below this (cosine, 0..1) are dropped — the "not in rulebook" threshold */
    public TfIdfRetriever(Rulebook rulebook, int topK, double minScore) {
        if (topK < 1) {
            throw new IllegalArgumentException("topK must be >= 1, was " + topK);
        }
        if (minScore < 0 || minScore > 1) {
            throw new IllegalArgumentException("minScore must be in [0,1], was " + minScore);
        }
        this.topK = topK;
        this.minScore = minScore;
        this.chunks = rulebook.chunks();

        List<Set<String>> chunkTerms = chunks.stream()
                .map(c -> tokenize(topic(rulebook.doc(c.docId()).title()) + " " + c.text()))
                .toList();
        Map<String, Integer> df = new HashMap<>();
        chunkTerms.forEach(terms -> terms.forEach(t -> df.merge(t, 1, Integer::sum)));
        int n = chunks.size();
        df.forEach((t, d) -> idf.put(t, Math.log((n + 1.0) / (d + 1.0)) + 1.0)); // smoothed idf
        chunkTerms.forEach(terms -> vectors.add(weigh(terms)));
    }

    public int topK() {
        return topK;
    }

    public double minScore() {
        return minScore;
    }

    /**
     * Topic words of a title, without the boilerplate every title shares
     * ("Rulebook RB-01:", "(version 2024-03)", "— SUPERSEDES ...") — otherwise any question
     * mentioning "rulebook" or "version" would score above zero against every chunk.
     */
    static String topic(String title) {
        return TITLE_BOILERPLATE.matcher(title).replaceAll(" ").strip();
    }

    /** Top-k chunks scoring at least minScore (and above zero), best first. Empty if nothing in the rulebook matches. */
    public List<ScoredChunk> search(String query) {
        Map<String, Double> q = weigh(tokenize(query));
        if (q.isEmpty()) {
            return List.of();
        }
        List<ScoredChunk> scored = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            double s = cosine(q, vectors.get(i));
            if (s > 0 && s >= minScore) {
                scored.add(new ScoredChunk(chunks.get(i), s));
            }
        }
        scored.sort(Comparator.comparingDouble(ScoredChunk::score).reversed());
        return List.copyOf(scored.subList(0, Math.min(topK, scored.size())));
    }

    /** Distinct normalised terms. A set = binary TF: chunks are single sentences, and the title
     *  prefix would otherwise double-count topic words like "order" in short RB-03 sentences. */
    static Set<String> tokenize(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(t -> !t.isEmpty() && !STOPWORDS.contains(t))
                .map(TfIdfRetriever::stem)
                .collect(Collectors.toSet());
    }

    /** Minimal plural stripping so "orders" matches "order" (no stemming library needed). */
    private static String stem(String t) {
        return t.length() > 3 && t.endsWith("s") && !t.endsWith("ss") ? t.substring(0, t.length() - 1) : t;
    }

    /** idf weight per term; query terms unknown to the corpus get no weight (they cannot match anything). */
    private Map<String, Double> weigh(Set<String> terms) {
        Map<String, Double> v = new HashMap<>();
        for (String t : terms) {
            Double w = idf.get(t);
            if (w != null) {
                v.put(t, w);
            }
        }
        return v;
    }

    private static double cosine(Map<String, Double> a, Map<String, Double> b) {
        double dot = 0;
        for (var e : a.entrySet()) {
            dot += e.getValue() * b.getOrDefault(e.getKey(), 0.0);
        }
        return dot == 0 ? 0 : dot / (norm(a) * norm(b));
    }

    private static double norm(Map<String, Double> v) {
        return Math.sqrt(v.values().stream().mapToDouble(x -> x * x).sum());
    }
}
