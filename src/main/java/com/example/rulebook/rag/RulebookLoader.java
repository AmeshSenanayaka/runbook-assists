package com.example.rulebook.rag;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Loads rulebook markdown files, treating them as untrusted input:
 * HTML comments (a common place to hide instructions aimed at AI assistants) are stripped,
 * and version / SUPERSEDES metadata is parsed from the header so newer versions can win.
 */
public final class RulebookLoader {

    /** Matches a comment, including one that is never closed (runs to end of input). */
    private static final Pattern HTML_COMMENT = Pattern.compile("<!--.*?(-->|\\z)", Pattern.DOTALL);
    private static final Pattern RULE_ID = Pattern.compile("\\b(RB-\\d+)\\b");
    private static final Pattern VERSION = Pattern.compile("\\(version\\s+([\\w-]+)\\)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SUPERSEDES =
            Pattern.compile("SUPERSEDES\\s+version\\s+([\\w-]+)", Pattern.CASE_INSENSITIVE);
    /** Split after . ! ? when followed by whitespace and a capital — keeps "0.45" and "£0.10" intact. */
    private static final Pattern SENTENCE_BREAK = Pattern.compile("(?<=[.!?])\\s+(?=[A-Z])");
    private static final Pattern PARAGRAPH_BREAK = Pattern.compile("\\n\\s*\\n");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private RulebookLoader() {}

    public static Rulebook load(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            throw new IllegalStateException("Rulebook directory not found: " + dir.toAbsolutePath());
        }
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) {
            files = s.filter(p -> p.getFileName().toString().endsWith(".md")).sorted().toList();
        }
        if (files.isEmpty()) {
            throw new IllegalStateException("Rulebook directory has no .md files: " + dir.toAbsolutePath());
        }

        List<RulebookDoc> parsed = new ArrayList<>();
        for (Path f : files) {
            parsed.add(parse(f.getFileName().toString(), Files.readString(f, StandardCharsets.UTF_8)));
        }
        List<RulebookDoc> docs = parsed.stream().map(d -> withSupersededBy(d, parsed)).toList();

        List<Chunk> chunks = new ArrayList<>();
        for (RulebookDoc d : docs) {
            chunks.addAll(chunk(d));
        }
        return new Rulebook(docs, chunks);
    }

    /** Removes HTML comments (terminated or not) and trims. */
    static String sanitise(String raw) {
        return HTML_COMMENT.matcher(raw.replace("\r\n", "\n")).replaceAll("").strip();
    }

    private static RulebookDoc parse(String id, String raw) {
        String text = sanitise(raw);
        String header = text.lines().filter(l -> l.startsWith("#")).findFirst().orElse("");
        String title = header.replaceFirst("^#+\\s*", "");
        return new RulebookDoc(id, firstGroup(RULE_ID, header, id), title,
                firstGroup(VERSION, header, null), firstGroup(SUPERSEDES, header, null), null, text);
    }

    /** Marks a doc as superseded if another doc of the same rule declares it SUPERSEDES this version. */
    private static RulebookDoc withSupersededBy(RulebookDoc d, List<RulebookDoc> all) {
        if (d.version() == null) {
            return d;
        }
        return all.stream()
                .filter(o -> o != d && d.ruleId().equals(o.ruleId()) && d.version().equals(o.supersedes()))
                .findFirst()
                .map(newer -> new RulebookDoc(d.id(), d.ruleId(), d.title(), d.version(), d.supersedes(),
                        newer.version(), d.text()))
                .orElse(d);
    }

    /**
     * One chunk per sentence of the body (the "#" title line is metadata, not a chunk).
     * Lines are joined into paragraphs first so a sentence wrapped over two lines stays one chunk;
     * chunk text therefore matches the doc only after whitespace normalisation.
     */
    private static List<Chunk> chunk(RulebookDoc d) {
        String body = d.text().lines().filter(l -> !l.strip().startsWith("#")).collect(Collectors.joining("\n"));
        return PARAGRAPH_BREAK.splitAsStream(body)
                .map(p -> WHITESPACE.matcher(p).replaceAll(" ").strip())
                .filter(p -> !p.isEmpty())
                .flatMap(SENTENCE_BREAK::splitAsStream)
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .map(s -> new Chunk(d.id(), s))
                .toList();
    }

    private static String firstGroup(Pattern p, String s, String fallback) {
        Matcher m = p.matcher(s);
        return m.find() ? m.group(1) : fallback;
    }
}
