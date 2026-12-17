package com.shopiqai.mcp;

import com.shopiqai.basket.BasketRequest;
import com.shopiqai.basket.BasketService;
import com.shopiqai.catalog.CatalogService;
import com.shopiqai.reviews.ReviewThemeAnalyzer;
import com.shopiqai.scoring.ProductScorer;
import com.shopiqai.scoring.ValueScoreCalculator;
import com.shopiqai.search.ProductQueryService;
import com.shopiqai.search.SearchService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static com.shopiqai.support.Fixtures.headphoneAttributes;
import static com.shopiqai.support.Fixtures.headphonesRegistry;
import static com.shopiqai.support.Fixtures.product;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CatalogToolsTest {

    private final SearchService search = mock(SearchService.class);
    private final BasketService basket = mock(BasketService.class);
    private final CatalogService catalog = mock(CatalogService.class);
    private final ProductQueryService products = new ProductQueryService(catalog, headphonesRegistry(),
            new ProductScorer(headphonesRegistry(), new ValueScoreCalculator(), new ReviewThemeAnalyzer()),
            new ReviewThemeAnalyzer());
    private final CatalogTools tools = new CatalogTools(search, products, basket);

    @Test
    void exposesExactlyTheFourReadOnlyTools() {
        List<String> names = Arrays.stream(CatalogTools.class.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(Tool.class))
                .map(m -> m.getAnnotation(Tool.class).name())
                .sorted()
                .toList();

        assertThat(names).containsExactly(
                "compare_products", "get_product_details", "optimise_basket", "search_products");
    }

    @Test
    void toolDescriptionsDoNotNameASampleCategory() {
        for (Method method : CatalogTools.class.getDeclaredMethods()) {
            if (!method.isAnnotationPresent(Tool.class)) {
                continue;
            }
            List<String> texts = new java.util.ArrayList<>();
            texts.add(method.getAnnotation(Tool.class).description());
            for (Parameter parameter : method.getParameters()) {
                texts.add(parameter.getAnnotation(ToolParam.class).description());
            }
            assertThat(texts).allSatisfy(text -> assertThat(text.toLowerCase()).doesNotContain("headphone"));
        }
    }

    @Test
    void searchDelegatesToTheSearchServiceAndTreatsAMissingQueryAsEmpty() {
        tools.searchProducts(null, new BigDecimal("5000"), null);

        verify(search).search("", null, new BigDecimal("5000"));
    }

    @Test
    void searchPassesAnExplicitCategoryThrough() {
        tools.searchProducts("loud", null, "speakers");

        verify(search).search("loud", "speakers", null);
    }

    @Test
    void compareWithOneIdIsRejected() {
        assertThatThrownBy(() -> tools.compareProducts(List.of("1"), null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Compare between 2 and 3 distinct products");
    }

    @Test
    void detailsForAnUnknownIdReportAnError() {
        when(catalog.findProduct("nope")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tools.getProductDetails("nope", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No product with id nope");
    }

    @Test
    void unknownPriorityIsRejectedWithTheAllowedKeys() {
        when(catalog.findProduct("1")).thenReturn(Optional.of(
                product("1", "Sonaro", "Pulse X3", headphoneAttributes(40, 245, true, true), "4999")));

        assertThatThrownBy(() -> tools.getProductDetails("1", List.of("foo")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown priority: foo. Use one of: battery, comfort, anc, travel, wireless.");
    }

    @Test
    void basketWithoutRequirementsProducesARequestWithNone() {
        tools.optimiseBasket(new BigDecimal("8000"), null, null, null);

        ArgumentCaptor<BasketRequest> captor = ArgumentCaptor.forClass(BasketRequest.class);
        verify(basket).build(captor.capture());
        assertThat(captor.getValue().requirements()).isEmpty();
        assertThat(captor.getValue().category()).isNull();
    }

    @Test
    void basketPassesCategoryPrioritiesAndRequirementsThrough() {
        tools.optimiseBasket(new BigDecimal("8000"), "speakers", List.of("sound"), java.util.Map.of("waterproof", true));

        ArgumentCaptor<BasketRequest> captor = ArgumentCaptor.forClass(BasketRequest.class);
        verify(basket).build(captor.capture());
        assertThat(captor.getValue().category()).isEqualTo("speakers");
        assertThat(captor.getValue().priorities()).containsExactly("sound");
        assertThat(captor.getValue().requirements()).containsEntry("waterproof", true);
    }
}
