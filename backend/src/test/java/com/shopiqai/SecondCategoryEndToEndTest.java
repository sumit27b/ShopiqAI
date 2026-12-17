package com.shopiqai;

import com.shopiqai.basket.BasketOptimizer;
import com.shopiqai.basket.BasketRequest;
import com.shopiqai.basket.BasketResult;
import com.shopiqai.basket.BasketService;
import com.shopiqai.catalog.CatalogService;
import com.shopiqai.config.AppProperties;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.domain.Product;
import com.shopiqai.knowledge.KnowledgeIngestionService;
import com.shopiqai.knowledge.KnowledgeRetriever;
import com.shopiqai.knowledge.KnowledgeRetriever.Evidence;
import com.shopiqai.knowledge.LocalHashingEmbeddingModel;
import com.shopiqai.matching.ProductMatcher;
import com.shopiqai.reviews.ReviewThemeAnalyzer;
import com.shopiqai.scoring.ProductScorer;
import com.shopiqai.scoring.ScoredProduct;
import com.shopiqai.scoring.ValueScoreCalculator;
import com.shopiqai.search.CandidateBuilder;
import com.shopiqai.search.ProductQueryService;
import com.shopiqai.search.ProductQueryService.Comparison;
import com.shopiqai.search.SearchQueryParser;
import com.shopiqai.search.SearchService;
import com.shopiqai.search.SearchService.SearchResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.shopiqai.support.Fixtures.headphoneAttributes;
import static com.shopiqai.support.Fixtures.listing;
import static com.shopiqai.support.Fixtures.productIn;
import static com.shopiqai.support.Fixtures.product;
import static com.shopiqai.support.Fixtures.twoCategoryRegistry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Acceptance check from the category contract (section 8): a second category, defined only as data in
 * {@code categories.json}, works through search, details, compare, basket and the knowledge filter without any
 * code change. The speakers category here exists only in this test.
 */
class SecondCategoryEndToEndTest {

    @TempDir
    Path tempDir;

    private final CategoryRegistry registry = twoCategoryRegistry();
    private final ReviewThemeAnalyzer reviews = new ReviewThemeAnalyzer();

    private final Product headphones = product("H1", "Sonaro", "Pulse X3", headphoneAttributes(40, 245, true, true),
            "4999");
    private final Product boom = speaker("S1", "Boom 60", 60, true, true, 900, "6999");
    private final Product pocket = speaker("S2", "Pocket", 10, true, false, 300, "1999");
    private final Product garden = speaker("S3", "Garden", 80, false, true, 2500, "9999");

    private static Product speaker(String id, String model, double watts, boolean bluetooth, boolean waterproof,
                                   int grams, String price) {
        Map<String, Object> attributes = Map.of("power_watts", watts, "bluetooth", bluetooth,
                "waterproof", waterproof, "weight_grams", (double) grams, "finish", "matte");
        return productIn("speakers", id, "Echo Works", model, attributes,
                List.of(listing(id + "-L", "Echo Works " + model, price)), List.of());
    }

    private CatalogService catalog() {
        CatalogService catalog = mock(CatalogService.class);
        when(catalog.loadProducts("headphones")).thenReturn(List.of(headphones));
        when(catalog.loadProducts("speakers")).thenReturn(List.of(boom, pocket, garden));
        for (Product product : List.of(headphones, boom, pocket, garden)) {
            when(catalog.findProduct(product.id())).thenReturn(java.util.Optional.of(product));
        }
        when(catalog.knownBrands(anyString())).thenReturn(Set.of("Echo Works"));
        when(catalog.loadFlags()).thenReturn(List.of());
        return catalog;
    }

    private ProductScorer scorer() {
        return new ProductScorer(registry, new ValueScoreCalculator(), reviews);
    }

    private SearchService search(CatalogService catalog) {
        CandidateBuilder candidates = new CandidateBuilder(catalog, List.of(), new ProductMatcher(0.5));
        return new SearchService(new SearchQueryParser(), candidates, catalog, registry, scorer());
    }

    private ProductQueryService products(CatalogService catalog) {
        return new ProductQueryService(catalog, registry, scorer(), reviews);
    }

    private BasketService basket(CatalogService catalog) {
        CandidateBuilder candidates = new CandidateBuilder(catalog, List.of(), new ProductMatcher(0.5));
        return new BasketService(registry, candidates, scorer(), new BasketOptimizer());
    }

    @Test
    void searchDetectsTheSecondCategoryFromTheTextAndUsesItsWords() {
        SearchResponse response = search(catalog()).search("loud speakers under 8000", null, null);

        assertThat(response.interpreted().category()).isEqualTo("speakers");
        assertThat(response.interpreted().budget()).isEqualByComparingTo("8000");
        assertThat(response.interpreted().priorities()).containsExactly("sound");
        assertThat(response.results()).extracting(ScoredProduct::id).containsExactlyInAnyOrder("S1", "S2");
        assertThat(response.results()).allSatisfy(r -> {
            assertThat(r.category()).isEqualTo("speakers");
            assertThat(r.attributes()).containsKey("power_watts");
        });
    }

