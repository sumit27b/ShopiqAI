package com.shopiqai.search;

import com.shopiqai.catalog.CatalogService;
import com.shopiqai.domain.Listing;
import com.shopiqai.domain.Product;
import com.shopiqai.reviews.ReviewThemeAnalyzer;
import com.shopiqai.scoring.ProductScorer;
import com.shopiqai.scoring.ScoredProduct;
import com.shopiqai.scoring.ValueScoreCalculator;
import com.shopiqai.search.ProductQueryService.Comparison;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.shopiqai.support.Fixtures.headphoneAttributes;
import static com.shopiqai.support.Fixtures.headphonesRegistry;
import static com.shopiqai.support.Fixtures.product;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProductQueryServiceTest {

    private final CatalogService catalog = mock(CatalogService.class);
    private final ProductQueryService service = new ProductQueryService(catalog, headphonesRegistry(),
            new ProductScorer(headphonesRegistry(), new ValueScoreCalculator(), new ReviewThemeAnalyzer()),
            new ReviewThemeAnalyzer());

    private final Product cheap = product("1", "Sonaro", "Pulse X3", headphoneAttributes(40, 245, true, true), "4999");
    private final Product dear = product("2", "Veda", "Aero 2", headphoneAttributes(30, 260, true, false), "12999");

    ProductQueryServiceTest() {
        when(catalog.findProduct("1")).thenReturn(Optional.of(cheap));
        when(catalog.findProduct("2")).thenReturn(Optional.of(dear));
        when(catalog.loadProducts("headphones")).thenReturn(List.of(cheap, dear));
    }

    @Test
    void compareNeedsAtLeastTwoDistinctProducts() {
        assertThatThrownBy(() -> service.compare(List.of("1", "1"), null, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Compare between 2 and 3 distinct products");
    }

    @Test
    void compareRejectsMoreThanThreeDistinctProducts() {
        assertThatThrownBy(() -> service.compare(List.of("1", "2", "3", "4"), null, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Compare between 2 and 3 distinct products");
    }

    @Test
    void duplicateIdsCollapseBeforeTheCountCheck() {
        Comparison result = service.compare(List.of("1", "1", "2"), null, List.of());

        assertThat(result.products()).extracting(ScoredProduct::id).containsExactlyInAnyOrder("1", "2");
        assertThat(result.missingIds()).isEmpty();
    }

    @Test
    void unknownIdIsReportedAsMissingNotAsAnError() {
        when(catalog.findProduct("9")).thenReturn(Optional.empty());

        Comparison result = service.compare(List.of("1", "9"), null, List.of());

        assertThat(result.products()).extracting(ScoredProduct::id).containsExactly("1");
        assertThat(result.missingIds()).containsExactly("9");
    }

    @Test
    void productOverBudgetIsOmittedFromTheComparison() {
        // F11, documented default: the scorer drops over-budget items without marking them as missing.
        Comparison result = service.compare(List.of("1", "2"), new BigDecimal("5000"), List.of());

        assertThat(result.products()).extracting(ScoredProduct::id).containsExactly("1");
        assertThat(result.missingIds()).isEmpty();
    }

    @Test
    void compareRejectsAnUnknownPriority() {
        assertThatThrownBy(() -> service.compare(List.of("1", "2"), null, List.of("sound")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown priority: sound. Use one of: battery, comfort, anc, travel, wireless.");
    }

    @Test
    void detailsScoresByTheRequestedPrioritiesAndCarriesTheCategory() {
        var details = service.details("1", List.of("anc")).orElseThrow();

        assertThat(details.product().category()).isEqualTo("headphones");
        assertThat(details.product().attributes()).containsEntry("battery_hours", 40.0);
        assertThat(details.product().score().factors().get(0).explanation()).contains("Noise cancelling: yes");
    }

    @Test
    void detailsForAnUnknownPriorityIsRejectedWithTheValidKeys() {
        assertThatThrownBy(() -> service.details("1", List.of("foo")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown priority: foo. Use one of: battery, comfort, anc, travel, wireless.");
    }

    @Test
    void liveNonHeadphoneProductUsesGeneralScoringWithoutHeadphoneWarnings() {
        LiveProductCache cache = new LiveProductCache();
        ProductQueryService withLive = new ProductQueryService(
                catalog,
                headphonesRegistry(),
                new ProductScorer(headphonesRegistry(), new ValueScoreCalculator(), new ReviewThemeAnalyzer()),
                new ReviewThemeAnalyzer(),
                cache);
        Listing listing = Listing.live(
                "Google Shopping (Serper)",
                "shoes-1",
                "layasa Men Sneaker Shoes (Amazon.in)",
                new BigDecimal("499"),
                "INR",
                Instant.parse("2026-12-19T10:15:00Z"),
                "https://example.test/shoe.jpg",
                "https://example.test/shoe");
        cache.put(new Product(
                "live-shoes-1",
                "headphones",
                "layasa",
                "Men Sneaker Shoes",
                "layasa Men Sneaker Shoes (Amazon.in)",
                Map.of(),
                List.of(listing),
                List.of()));

        var details = withLive.details("live-shoes-1", List.of()).orElseThrow();

        assertThat(details.product().score().total()).isEqualTo(55);
        assertThat(details.product().score().factors().get(0).score()).isEqualTo(50);
        assertThat(details.product().score().factors().get(3).score()).isEqualTo(100);
        assertThat(details.product().score().warnings()).noneMatch(w -> w.startsWith("Missing data:"));
    }
}
