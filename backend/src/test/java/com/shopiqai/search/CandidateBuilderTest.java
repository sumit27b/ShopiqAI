package com.shopiqai.search;

import com.shopiqai.catalog.CatalogService;
import com.shopiqai.domain.Product;
import com.shopiqai.matching.ProductMatcher;
import com.shopiqai.search.CandidateBuilder.CandidateSet;
import com.shopiqai.sources.ProductSourceAdapter;
import com.shopiqai.sources.RawListing;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static com.shopiqai.support.Fixtures.NOW;
import static com.shopiqai.support.Fixtures.product;
import static com.shopiqai.support.Fixtures.specs;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CandidateBuilderTest {

    private final CatalogService catalog = mock(CatalogService.class);
    private final List<Product> catalogue = List.of(
            product("1", "Sonaro", "Pulse X3", specs(40, 245, true, true), "4999"));

    private CandidateBuilder builder(ProductSourceAdapter... adapters) {
        when(catalog.loadProducts()).thenReturn(catalogue);
        when(catalog.loadFlags()).thenReturn(List.of());
        return new CandidateBuilder(catalog, List.of(adapters), new ProductMatcher(0.5));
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

        CandidateSet set = builder(broken).build("headphones");

        assertThat(set.products()).hasSize(1);
        assertThat(set.warnings()).singleElement().asString().contains("unavailable");
        assertThat(set.sources()).anyMatch(s -> s.name().equals("broken") && s.status().equals("FAILED"));
        assertThat(set.sources()).anyMatch(s -> s.name().equals("sample") && s.status().equals("OK"));
    }

    @Test
    void liveListingOfTheSameModelIsMergedAndLabelledLive() {
        ProductSourceAdapter live = new ProductSourceAdapter() {
            @Override public String name() { return "example"; }
            @Override public boolean isLive() { return true; }
            @Override public List<RawListing> fetch(String query) {
                return List.of(new RawListing("ex-9", "Sonaro", "Pulse X3", "Sonaro Pulse X3 Wireless ANC Headphones",
                        new BigDecimal("4799"), "INR", NOW, specs(40, 245, true, true)));
            }
        };

        CandidateSet set = builder(live).build("headphones");

        assertThat(set.products()).hasSize(1);
        Product merged = set.products().get(0);
        assertThat(merged.listings()).hasSize(2);
        assertThat(merged.listings()).anyMatch(l -> !l.isSample() && l.sourceLabel().equals("Live: example"));
        assertThat(set.warnings()).isEmpty();
    }

    @Test
    void uncertainLiveListingIsKeptSeparateAndFlagged() {
        ProductSourceAdapter live = new ProductSourceAdapter() {
            @Override public String name() { return "example"; }
            @Override public boolean isLive() { return true; }
            @Override public List<RawListing> fetch(String query) {
                return List.of(new RawListing("ex-10", "Sonaro", "Pulse X4", "Sonaro Pulse X4 Wireless",
                        new BigDecimal("4500"), "INR", NOW, null));
            }
        };

        CandidateSet set = builder(live).build("headphones");

        assertThat(set.products()).hasSize(2);
        assertThat(set.flags()).hasSize(1);
    }

    @Test
    void malformedLiveListingIsSkippedAndTheRestOfTheSourceIsKept() {
        ProductSourceAdapter live = new ProductSourceAdapter() {
            @Override public String name() { return "example"; }
            @Override public boolean isLive() { return true; }
            @Override public List<RawListing> fetch(String query) {
                return List.of(
                        new RawListing("ex-11", "Sonaro", "Pulse X3", "Sonaro Pulse X3 Wireless ANC Headphones",
                                null, "INR", NOW, specs(40, 245, true, true)),
                        new RawListing("ex-12", "Sonaro", "Pulse X3", "Sonaro Pulse X3 Wireless ANC Headphones",
                                new BigDecimal("4799"), "INR", NOW, specs(40, 245, true, true)));
            }
        };

        CandidateSet set = builder(live).build("headphones");

        assertThat(set.products()).hasSize(1);
        assertThat(set.warnings()).containsExactly("1 malformed listing(s) from 'example' were skipped.");
        assertThat(set.sources()).anyMatch(s -> s.name().equals("example") && s.status().equals("OK")
                && s.listingCount() == 1);
    }

    @Test
    void sampleSourceIsNeverDisabledByLiveFailure() {
        CandidateSet set = builder().build("anything");

        assertThat(set.sources()).singleElement().satisfies(s -> {
            assertThat(s.label()).isEqualTo("Sample data");
            assertThat(s.status()).isEqualTo("OK");
        });
    }
}