    @Test
    void anExplicitCategoryWithNoPriorityWordsScoresByTheCategoryDefaults() {
        SearchResponse response = search(catalog()).search("", "speakers", null);

        // Default priority "sound" (power) ranks the 80 W unit first; the price factor then favours the cheapest.
        assertThat(response.results()).extracting(ScoredProduct::id).containsExactly("S3", "S1", "S2");
        assertThat(response.warnings()).isEmpty();
    }

    @Test
    void withNoCategoryNamedTheDefaultCategoryIsSearched() {
        SearchResponse response = search(catalog()).search("", null, null);

        assertThat(response.interpreted().category()).isEqualTo("headphones");
        assertThat(response.results()).extracting(ScoredProduct::id).containsExactly("H1");
    }

    @Test
    void aSearchWithNoMatchNamesTheCategoryInItsWarning() {
        SearchResponse response = search(catalog()).search("speakers under 500", null, null);

        assertThat(response.results()).isEmpty();
        assertThat(response.warnings()).containsExactly("No speakers matched within ₹500.");
    }

    @Test
    void detailsScoreByTheCategoryPrioritiesAndExplainTheCategoryAttributes() {
        var details = products(catalog()).details("S1", List.of("portable")).orElseThrow();

        assertThat(details.product().category()).isEqualTo("speakers");
        assertThat(details.product().score().factors().get(0).explanation())
                .contains("Weight: 900 g", "Waterproof: yes");
        assertThat(details.insights().productId()).isEqualTo("S1");
    }

    @Test
    void detailsRejectAPriorityThatBelongsToAnotherCategory() {
        assertThatThrownBy(() -> products(catalog()).details("S1", List.of("anc")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown priority: anc. Use one of: sound, portable, wireless.");
    }

    @Test
    void compareScoresTheSecondCategoryByItsOwnPriorities() {
        Comparison comparison = products(catalog()).compare(List.of("S1", "S2"), null, List.of("portable"));

        assertThat(comparison.products()).extracting(ScoredProduct::category).containsOnly("speakers");
        assertThat(comparison.missingIds()).isEmpty();
    }

    @Test
    void basketPicksWithinTheCategoryAndTestsItsRequirements() {
        BasketService basket = basket(catalog());

        BasketResult found = basket.build(new BasketRequest("speakers", new BigDecimal("8000"), List.of("sound"),
                Map.of("waterproof", true)));
        assertThat(found.status()).isEqualTo(BasketResult.FOUND);
        assertThat(found.items()).extracting(BasketResult.BasketItem::productId).containsExactly("S1");

        BasketResult blocked = basket.build(new BasketRequest("speakers", new BigDecimal("2000"), null,
                Map.of("waterproof", true)));
        assertThat(blocked.status()).isEqualTo(BasketResult.NO_MATCH);
        assertThat(blocked.blockingConstraint()).isEqualTo("waterproof");
    }

    @Test
    void basketWithoutACategoryUsesTheDefaultCategory() {
        BasketResult result = basket(catalog()).build(new BasketRequest(null, new BigDecimal("8000"), null, Map.of()));

        assertThat(result.items()).extracting(BasketResult.BasketItem::productId).containsExactly("H1");
    }

    @Test
    void basketRejectsARequirementAndACategoryThatTheDataDoesNotDefine() {
        BasketService basket = basket(catalog());

        assertThatThrownBy(() -> basket.build(new BasketRequest("speakers", new BigDecimal("8000"), null,
                Map.of("anc", true))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown requirement: anc. Use one of: power_watts, bluetooth, waterproof, weight_grams.");
        assertThatThrownBy(() -> basket.build(new BasketRequest("soundbars", new BigDecimal("8000"), null,
                Map.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown category: soundbars. Use one of: headphones, speakers.");
    }

    @Test
    void theKnowledgeFilterReturnsTheSecondCategoryAndGeneralGuidesOnly() throws Exception {
        Path speakersDir = Files.createDirectories(tempDir.resolve("knowledge/speakers"));
        Files.writeString(speakersDir.resolve("ports.md"), """
                # Speaker ports

                A bass reflex port lets the cabinet move air for deeper bass.
                """);
        Path headphonesDir = Files.createDirectories(tempDir.resolve("knowledge/headphones"));
        Files.writeString(headphonesDir.resolve("anc.md"), """
                # Headphone ANC

                Noise cancelling blocks steady engine hum on planes.
                """);
        VectorStore store = SimpleVectorStore.builder(new LocalHashingEmbeddingModel(1536)).build();
        new KnowledgeIngestionService(store, new AppProperties(tempDir.toString(), null, null, null, null, null, null))
                .ingestAll();
        KnowledgeRetriever retriever = new KnowledgeRetriever(store, 50, 0.0);

        List<Evidence> evidence = retriever.retrieve("bass reflex port", "speakers");

        assertThat(evidence).isNotEmpty();
        assertThat(evidence).allSatisfy(e -> assertThat(e.sourcePath()).startsWith("knowledge/speakers/"));
    }
}
