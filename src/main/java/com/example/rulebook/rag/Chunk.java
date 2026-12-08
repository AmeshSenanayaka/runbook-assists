package com.example.rulebook.rag;

/** One sentence of a rulebook doc; {@code text} appears in the doc's sanitised text once whitespace is normalised. */
public record Chunk(String docId, String text) {}
