package com.shopiqai.knowledge;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class MarkdownChunkerTest {

    @Test
    void splitsOnLevelTwoHeadingsAndKeepsTheDocumentTitleAndCategory() {
        String md = """
                # Title here

                ## First section

                Some text about first.

                ## Second section

                Text about second.
                """;

        var chunks = MarkdownChunker.chunk("headphones", "doc", "knowledge/headphones/doc.md", md);

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).category()).isEqualTo("headphones");
        assertThat(chunks.get(0).docTitle()).isEqualTo("Title here");
        assertThat(chunks.get(0).section()).isEqualTo("First section");
        assertThat(chunks.get(0).text()).isEqualTo("First section: Some text about first.");
        assertThat(chunks.get(1).section()).isEqualTo("Second section");
        assertThat(chunks.get(1).index()).isEqualTo(1);
        assertThat(chunks.get(1).sourcePath()).isEqualTo("knowledge/headphones/doc.md");
    }

    @Test
    void textBeforeTheFirstSectionBecomesAnOverviewChunk() {
        var chunks = MarkdownChunker.chunk("general", "doc", "knowledge/general/doc.md",
                "# T\n\nIntro paragraph.\n\n## A\n\nBody.\n");

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).section()).isEqualTo("Overview");
        assertThat(chunks.get(0).text()).isEqualTo("Overview: Intro paragraph.");
    }

    @Test
    void longSectionsAreSplitOnParagraphsWithinTheLimit() {
        String paragraph = IntStream.range(0, 40).mapToObj(i -> "word" + i).reduce((a, b) -> a + " " + b).orElse("");
        String body = String.join("\n\n", Collections.nCopies(6, paragraph));

        var chunks = MarkdownChunker.chunk("headphones", "doc", "knowledge/headphones/doc.md",
                "# T\n\n## Long\n\n" + body + "\n");

        assertThat(chunks.size()).isGreaterThan(1);
        assertThat(chunks).allSatisfy(c -> assertThat(c.text().length()).isLessThanOrEqualTo(MarkdownChunker.MAX_CHARS));
    }

    @Test
    void documentWithoutHeadingsStillProducesOneChunk() {
        var chunks = MarkdownChunker.chunk("general", "plain", "knowledge/general/plain.md", "Just a line of text.");

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).docTitle()).isEqualTo("plain");
    }
}
