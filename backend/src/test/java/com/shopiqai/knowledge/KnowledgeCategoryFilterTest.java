package com.shopiqai.knowledge;

import com.shopiqai.config.AppProperties;
import com.shopiqai.knowledge.KnowledgeRetriever.Evidence;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Guides are retrieved by category: the category's own folder plus "general", or everything when none is given. */
class KnowledgeCategoryFilterTest {

    @TempDir
    Path tempDir;

    private KnowledgeRetriever retrieverAfterIngesting() throws Exception {
        Path headphones = Files.createDirectories(tempDir.resolve("knowledge/headphones"));
        Files.writeString(headphones.resolve("anc.md"), """
                # Headphone ANC

                Noise cancelling blocks steady engine hum on planes.
                """);
        Path speakers = Files.createDirectories(tempDir.resolve("knowledge/speakers"));
        Files.writeString(speakers.resolve("ports.md"), """
                # Speaker ports

                A bass reflex port lets the cabinet move air for deeper bass.
                """);
        Path general = Files.createDirectories(tempDir.resolve("knowledge/general"));
        Files.writeString(general.resolve("values.md"), """
                # Shared values

                Every value score is an estimate built from the listed data points.
                """);

        VectorStore store = SimpleVectorStore.builder(new LocalHashingEmbeddingModel(1536)).build();
        new KnowledgeIngestionService(store, new AppProperties(tempDir.toString(), null, null, null, null, null, null))
                .ingestAll();
        // A threshold of zero and a generous topK let every chunk through, so the assertions test the filter alone.
        return new KnowledgeRetriever(store, 50, 0.0);
    }

    private static List<String> categoriesOf(List<Evidence> evidence) {
        return evidence.stream().map(e -> e.sourcePath().split("/")[1]).distinct().sorted().toList();
    }

    @Test
    void aCategoryReturnsItsOwnGuidesAndTheGeneralOnes() throws Exception {
        var retriever = retrieverAfterIngesting();

        assertThat(categoriesOf(retriever.retrieve("bass reflex port", "speakers")))
                .containsExactly("general", "speakers");
        assertThat(categoriesOf(retriever.retrieve("noise cancelling", "headphones")))
                .containsExactly("general", "headphones");
    }

    @Test
    void aCategoryNeverReturnsAnotherCategorysGuide() throws Exception {
        var retriever = retrieverAfterIngesting();

        List<Evidence> speakerEvidence = retriever.retrieve("noise cancelling engine hum", "speakers");

        assertThat(speakerEvidence).isNotEmpty();
        assertThat(speakerEvidence).noneMatch(e -> e.sourcePath().contains("headphones/"));
    }

    @Test
    void noCategorySearchesEveryGuide() throws Exception {
        var retriever = retrieverAfterIngesting();

        assertThat(categoriesOf(retriever.retrieve("bass reflex port noise cancelling", null)))
                .containsExactly("general", "headphones", "speakers");
    }
}
