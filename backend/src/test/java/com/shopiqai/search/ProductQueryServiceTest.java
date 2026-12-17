package com.shopiqai.search;

import com.shopiqai.catalog.CatalogService;
import com.shopiqai.domain.Product;
import com.shopiqai.reviews.ReviewThemeAnalyzer;
import com.shopiqai.scoring.ProductScorer;
import com.shopiqai.scoring.ScoredProduct;
import com.shopiqai.scoring.ValueScoreCalculator;
import com.shopiqai.search.ProductQueryService.Comparison;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.shopiqai.support.Fixtures.product;
import static com.shopiqai.support.Fixtures.specs;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProductQueryServiceTest {

    private final CatalogService catalog = mock(CatalogService.class);
    private final ProductQueryService service = new ProductQueryService(
            catalog, new ProductScorer(new ValueScoreCalculator(), new ReviewThemeAnalyzer()),
            new ReviewThemeAnalyzer());

    private final Product cheap = product("1", "Sonaro", "Pulse X3", specs(40, 245, true, true), "4999");
    private final Product dear = product("2", "Veda", "Aero 2", specs(30, 260, true, false), "12999");

    ProductQueryServiceTest() {
        when(catalog.findProduct("1")).thenReturn(Optional.of(cheap));
        when(catalog.findProduct("2")).thenReturn(Optional.of(dear));
    }

    @Test
    void compareNeedsAtLeastTwoDistinctProducts() {
        assertThatThrownBy(() -> service.compare(List.of("1", "1"), null, Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Compare between 2 and 3 distinct products");
    }

    @Test
    void compareRejectsMoreThanThreeDistinctProducts() {
        assertThatThrownBy(() -> service.compare(List.of("1", "2", "3", "4"), null, Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Compare between 2 and 3 distinct products");
    }

    @Test
    void duplicateIdsCollapseBeforeTheCountCheck() {
        Comparison result = service.compare(List.of("1", "1", "2"), null, Set.of());

        assertThat(result.products()).extracting(ScoredProduct::id).containsExactlyInAnyOrder("1", "2");
        assertThat(result.missingIds()).isEmpty();
    }

    @Test
    void unknownIdIsReportedAsMissingNotAsAnError() {
        when(catalog.findProduct("9")).thenReturn(Optional.empty());

        Comparison result = service.compare(List.of("1", "9"), null, Set.of());

        assertThat(result.products()).extracting(ScoredProduct::id).containsExactly("1");
        assertThat(result.missingIds()).containsExactly("9");
    }

    @Test
    void productOverBudgetIsOmittedFromTheComparison() {
        // F11, documented default: the scorer drops over-budget items without marking them as missing.
        Comparison result = service.compare(List.of("1", "2"), new BigDecimal("5000"), Set.of());

        assertThat(result.products()).extracting(ScoredProduct::id).containsExactly("1");
        assertThat(result.missingIds()).isEmpty();
    }
}
