package com.shopiqai.search;

import com.shopiqai.catalog.CatalogService;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.domain.Product;
import com.shopiqai.reviews.ReviewInsights;
import com.shopiqai.reviews.ReviewThemeAnalyzer;
import com.shopiqai.scoring.ProductScorer;
import com.shopiqai.scoring.ScoredProduct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Product details, review insights and side-by-side comparison, all from the catalogue. */
@Service
public class ProductQueryService {

    /** One product with its review themes. */
    public record ProductDetails(ScoredProduct product, ReviewInsights insights) {}

    /** The compared products, best value first. */
    public record Comparison(List<ScoredProduct> products, List<String> missingIds) {

        public Comparison {
            products = List.copyOf(products);
            missingIds = List.copyOf(missingIds);
        }
    }

    public static final int MIN_COMPARE = 2;
    public static final int MAX_COMPARE = 3;

    private final CatalogService catalog;
    private final CategoryRegistry categories;
    private final ProductScorer scorer;
    private final ReviewThemeAnalyzer reviews;
    private final LiveProductCache liveCache;

    public ProductQueryService(CatalogService catalog, CategoryRegistry categories, ProductScorer scorer,
                               ReviewThemeAnalyzer reviews) {
        this(catalog, categories, scorer, reviews, new LiveProductCache());
    }

    @Autowired
    public ProductQueryService(CatalogService catalog, CategoryRegistry categories, ProductScorer scorer,
                               ReviewThemeAnalyzer reviews, LiveProductCache liveCache) {
        this.catalog = catalog;
        this.categories = categories;
        this.scorer = scorer;
        this.reviews = reviews;
        this.liveCache = liveCache;
    }

    /**
     * The price factor is measured against the product's own category here, so the score matches the one
     * shown in search for the same budget-free comparison.
     *
     * @param priorities priority keys; empty means the product's category defaults
     * @throws IllegalArgumentException for a priority the product's category does not define
     */
    public Optional<ProductDetails> details(String id, List<String> priorities) {
        Optional<Product> catalogProduct = catalog.findProduct(id);
        Optional<Product> product = catalogProduct.or(() -> liveCache.find(id));
        if (product.isEmpty()) {
            return Optional.empty();
        }
        Category category = categories.find(product.get().category()).orElseThrow(() -> new IllegalStateException(
                "Product " + id + " has unknown category '" + product.get().category() + "'"));
        List<String> keys = category.resolvePriorityKeys(priorities);
        boolean relevantToCategory = ProductScorer.isCategoryRelevant(category, product.get());
        List<Product> pool;
        if (catalogProduct.isEmpty() && !relevantToCategory) {
            pool = List.of(product.get());
        } else {
            pool = new ArrayList<>(catalog.loadProducts(category.key()));
            if (catalogProduct.isEmpty()) {
                pool.add(product.get());
            }
        }
        ScoredProduct scored = scorer.score(pool, null, keys).stream()
                .filter(s -> s.id().equals(id))
                .findFirst()
                .orElse(null);
        if (scored == null) {
            return Optional.empty(); // product exists but has no listings
        }
        return Optional.of(new ProductDetails(scored, reviews.analyse(id, product.get().reviews())));
    }

    /**
     * @throws IllegalArgumentException when the count of distinct ids is outside 2 to 3, or a priority is unknown
     *                                  for a compared product's category
     */
    public Comparison compare(List<String> ids, BigDecimal budget, List<String> priorities) {
        List<String> distinct = ids.stream().distinct().toList();
        if (distinct.size() < MIN_COMPARE || distinct.size() > MAX_COMPARE) {
            throw new IllegalArgumentException("Compare between " + MIN_COMPARE + " and " + MAX_COMPARE
                    + " distinct products");
        }
        List<Product> found = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String id : distinct) {
            Optional<Product> product = catalog.findProduct(id).or(() -> liveCache.find(id));
            if (product.isPresent()) {
                found.add(product.get());
            } else {
                missing.add(id);
            }
        }
        for (Product product : found) {
            categories.find(product.category()).ifPresent(category -> category.resolvePriorityKeys(priorities));
        }
        return new Comparison(scorer.score(found, budget, priorities), missing);
    }
}
