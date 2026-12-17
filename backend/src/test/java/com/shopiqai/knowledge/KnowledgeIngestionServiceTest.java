package com.shopiqai.knowledge;

import com.shopiqai.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KnowledgeIngestionServiceTest {

    @TempDir
    Path tempDir;

    private VectorStore store() {
        return SimpleVectorStore.builder(new LocalHashingEmbeddingModel(1536)).build();
    }

    private KnowledgeIngestionService ingestion(VectorStore store) {
        var properties = new AppProperties(tempDir.toString(), null, null, null, null, null, null);
        return new KnowledgeIngestionService(store, properties);
    }

    private void writeGuides() throws Exception {
        Path headphones = Files.createDirectories(tempDir.resolve("knowledge/headphones"));
        Files.writeString(headphones.resolve("anc.md"), """
                # ANC

                Active noise cancelling reduces steady background noise such as engines and fans.

                ## Limits

                It does little against sudden sounds such as voices.
                """);
        Path general = Files.createDirectories(tempDir.resolve("knowledge/general"));
        Files.writeString(general.resolve("battery.md"), """
                # Battery

                Battery life is quoted under test conditions and varies with volume.
                """);
    }

    @Test
    void ingestingTheSameFoldersTwiceKeepsCountsAndStoresNoDuplicates() throws Exception {
        writeGuides();
        VectorStore store = store();
        var ingestion = ingestion(store);

        var first = ingestion.ingestAll();
        var second = ingestion.ingestAll();

        assertThat(first.documents()).isEqualTo(2);
        assertThat(first.chunks()).isPositive();
        assertThat(second).isEqualTo(first);

        List<Document> stored = store.similaritySearch(
                SearchRequest.builder().query("battery noise").topK(100).build());
        assertThat(stored).hasSize(first.chunks());
        assertThat(stored).extracting(Document::getId).doesNotHaveDuplicates();
        assertThat(stored.stream().map(d -> d.getMetadata().get("doc_id")).distinct())
                .containsExactlyInAnyOrder("anc", "battery");
    }

    @Test
    void eachChunkCarriesTheCategoryOfItsFolderAndAFolderPathCitation() throws Exception {
        writeGuides();
        VectorStore store = store();
        ingestion(store).ingestAll();

        List<Document> stored = store.similaritySearch(
                SearchRequest.builder().query("battery noise").topK(100).build());

        assertThat(stored).filteredOn(d -> d.getMetadata().get("doc_id").equals("anc"))
                .allSatisfy(d -> {
                    assertThat(d.getMetadata().get("category")).isEqualTo("headphones");
                    assertThat(d.getMetadata().get("source_path")).isEqualTo("knowledge/headphones/anc.md");
                });
        assertThat(stored).filteredOn(d -> d.getMetadata().get("doc_id").equals("battery"))
                .allSatisfy(d -> assertThat(d.getMetadata().get("category")).isEqualTo("general"));
    }

    @Test
    void twoGuidesWithTheSameFileNameInDifferentFoldersAreRefused() throws Exception {
        writeGuides();
        Path speakers = Files.createDirectories(tempDir.resolve("knowledge/speakers"));
        Files.writeString(speakers.resolve("anc.md"), "# Other\n\nSomething else.\n");

        assertThatThrownBy(() -> ingestion(store()).ingestAll())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'anc.md' is in both");
    }

    @Test
    void aGuideOutsideAnyCategoryFolderIsRefused() throws Exception {
        writeGuides();
        Files.writeString(tempDir.resolve("knowledge/loose.md"), "# Loose\n\nNo category folder.\n");

        assertThatThrownBy(() -> ingestion(store()).ingestAll())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must sit in a category folder");
    }
}
