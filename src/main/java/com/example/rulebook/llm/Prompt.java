package com.example.rulebook.llm;

import java.util.Set;

/**
 * @param system        fixed instructions (trusted)
 * @param user          question + rulebook excerpts, each wrapped in per-request delimiters (untrusted content)
 * @param contextDocIds docs shown to the model — the only docs it may cite
 * @param nonce         random per request, used in the delimiter tags so a document cannot pre-close them
 */
public record Prompt(String system, String user, Set<String> contextDocIds, String nonce) {}
