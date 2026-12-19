package com.shopiqai.scoring;

import com.shopiqai.domain.Category;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.domain.Listing;
import com.shopiqai.domain.Product;
import com.shopiqai.domain.ValueScore;
import com.shopiqai.reviews.ReviewThemeAnalyzer;
import com.shopiqai.scoring.ValueScoreCalculator.PriceContext;
import com.shopiqai.scoring.ValueScoreCalculator.ScoreInput;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Turns candidate products into ranked {@link ScoredProduct}s. Pure logic; registered in
 * {@code config/AppConfig}.
 *
 * <p>Products whose cheapest listing is above the budget are excluded. The price factor is measured
 * against the other products that remain, so the same product can score differently in a different set.
 */
public final class ProductScorer {

    private static final Pattern HEADPHONE_TITLE_PATTERN = Pattern.compile(
            "\\b(?:headphone|headphones|headset|headsets|earphone|earphones|earbud|earbuds|airpod|airpods|neckband|tws|over-ear|on-ear|in-ear)\\b",
            Pattern.CASE_INSENSITIVE);

    private final CategoryRegistry categories;
    private final ValueScoreCalculator calculator;
    private final ReviewThemeAnalyzer reviews;

    public ProductScorer(CategoryRegistry categories, ValueScoreCalculator calculator, ReviewThemeAnalyzer reviews) {
        this.categories = categories;
        this.calculator = calculator;
        this.reviews = reviews;
    }

    /**
     * @param budget     maximum price in INR, or {@code null} for no limit
     * @param priorities requested priority keys; empty means each product's category defaults
     * @return affordable products, best value first (ties: lower price, then id)
     */
    public List<ScoredProduct> score(List<Product> products, BigDecimal budget, List<String> priorities) {
        List<Product> priced = products.stream()
                .filter(p -> p.cheapestListing().isPresent())
                .filter(p -> budget == null || p.lowestPrice().compareTo(budget) <= 0)
                .toList();

        BigDecimal min = priced.stream().map(Product::lowestPrice).min(BigDecimal::compareTo).orElse(null);
        BigDecimal max = priced.stream().map(Product::lowestPrice).max(BigDecimal::compareTo).orElse(null);
        PriceContext context = new PriceContext(budget, min, max);

        return priced.stream()
                .map(product -> toScored(product, context, priorities, budget))
                .sorted(Comparator
                        .comparingInt((ScoredProduct s) -> -s.score().total())
                        .thenComparing(ScoredProduct::price)
                        .thenComparing(ScoredProduct::id))
                .toList();
    }

    /**
     * Returns true when the product genuinely belongs to the assigned category schema.
     * Sample catalogue items always match their category; live items outside the configured
     * category schema (e.g. shoes or laptops when only headphones is configured) return false.
     */
    public static boolean isCategoryRelevant(Category category, Product product) {
        if (!product.id().startsWith("live-")) {
            return true;
        }
        if (product.attributes() != null && category.attributes().stream()
                .anyMatch(attr -> product.attributes().containsKey(attr.key()))) {
            return true;
        }
        String title = product.displayName();
        if (title == null || title.isBlank()) {
            return false;
        }
        if ("headphones".equalsIgnoreCase(category.key())) {
            return HEADPHONE_TITLE_PATTERN.matcher(title).find();
        }
        Pattern pattern = Pattern.compile(
                "(?<![\\p{L}\\p{N}_])(?:" + Pattern.quote(category.key()) + "|" + Pattern.quote(category.label()) + ")(?![\\p{L}\\p{N}_])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        return pattern.matcher(title).find();
    }

    private ScoredProduct toScored(Product product, PriceContext context, List<String> priorities,
                                   BigDecimal budget) {
        Category category = categories.find(product.category()).orElseThrow(() -> new IllegalStateException(
                "Product " + product.id() + " has unknown category '" + product.category() + "'"));
        Listing best = product.cheapestListing().orElseThrow();
        Double sentiment = reviews.netSentiment(product.reviews());
        ValueScore score = isCategoryRelevant(category, product)
                ? calculator.calculate(new ScoreInput(
                        category,
                        product.attributes(),
                        best.price(),
                        context,
                        priorities,
                        sentiment,
                        product.reviews().size()))
                : calculator.calculateGeneralListing(
                        best.price(),
                        context,
                        sentiment,
                        product.reviews().size(),
                        notBlank(product.brand()),
                        notBlank(best.imageUrl()),
                        notBlank(best.productUrl()));

        List<Listing> withinBudget = product.listings().stream()
                .filter(l -> budget == null || l.price().compareTo(budget) <= 0)
                .sorted(Comparator.comparing(Listing::price))
                .toList();

        return new ScoredProduct(
                product.id(),
                product.category(),
                product.brand(),
                product.model(),
                product.displayName(),
                product.attributes(),
                best,
                withinBudget,
                product.reviews().size(),
                score);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
