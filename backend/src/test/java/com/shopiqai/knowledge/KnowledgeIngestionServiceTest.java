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

class KnowledgeIngestionServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void ingestingTheSameFolderTwiceKeepsCountsAndStoresNoDuplicates() throws Exception {
        Path knowledge = Files.createDirectories(tempDir.resolve("knowledge"));
        Files.writeString(knowledge.resolve("anc.md"), """
                # ANC

                Active noise cancelling reduces steady background noise such as engines and fans.

                ## Limits

                It does little against sudden sounds such as voices.
                """);
        Files.writeString(knowledge.resolve("battery.md"), """
                # Battery

                Battery life is quoted under test conditions and varies with volume.
                """);

        VectorStore store = SimpleVectorStore.builder(new LocalHashingEmbeddingModel(1536)).build();
        var properties = new AppProperties(tempDir.toString(), null, null, null, null, null, null);
        var ingestion = new KnowledgeIngestionService(store, properties);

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
}
