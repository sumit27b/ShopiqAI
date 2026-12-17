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

/**
 * Turns candidate products into ranked {@link ScoredProduct}s. Pure logic; registered in
 * {@code config/AppConfig}.
 *
 * <p>Products whose cheapest listing is above the budget are excluded. The price factor is measured
 * against the other products that remain, so the same product can score differently in a different set.
 */
public final class ProductScorer {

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

    private ScoredProduct toScored(Product product, PriceContext context, List<String> priorities,
                                   BigDecimal budget) {
        Category category = categories.find(product.category()).orElseThrow(() -> new IllegalStateException(
                "Product " + product.id() + " has unknown category '" + product.category() + "'"));
        Listing best = product.cheapestListing().orElseThrow();
        Double sentiment = reviews.netSentiment(product.reviews());
        ValueScore score = calculator.calculate(new ScoreInput(
                category,
                product.attributes(),
                best.price(),
                context,
                priorities,
                sentiment,
                product.reviews().size()));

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
}
