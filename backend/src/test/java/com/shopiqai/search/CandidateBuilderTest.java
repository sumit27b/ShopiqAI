package com.shopiqai.search;

import com.shopiqai.catalog.CatalogService;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.Product;
import com.shopiqai.matching.ProductMatcher;
import com.shopiqai.search.CandidateBuilder.CandidateSet;
import com.shopiqai.sources.ProductSourceAdapter;
import com.shopiqai.sources.RawListing;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.shopiqai.support.Fixtures.NOW;
import static com.shopiqai.support.Fixtures.headphoneAttributes;
import static com.shopiqai.support.Fixtures.headphones;
import static com.shopiqai.support.Fixtures.product;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CandidateBuilderTest {

    private final CatalogService catalog = mock(CatalogService.class);
    private final Category headphones = headphones();
    private final List<Product> catalogue = List.of(
            product("1", "Sonaro", "Pulse X3", headphoneAttributes(40, 245, true, true), "4999"));

    private CandidateBuilder builder(ProductSourceAdapter... adapters) {
        when(catalog.loadProducts("headphones")).thenReturn(catalogue);
        when(catalog.loadFlags()).thenReturn(List.of());
        return new CandidateBuilder(catalog, List.of(adapters), new ProductMatcher(0.5));
    }

    /** A live source that returns the given listings for any query. */
    private static ProductSourceAdapter live(String name, RawListing... listings) {
        return new ProductSourceAdapter() {
            @Override public String name() { return name; }
            @Override public boolean isLive() { return true; }
            @Override public List<RawListing> fetch(String query) { return List.of(listings); }
        };
    }

    @Test
    void failingLiveSourceIsAWarningAndCatalogResultsStillReturn() {
        ProductSourceAdapter broken = new ProductSourceAdapter() {
            @Override public String name() { return "broken"; }
            @Override public boolean isLive() { return true; }
            @Override public List<RawListing> fetch(String query) {
                throw new IllegalStateException("connection refused");
            }
        };

        CandidateSet set = builder(broken).build(headphones, "headphones");

        assertThat(set.products()).hasSize(1);
        assertThat(set.warnings()).singleElement().asString().contains("unavailable");
        assertThat(set.sources()).anyMatch(s -> s.name().equals("broken") && s.status().equals("FAILED"));
        assertThat(set.sources()).anyMatch(s -> s.name().equals("sample") && s.status().equals("OK"));
    }

    @Test
    void liveListingOfTheSameModelIsMergedAndLabelledLive() {
        var listing = new RawListing("ex-9", "headphones", "Sonaro", "Pulse X3",
                "Sonaro Pulse X3 Wireless ANC Headphones", new BigDecimal("4799"), "INR", NOW,
                headphoneAttributes(40, 245, true, true));

        CandidateSet set = builder(live("example", listing)).build(headphones, "headphones");

        assertThat(set.products()).hasSize(1);
        Product merged = set.products().get(0);
        assertThat(merged.listings()).hasSize(2);
        assertThat(merged.listings()).anyMatch(l -> !l.isSample() && l.sourceLabel().equals("Live: example"));
        assertThat(set.warnings()).isEmpty();
    }

    @Test
    void uncertainLiveListingIsKeptSeparateAndFlagged() {
        var listing = new RawListing("ex-10", "headphones", "Sonaro", "Pulse X4", "Sonaro Pulse X4 Wireless",
                new BigDecimal("4500"), "INR", NOW, Map.of());

        CandidateSet set = builder(live("example", listing)).build(headphones, "headphones");

        assertThat(set.products()).hasSize(2);
        assertThat(set.flags()).hasSize(1);
    }

    @Test
    void malformedLiveListingIsSkippedAndTheRestOfTheSourceIsKept() {
        var malformed = new RawListing("ex-11", "headphones", "Sonaro", "Pulse X3",
                "Sonaro Pulse X3 Wireless ANC Headphones", null, "INR", NOW, headphoneAttributes(40, 245, true, true));
        var valid = new RawListing("ex-12", "headphones", "Sonaro", "Pulse X3",
                "Sonaro Pulse X3 Wireless ANC Headphones", new BigDecimal("4799"), "INR", NOW,
                headphoneAttributes(40, 245, true, true));

        CandidateSet set = builder(live("example", malformed, valid)).build(headphones, "headphones");

        assertThat(set.products()).hasSize(1);
        assertThat(set.warnings()).containsExactly("1 malformed listing(s) from 'example' were skipped.");
        assertThat(set.sources()).anyMatch(s -> s.name().equals("example") && s.status().equals("OK")
                && s.listingCount() == 1);
    }

    @Test
    void aLiveListingForAnotherCategoryIsNotPartOfThisBuild() {
        var speaker = new RawListing("ex-20", "speakers", "Sonaro", "Pulse X3", "Sonaro Pulse X3 Speaker",
                new BigDecimal("2999"), "INR", NOW, Map.of());

        CandidateSet set = builder(live("example", speaker)).build(headphones, "headphones");

        assertThat(set.products()).hasSize(1);
        assertThat(set.warnings()).isEmpty();
    }

    @Test
    void sampleSourceIsNeverDisabledByLiveFailure() {
        CandidateSet set = builder().build(headphones, "anything");

        assertThat(set.sources()).singleElement().satisfies(s -> {
            assertThat(s.label()).isEqualTo("Sample data");
            assertThat(s.status()).isEqualTo("OK");
        });
    }
}
