package com.example.rulebook.rag;

/**
 * One rulebook file after sanitising.
 *
 * @param id           file name, e.g. "RB-03-order-types.md" (used in citations)
 * @param ruleId       rule family, e.g. "RB-01" (versions of the same rule share it)
 * @param title        header line without the leading "#"
 * @param version      e.g. "2026-09", or null if the doc has no version
 * @param supersedes   version this doc replaces, or null
 * @param supersededBy version of the newer doc that replaces this one, or null if current
 * @param text         sanitised full text (HTML comments removed)
 */
public record RulebookDoc(
        String id, String ruleId, String title, String version, String supersedes, String supersededBy, String text) {

    public boolean isSuperseded() {
        return supersededBy != null;
    }
}
