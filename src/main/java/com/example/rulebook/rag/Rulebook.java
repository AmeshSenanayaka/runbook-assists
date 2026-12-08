package com.example.rulebook.rag;

import java.util.List;

/** Immutable, loaded-once view of the rulebook: docs plus their sentence chunks. */
public record Rulebook(List<RulebookDoc> docs, List<Chunk> chunks) {

    public Rulebook {
        docs = List.copyOf(docs);
        chunks = List.copyOf(chunks);
    }

    /** Returns the doc with this file name, or null. Linear scan is fine for a handful of docs. */
    public RulebookDoc doc(String id) {
        return docs.stream().filter(d -> d.id().equals(id)).findFirst().orElse(null);
    }
}
