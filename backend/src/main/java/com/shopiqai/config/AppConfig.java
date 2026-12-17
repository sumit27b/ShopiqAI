package com.shopiqai.config;

import com.shopiqai.basket.BasketOptimizer;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.knowledge.LocalHashingEmbeddingModel;
import com.shopiqai.matching.ProductMatcher;
import com.shopiqai.mcp.CatalogTools;
import com.shopiqai.reviews.ReviewThemeAnalyzer;
import com.shopiqai.scoring.ProductScorer;
import com.shopiqai.scoring.ValueScoreCalculator;
import com.shopiqai.search.SearchQueryParser;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;

/**
 * Wiring for pluggable parts. The offline embedding model is the default; an OpenAI embedding
 * model is used only when {@code AI_EMBEDDING_PROVIDER=openai} (Spring AI then creates it).
 */
@Configuration
public class AppConfig {

    @Bean
    ProductMatcher productMatcher(AppProperties properties) {
        return new ProductMatcher(properties.catalog().titleSimilarityThreshold());
    }

    /**
     * The product categories, read from {@code categories.json} in the data folder. An invalid file stops the
     * application at startup, with a message that names the category and the problem.
     */
    @Bean
    CategoryRegistry categoryRegistry(AppProperties properties) {
        return CategoryFileLoader.load(Path.of(properties.dataDir()).resolve("categories.json"));
    }

    /*
     * Pure-logic classes are registered here rather than annotated, so the domain packages keep
     * no Spring imports (constitution principle VI). ProductMatcher above follows the same pattern.
     */
    @Bean
    ValueScoreCalculator valueScoreCalculator() {
        return new ValueScoreCalculator();
    }

    @Bean
    ProductScorer productScorer(CategoryRegistry categories, ValueScoreCalculator calculator,
                                ReviewThemeAnalyzer reviews) {
        return new ProductScorer(categories, calculator, reviews);
    }

    @Bean
    SearchQueryParser searchQueryParser() {
        return new SearchQueryParser();
    }

    @Bean
    BasketOptimizer basketOptimizer() {
        return new BasketOptimizer();
    }

    @Bean
    ReviewThemeAnalyzer reviewThemeAnalyzer() {
        return new ReviewThemeAnalyzer();
    }

    @Bean
    @ConditionalOnProperty(prefix = "app.embedding", name = "provider", havingValue = "local", matchIfMissing = true)
    EmbeddingModel localEmbeddingModel(AppProperties properties) {
        return new LocalHashingEmbeddingModel(properties.embedding().dimensions());
    }

    /** Publishes the catalogue tools to both the in-app assistant and the MCP server. */
    @Bean
    ToolCallbackProvider catalogToolCallbacks(CatalogTools tools) {
        return MethodToolCallbackProvider.builder().toolObjects(tools).build();
    }
}
