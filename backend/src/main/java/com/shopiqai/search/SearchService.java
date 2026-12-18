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
        SearchQuery parsed = interpretRules(text, categoryKey);
        BigDecimal budget = budgetOverride != null ? budgetOverride : parsed.budget();
        return searchStructured(new SearchQuery(parsed.text(), parsed.category(), parsed.minBudget(), budget,
                parsed.priorities(), parsed.brands()));
    }

    /**
     * The rule-based reading of a request: category, price bounds, priorities and brands. Deterministic, and the
     * fallback when no language model is configured.
     */
    public SearchQuery interpretRules(String text, String categoryKey) {
        Category category = categories.resolveForSearch(categoryKey, text);
        return parser.parse(text, category, catalog.knownBrands(category.key()));
    }

    /**
     * Runs a search from an already-interpreted query, whether it came from the rule-based parser or from the
     * AI query interpreter. The price bounds are used exactly as given.
     *
     * @throws IllegalArgumentException for an unknown category
     */
    public SearchResponse searchStructured(SearchQuery interpreted) {
        Category category = categories.require(interpreted.category());
        BigDecimal budget = interpreted.budget();
        BigDecimal minBudget = interpreted.minBudget();

        CandidateBuilder.CandidateSet set = candidates.build(category, interpreted.text());
        List<Product> filtered = set.products().stream()
                .filter(p -> brandAllowed(p, interpreted.brands()))
                .filter(p -> minBudget == null || p.lowestPrice().compareTo(minBudget) >= 0)
                .toList();

        List<ScoredProduct> results = scorer.score(filtered, budget, interpreted.priorities());
        boolean hasLiveSource = set.sources().stream()
                .anyMatch(s -> !"sample".equals(s.name()) && "OK".equals(s.status()) && s.listingCount() > 0);
        boolean hasQuery = interpreted.text() != null && !interpreted.text().isBlank();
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
            warnings.add(priceNoun(noun, minBudget, budget));
        }
        return new SearchResponse(interpreted, results, set.sources(), flags, Instant.now(), warnings);
    }

    private static String priceNoun(String noun, BigDecimal minBudget, BigDecimal budget) {
        if (minBudget != null && budget != null) {
            return "No " + noun + " matched between ₹" + plain(minBudget) + " and ₹" + plain(budget) + ".";
        }
        if (budget != null) {
            return "No " + noun + " matched within ₹" + plain(budget) + ".";
        }
        if (minBudget != null) {
            return "No " + noun + " matched above ₹" + plain(minBudget) + ".";
        }
        return "No " + noun + " matched this request.";
    }

    private static String plain(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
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
