package com.shopiqai.knowledge;

import com.shopiqai.config.AppProperties;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Retrieves knowledge-base evidence for a question. Chunks below the similarity floor are dropped,
 * so an empty list means "the knowledge base does not cover this" and the assistant must say so.
 */
@Service
public class KnowledgeRetriever {

    /** One piece of evidence with its citation. */
    public record Evidence(String docTitle, String section, String sourcePath, String text, double score) {}

    private final VectorStore vectorStore;
    private final int topK;
    private final double minSimilarity;

    @Autowired
    public KnowledgeRetriever(VectorStore vectorStore, AppProperties properties) {
        this(vectorStore, properties.knowledge().topK(), properties.knowledge().minSimilarity());
    }

    public KnowledgeRetriever(VectorStore vectorStore, int topK, double minSimilarity) {
        this.vectorStore = vectorStore;
        this.topK = topK;
        this.minSimilarity = minSimilarity;
    }

    /**
     * @param category the category to search: its own guides plus the {@code general} guides. {@code null}
     *                 searches every guide.
     */
    public List<Evidence> retrieve(String question, String category) {
        SearchRequest.Builder request = SearchRequest.builder()
                .query(question)
                .topK(topK)
                .similarityThreshold(minSimilarity);
        if (category != null) {
            request.filterExpression(new FilterExpressionBuilder()
                    .in("category", category, KnowledgeChunk.GENERAL)
                    .build());
        }
        return vectorStore.similaritySearch(request.build()).stream()
                .map(KnowledgeRetriever::toEvidence)
                .toList();
    }

    private static Evidence toEvidence(Document document) {
        Object score = document.getScore();
        return new Evidence(
                String.valueOf(document.getMetadata().get("doc_title")),
                String.valueOf(document.getMetadata().get("section")),
                String.valueOf(document.getMetadata().get("source_path")),
                document.getText(),
                score instanceof Number n ? n.doubleValue() : 0.0);
    }
}
