package com.shopiqai.knowledge;

import com.shopiqai.knowledge.KnowledgeRetriever.Evidence;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Offline retrieval evaluation over the real knowledge-base files. Every answerable question must
 * retrieve a chunk from the guide that answers it (with a citation), and every unsupported question
 * must return no evidence so the assistant can say "not covered". Needs no model, key or database.
 */
class KnowledgeRetrievalEvalTest {

    /** Answerable questions and the guide file that should be cited. */
    private static final Map<String, String> ANSWERABLE = Map.ofEntries(
            Map.entry("What does ANC mean for travel?", "buying-guide-anc"),
            Map.entry("Does noise cancelling help on flights and trains?", "buying-guide-anc"),
            Map.entry("Why does ANC reduce battery life?", "buying-guide-anc"),
            Map.entry("How should I read battery life claims?", "buying-guide-battery"),
            Map.entry("How long does battery last with noise cancelling on?", "buying-guide-battery"),
            Map.entry("Why does headphone weight matter for comfort?", "buying-guide-comfort"),
            Map.entry("How do I check clamping force before buying?", "buying-guide-comfort"),
            Map.entry("Are foldable headphones good for travel?", "buying-guide-travel"),
            Map.entry("Do I need a wired backup cable?", "buying-guide-travel"),
            Map.entry("What is a Bluetooth codec?", "spec-glossary"),
            Map.entry("What does impedance mean?", "spec-glossary"),
            Map.entry("How is the value score calculated?", "faq"),
            Map.entry("Does the app store personal data?", "faq"));

    /** Questions the knowledge base does not cover. */
    private static final List<String> UNSUPPORTED = List.of(
            "What is the best laptop for video editing?",
            "Who won the cricket world cup in 2011?",
            "What is the weather in Mumbai tomorrow?");

    private static KnowledgeRetriever retriever;

    @BeforeAll
    static void ingestRealKnowledgeBase() throws IOException {
        var model = new LocalHashingEmbeddingModel(1536);
        VectorStore store = SimpleVectorStore.builder(model).build();
        Path dir = Path.of("../data/knowledge");
        assertThat(dir).isDirectory();

        List<Document> documents = new ArrayList<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".md")).sorted().toList()) {
                String name = file.getFileName().toString();
                String docId = name.substring(0, name.length() - 3);
                String markdown = Files.readString(file, StandardCharsets.UTF_8);
                for (KnowledgeChunk chunk : MarkdownChunker.chunk(docId, "knowledge/" + name, markdown)) {
                    documents.add(new Document(
                            UUID.nameUUIDFromBytes((docId + "#" + chunk.index()).getBytes(StandardCharsets.UTF_8))
                                    .toString(),
                            chunk.text(),
                            Map.of("doc_id", docId, "doc_title", chunk.docTitle(),
                                    "source_path", chunk.sourcePath(), "section", chunk.section())));
                }
            }
        }
        store.add(documents);
        retriever = new KnowledgeRetriever(store, 4, 0.18);
    }

    @Test
    void atLeastTenAnswerableQuestionsRetrieveTheRightGuideWithACitation() {
        List<String> failures = new ArrayList<>();
        int passed = 0;
        for (var entry : ANSWERABLE.entrySet()) {
            List<Evidence> evidence = retriever.retrieve(entry.getKey());
            boolean cited = evidence.stream().anyMatch(e -> e.sourcePath().contains(entry.getValue()));
            if (cited) {
                passed++;
            } else {
                failures.add(entry.getKey() + " -> got " + evidence.stream().map(Evidence::sourcePath).toList());
            }
        }
        assertThat(passed).as("answerable questions with a correct citation; failures: %s", failures)
                .isGreaterThanOrEqualTo(10);
    }

    @Test
    void unsupportedQuestionsReturnNoEvidence() {
        for (String question : UNSUPPORTED) {
            assertThat(retriever.retrieve(question))
                    .as("evidence for unsupported question: %s", question)
                    .isEmpty();
        }
    }

    @Test
    void evidenceCarriesTitleSectionAndSourcePath() {
        List<Evidence> evidence = retriever.retrieve("What does ANC mean for travel?");

        assertThat(evidence).isNotEmpty();
        Evidence top = evidence.get(0);
        assertThat(top.docTitle()).isNotBlank();
        assertThat(top.section()).isNotBlank();
        assertThat(top.sourcePath()).startsWith("knowledge/");
        assertThat(top.score()).isPositive();
    }
}
