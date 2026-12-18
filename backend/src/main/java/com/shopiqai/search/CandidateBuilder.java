package com.shopiqai.search;

import com.shopiqai.catalog.CatalogService;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.Listing;
import com.shopiqai.domain.Product;
import com.shopiqai.matching.ProductMatcher;
import com.shopiqai.matching.ProductMatcher.Decision;
import com.shopiqai.matching.ProductMatcher.Identity;
import com.shopiqai.matching.ReviewFlag;
import com.shopiqai.sources.ProductSourceAdapter;
import com.shopiqai.sources.RawListing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds the candidate product list for one category: the catalogue plus whatever live sources answer.
 *
 * <p>A live source that fails is recorded as a status with a warning; the catalogue results are
 * still returned. Live listings are matched with the same rules as the sample import, and only against
 * products in the same category: merged only on a confident match, flagged when uncertain, and otherwise
 * shown as their own product. A live listing for another category is not part of this build.
 */
@Component
public class CandidateBuilder {

    private static final Logger log = LoggerFactory.getLogger(CandidateBuilder.class);

    /** Result of one candidate build. */
    public record CandidateSet(
            List<Product> products,
            List<SourceStatus> sources,
            List<String> warnings,
            List<ReviewFlag> flags) {}

    /** Status of one source for one request. {@code status} is {@code OK} or {@code FAILED}. */
    public record SourceStatus(String name, String label, String status, int listingCount, Instant retrievedAt,
                               String message) {}

    private final CatalogService catalog;
    private final List<ProductSourceAdapter> adapters;
    private final ProductMatcher matcher;
    private final LiveProductCache liveCache;

    public CandidateBuilder(CatalogService catalog, List<ProductSourceAdapter> adapters, ProductMatcher matcher) {
        this(catalog, adapters, matcher, new LiveProductCache());
    }

    @Autowired
    public CandidateBuilder(CatalogService catalog, List<ProductSourceAdapter> adapters, ProductMatcher matcher,
                            LiveProductCache liveCache) {
        this.catalog = catalog;
        this.adapters = adapters;
        this.matcher = matcher;
        this.liveCache = liveCache;
    }

    /**
     * @param category the category to build candidates for; only its products and listings are returned
     * @param query    the text passed to live sources
     */
    public CandidateSet build(Category category, String query) {
        List<Product> products = new ArrayList<>(catalog.loadProducts(category.key()));
        List<ReviewFlag> flags = new ArrayList<>(catalog.loadFlags());
        List<String> warnings = new ArrayList<>();
        List<SourceStatus> statuses = new ArrayList<>();

        int sampleCount = products.stream().mapToInt(p -> p.listings().size()).sum();
        statuses.add(new SourceStatus("sample", Listing.SAMPLE_LABEL, "OK", sampleCount, Instant.now(), null));

        for (ProductSourceAdapter adapter : adapters) {
            if (!adapter.isLive()) {
                continue;
            }
            String label = "Live: " + adapter.name();
            try {
                List<RawListing> raws = adapter.fetch(query);
                int skipped = 0;
                int valid = 0;
                for (RawListing raw : raws) {
                    if (!isUsable(raw)) {
                        skipped++;
                        continue;
                    }
                    if (!category.key().equals(raw.category())) {
                        continue;
                    }
                    try {
                        attach(category, adapter.name(), raw, products, flags);
                        valid++;
                    } catch (RuntimeException e) {
                        skipped++;
                        log.debug("Skipped a listing from {}: {}", adapter.name(), e.getMessage());
                    }
                }
                if (skipped > 0) {
                    warnings.add(skipped + " malformed listing(s) from '" + adapter.name() + "' were skipped.");
                }
                statuses.add(new SourceStatus(adapter.name(), label, "OK", valid, Instant.now(), null));
            } catch (RuntimeException e) {
                log.warn("Live source {} failed: {}", adapter.name(), e.getMessage());
                String message = "Live source '" + adapter.name() + "' is unavailable; showing sample results only.";
                warnings.add(message);
                statuses.add(new SourceStatus(adapter.name(), label, "FAILED", 0, Instant.now(), message));
            }
        }
        return new CandidateSet(products, statuses, warnings, flags);
    }

    /** A live listing needs every field the matcher and the listing record rely on. */
    static boolean isUsable(RawListing raw) {
        return raw != null
                && notBlank(raw.sourceProductId()) && notBlank(raw.brand()) && notBlank(raw.model())
                && notBlank(raw.title()) && notBlank(raw.currency())
                && raw.price() != null && raw.price().signum() >= 0;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private void attach(Category category, String sourceName, RawListing raw, List<Product> products,
                        List<ReviewFlag> flags) {
        Listing listing = Listing.live(sourceName, raw.sourceProductId(), raw.title(), raw.price(), raw.currency(),
                raw.retrievedAt(), raw.imageUrl(), raw.productUrl());
        Identity incoming = new Identity(raw.brand(), raw.model(), raw.title());

        int mergeIndex = -1;
        List<ReviewFlag> pending = new ArrayList<>();
        for (int i = 0; i < products.size(); i++) {
            Product existing = products.get(i);
            ProductMatcher.MatchResult result = matcher.decide(
                    new Identity(existing.brand(), existing.model(), existing.displayName()), incoming);
            if (result.decision() == Decision.MERGE) {
                mergeIndex = i;
                break;
            }
            if (result.decision() == Decision.REVIEW) {
                pending.add(new ReviewFlag(existing.id(), "live-" + raw.sourceProductId(), result.reason()));
            }
        }

        if (mergeIndex >= 0) {
            Product existing = products.get(mergeIndex);
            List<Listing> listings = new ArrayList<>(existing.listings());
            listings.add(listing);
            products.set(mergeIndex, new Product(existing.id(), existing.category(), existing.brand(),
                    existing.model(), existing.displayName(), existing.attributes(), listings, existing.reviews()));
            return;
        }

        String id = "live-" + raw.sourceProductId();
        Product liveProduct = new Product(id, category.key(), raw.brand(), raw.model(), raw.title(), raw.attributes(),
                List.of(listing), List.of());
        liveCache.put(liveProduct);
        products.add(liveProduct);
        flags.addAll(pending);
    }
}
