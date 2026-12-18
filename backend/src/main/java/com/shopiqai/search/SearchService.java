package com.shopiqai.search;

import com.shopiqai.catalog.CatalogService;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.domain.Product;
import com.shopiqai.matching.ReviewFlag;
import com.shopiqai.scoring.ProductScorer;
import com.shopiqai.scoring.ScoredProduct;
import com.shopiqai.search.CandidateBuilder.SourceStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Search orchestration: resolve the category, parse, gather candidates, filter, score and rank. */
@Service
public class SearchService {

    /** Search results plus everything the UI needs to explain them. */
    public record SearchResponse(
            SearchQuery interpreted,
            List<ScoredProduct> results,
            List<SourceStatus> sources,
            List<ReviewFlag> reviewFlags,
            Instant retrievedAt,
            List<String> warnings) {

        public SearchResponse {
            results = List.copyOf(results);
            sources = List.copyOf(sources);
            reviewFlags = List.copyOf(reviewFlags);
            warnings = List.copyOf(warnings);
        }
    }

    private final SearchQueryParser parser;
    private final CandidateBuilder candidates;
    private final CatalogService catalog;
    private final CategoryRegistry categories;
    private final ProductScorer scorer;

    public SearchService(SearchQueryParser parser, CandidateBuilder candidates, CatalogService catalog,
                         CategoryRegistry categories, ProductScorer scorer) {
        this.parser = parser;
        this.candidates = candidates;
        this.catalog = catalog;
        this.categories = categories;
        this.scorer = scorer;
    }

    /**
     * @param text           free-text request, e.g. "headphones under 5000 for travel"
     * @param categoryKey    explicit category key; wins over detection from the text. Blank means detect.
     * @param budgetOverride explicit budget in INR; wins over a budget stated in the text
     * @throws IllegalArgumentException for a non-positive budget or an unknown category
     */
    public SearchResponse search(String text, String categoryKey, BigDecimal budgetOverride) {
        if (budgetOverride != null && budgetOverride.signum() <= 0) {
            throw new IllegalArgumentException("budget must be positive");
        }
        Category category = categories.resolveForSearch(categoryKey, text);
        SearchQuery parsed = parser.parse(text, category, catalog.knownBrands(category.key()));
        BigDecimal budget = budgetOverride != null ? budgetOverride : parsed.budget();
        SearchQuery interpreted = new SearchQuery(parsed.text(), category.key(), budget, parsed.priorities(),
                parsed.brands());

        CandidateBuilder.CandidateSet set = candidates.build(category, parsed.text());
        List<Product> filtered = set.products().stream()
                .filter(p -> brandAllowed(p, parsed.brands()))
                .toList();

        List<ScoredProduct> results = scorer.score(filtered, budget, parsed.priorities());
        boolean hasLiveSource = set.sources().stream()
                .anyMatch(s -> !"sample".equals(s.name()) && "OK".equals(s.status()) && s.listingCount() > 0);
        boolean hasQuery = parsed.text() != null && !parsed.text().isBlank();
        if (hasLiveSource && results.stream().anyMatch(SearchService::hasLiveListing)) {
            results = hasQuery
                    ? results.stream().filter(SearchService::hasLiveListing).toList()
                    : results.stream().sorted(Comparator.comparing((ScoredProduct p) -> !hasLiveListing(p))).toList();
        }

        Set<String> shownIds = results.stream().map(ScoredProduct::id).collect(Collectors.toSet());
        List<ReviewFlag> flags = set.flags().stream()
                .filter(f -> shownIds.contains(f.productIdA()) || shownIds.contains(f.productIdB()))
                .toList();

        String noun = category.label().toLowerCase(Locale.ROOT);
        List<String> warnings = new ArrayList<>(set.warnings());
        if (results.isEmpty()) {
            warnings.add(budget == null
                    ? "No " + noun + " matched this request."
                    : "No " + noun + " matched within ₹" + budget.stripTrailingZeros().toPlainString() + ".");
        }
        return new SearchResponse(interpreted, results, set.sources(), flags, Instant.now(), warnings);
    }

    static boolean hasLiveListing(ScoredProduct product) {
        return product.listings().stream().anyMatch(l -> !l.isSample());
    }

    /** If the text names a known brand, only that brand's products are considered. */
    static boolean brandAllowed(Product product, List<String> brands) {
        if (brands.isEmpty()) {
            return true;
        }
        return brands.stream().anyMatch(b -> b.equalsIgnoreCase(product.brand()));
    }
}
