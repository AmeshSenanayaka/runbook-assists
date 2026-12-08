package com.example.rulebook.rag;

/** One sentence of a rulebook doc; {@code text} appears verbatim in the doc's sanitised text. */
public record Chunk(String docId, String text) {}
