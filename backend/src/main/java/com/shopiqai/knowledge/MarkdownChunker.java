package com.shopiqai.knowledge;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits a Markdown guide into citable chunks: one per paragraph, each prefixed with its section
 * heading. Small chunks keep similarity scores sharp, and the heading in the text lets a question
 * match the section it asks about. Pure function, no I/O.
 */
public final class MarkdownChunker {

    /** Longest chunk, in characters, before a long paragraph is split on sentences. */
    static final int MAX_CHARS = 900;

    private MarkdownChunker() {}

    public static List<KnowledgeChunk> chunk(String category, String docId, String sourcePath, String markdown) {
        String[] lines = markdown.replace("\r\n", "\n").split("\n", -1);

        String docTitle = docId;
        List<String[]> sections = new ArrayList<>(); // {heading, body}
        StringBuilder preamble = new StringBuilder();
        String currentHeading = null;
        StringBuilder current = null;

        for (String line : lines) {
            if (line.startsWith("# ") && currentHeading == null && current == null) {
                docTitle = line.substring(2).trim();
            } else if (line.startsWith("## ")) {
                if (current != null) {
                    sections.add(new String[] {currentHeading, current.toString()});
                } else if (!preamble.toString().isBlank()) {
                    sections.add(new String[] {"Overview", preamble.toString()});
                }
                currentHeading = line.substring(3).trim();
                current = new StringBuilder();
            } else if (current != null) {
                current.append(line).append('\n');
            } else {
                preamble.append(line).append('\n');
            }
        }
        if (current != null) {
            sections.add(new String[] {currentHeading, current.toString()});
        } else if (!preamble.toString().isBlank()) {
            sections.add(new String[] {"Overview", preamble.toString()});
        }

        List<KnowledgeChunk> chunks = new ArrayList<>();
        for (String[] section : sections) {
            for (String paragraph : section[1].split("\n\\s*\n")) {
                String body = paragraph.trim();
                if (body.isEmpty()) {
                    continue;
                }
                for (String part : splitLong(body)) {
                    String text = section[0] + ": " + part;
                    chunks.add(new KnowledgeChunk(category, docId, docTitle, sourcePath, section[0], text,
                            chunks.size()));
                }
            }
        }
        return chunks;
    }

    static List<String> splitLong(String paragraph) {
        if (paragraph.length() <= MAX_CHARS) {
            return List.of(paragraph);
        }
        List<String> parts = new ArrayList<>();
        StringBuilder buffer = new StringBuilder();
        for (String sentence : paragraph.split("(?<=[.!?])\\s+")) {
            if (buffer.length() > 0 && buffer.length() + sentence.length() > MAX_CHARS) {
                parts.add(buffer.toString());
                buffer.setLength(0);
            }
            if (buffer.length() > 0) {
                buffer.append(' ');
            }
            buffer.append(sentence);
        }
        if (buffer.length() > 0) {
            parts.add(buffer.toString());
        }
        return parts;
    }
}
