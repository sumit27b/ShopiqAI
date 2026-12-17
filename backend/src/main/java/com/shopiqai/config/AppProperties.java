package com.shopiqai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * Typed application settings, bound from the {@code app.*} keys in application.yml.
 *
 * <p>{@code dataDir} is a plain string on purpose: binding it to {@code java.nio.file.Path} makes Spring
 * treat relative paths such as {@code ../data} as classpath resources and reject them.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String dataDir,
        Catalog catalog,
        Knowledge knowledge,
        Embedding embedding,
        LiveSource liveSource,
        Assistant assistant,
        Cors cors) {

    /**
     * @param seedOnStartup             load the sample catalogue at startup when the tables are empty
     * @param titleSimilarityThreshold  minimum title similarity (0 to 1) for an automatic merge
     */
    public record Catalog(boolean seedOnStartup, double titleSimilarityThreshold) {}

    /**
     * @param ingestOnStartup ingest knowledge-base documents at startup
     * @param topK            maximum evidence chunks per question
     * @param minSimilarity   minimum cosine similarity for a chunk to count as evidence
     */
    public record Knowledge(boolean ingestOnStartup, int topK, double minSimilarity) {}

    /**
     * @param provider   {@code local} (offline hashing model, the default) or {@code openai}
     * @param dimensions vector size; must match the pgvector column and the embedding model
     */
    public record Embedding(String provider, int dimensions) {}

    public record LiveSource(boolean enabled, String name, String baseUrl, Duration connectTimeout,
                             Duration readTimeout) {}

    /**
     * @param maxRequestsPerSession request budget per browser session (cost cap)
     * @param historyWindow         number of prior messages sent to the model
     * @param maxOutputTokens       per-call output cap
     * @param maxMessageChars       longest accepted user message
     * @param maxSessions           in-memory session cap; oldest-arbitrary eviction beyond it
     */
    public record Assistant(int maxRequestsPerSession, int historyWindow, int maxOutputTokens, int maxMessageChars,
                            int maxSessions) {}

    public record Cors(List<String> allowedOrigins) {}
}
