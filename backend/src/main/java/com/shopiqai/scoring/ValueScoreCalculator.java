package com.shopiqai.scoring;

import com.shopiqai.domain.AttributeDef;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.Kind;
import com.shopiqai.domain.Priority;
import com.shopiqai.domain.ScoreFactor;
import com.shopiqai.domain.Term;
import com.shopiqai.domain.ValueScore;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Deterministic 0 to 100 value score, driven by the product's category definition.
 *
 * <p>Weights (from the PRD): specification fit 40%, review sentiment 30%, price competitiveness 20%,
 * data completeness 10%. The language model never computes these values; it only explains them.
 *
 * <p>Attribute fit and priority fit follow the category contract: a NUMBER attribute is placed in its
 * range, a FLAG scores 1 or 0, a missing value scores 0 and is explained as "&lt;label&gt; unknown".
 */
public final class ValueScoreCalculator {

    static final int SPEC_WEIGHT = 40;
    static final int SENTIMENT_WEIGHT = 30;
    static final int PRICE_WEIGHT = 20;
    static final int COMPLETENESS_WEIGHT = 10;

    /** Everything the calculator needs for one product. */
    public record ScoreInput(
            Category category,
            Map<String, Object> attributes,
            BigDecimal price,
            PriceContext priceContext,
            List<String> priorities,
            Double netSentiment,
            int reviewCount) {}

    /**
     * Price context for competitiveness.
     *
     * @param budget  the user's budget, or {@code null} when none was given
     * @param minPrice lowest price among the compared products, or {@code null}
     * @param maxPrice highest price among the compared products, or {@code null}
     */
    public record PriceContext(BigDecimal budget, BigDecimal minPrice, BigDecimal maxPrice) {}

    public ValueScore calculate(ScoreInput input) {
        Category category = input.category();
        Map<String, Object> values = input.attributes() == null ? Map.of() : input.attributes();
        List<String> keys = category.resolvePriorityKeys(input.priorities());

        List<String> warnings = new ArrayList<>();
        for (AttributeDef attribute : category.attributes()) {
            if (values.get(attribute.key()) == null) {
                warnings.add("Missing data: " + attribute.label());
            }
        }

        ScoreFactor spec = specFit(category, values, keys);
        ScoreFactor sentiment = sentiment(input.netSentiment(), input.reviewCount(), warnings);
        ScoreFactor price = price(input.price(), input.priceContext());
        ScoreFactor completeness = completeness(category, values, input);

        return assembleScore(spec, sentiment, price, completeness, warnings);
    }

    /**
     * Scores a live product outside any configured category specification schema (for example, shoes or
     * laptops when only headphones is defined in {@code categories.json}). Uses neutral specification fit
     * and evaluates universal listing fields instead of penalizing for missing headphone attributes.
     */
    public ValueScore calculateGeneralListing(
            BigDecimal price,
            PriceContext priceContext,
            Double netSentiment,
            int reviewCount,
            boolean hasBrand,
            boolean hasImage,
            boolean hasStoreLink) {
        List<String> warnings = new ArrayList<>();
        warnings.add("Category specifications not defined for this product type.");

        ScoreFactor spec = new ScoreFactor(
                "Specification fit",
                SPEC_WEIGHT,
                50,
                "Category specifications are not defined for this live product; neutral score.");
        ScoreFactor sentiment = sentiment(netSentiment, reviewCount, warnings);
        ScoreFactor priceFactor = price(price, priceContext);

        int totalFields = 4;
        int present = (price != null ? 1 : 0)
                + (hasBrand ? 1 : 0)
                + (hasImage ? 1 : 0)
                + (hasStoreLink ? 1 : 0);
        int completenessScore = clamp((int) Math.round(present * 100.0 / totalFields));
        ScoreFactor completeness = new ScoreFactor(
                "Data completeness",
                COMPLETENESS_WEIGHT,
                completenessScore,
                present + " of " + totalFields + " listing fields present.");

        return assembleScore(spec, sentiment, priceFactor, completeness, warnings);
    }

    private static ValueScore assembleScore(
            ScoreFactor spec,
            ScoreFactor sentiment,
            ScoreFactor price,
            ScoreFactor completeness,
            List<String> warnings) {
        double weighted = (spec.score() * SPEC_WEIGHT
                + sentiment.score() * SENTIMENT_WEIGHT
                + price.score() * PRICE_WEIGHT
                + completeness.score() * COMPLETENESS_WEIGHT) / 100.0;
        int total = clamp((int) Math.round(weighted));
        return new ValueScore(total, List.of(spec, sentiment, price, completeness), warnings);
    }

    /** Mean of the requested priorities' fits, each in 0 to 1, scaled to 0 to 100. */
    ScoreFactor specFit(Category category, Map<String, Object> values, List<String> keys) {
        List<String> parts = new ArrayList<>();
        double total = 0;
        for (String key : keys) {
            total += priorityFit(category, category.priorities().get(key), values, parts);
        }
        int score = clamp((int) Math.round(total / keys.size() * 100));
        String explanation = parts.isEmpty() ? "No priority attributes available." : String.join("; ", parts);
        return new ScoreFactor("Specification fit", SPEC_WEIGHT, score, explanation);
    }

    /** Priority fit: sum(weight * termFit) / sum(weight), each term in 0 to 1. */
    static double priorityFit(Category category, Priority priority, Map<String, Object> values, List<String> parts) {
        double weighted = 0;
        double weights = 0;
        for (Term term : priority.terms()) {
            AttributeDef attribute = category.attribute(term.attribute()).orElseThrow();
            weighted += term.weight() * termFit(attribute, values.get(attribute.key()), parts);
            weights += term.weight();
        }
        return weights == 0 ? 0 : weighted / weights;
    }

    /** Fit of one attribute value in 0 to 1. Adds the plain-language explanation to {@code parts}. */
    static double termFit(AttributeDef attribute, Object value, List<String> parts) {
        if (attribute.kind() == Kind.FLAG) {
            if (!(value instanceof Boolean flag)) {
                parts.add(attribute.label() + " unknown");
                return 0;
            }
            parts.add(attribute.label() + ": " + (flag ? "yes" : "no"));
            return flag ? 1.0 : 0.0;
        }
        if (!(value instanceof Number number)) {
            parts.add(attribute.label() + " unknown");
            return 0;
        }
        double v = number.doubleValue();
        double min = attribute.min();
        double range = attribute.max() - min;
        double fit = attribute.higherIsBetter()
                ? clamp01((v - min) / range)
                : clamp01((attribute.max() - v) / range);
        String unit = attribute.unit() == null || attribute.unit().isBlank() ? "" : " " + attribute.unit();
        parts.add(attribute.label() + ": " + plain(v) + unit);
        return fit;
    }

    /** Review sentiment mapped from [-1, 1] to [0, 100]; no reviews means a neutral 50 plus a warning. */
    ScoreFactor sentiment(Double netSentiment, int reviewCount, List<String> warnings) {
        if (netSentiment == null || reviewCount == 0) {
            warnings.add("No reviews: sentiment is neutral");
            return new ScoreFactor("Review sentiment", SENTIMENT_WEIGHT, 50, "No reviews available; neutral score.");
        }
        int score = clamp((int) Math.round((netSentiment + 1.0) / 2.0 * 100));
        return new ScoreFactor("Review sentiment", SENTIMENT_WEIGHT, score,
                "Net sentiment " + String.format("%+.2f", netSentiment) + " across "
                        + reviewCount + " reviews.");
    }

    /**
     * Cheaper than the other compared products scores higher. Over budget scores 0.
     * With a single product and a budget, headroom below the budget is used instead.
     */
    ScoreFactor price(BigDecimal price, PriceContext priceContext) {
        PriceContext ctx = priceContext == null ? new PriceContext(null, null, null) : priceContext;
        if (price == null) {
            return new ScoreFactor("Price competitiveness", PRICE_WEIGHT, 0, "No price available.");
        }
        if (ctx.budget() != null && price.compareTo(ctx.budget()) > 0) {
            return new ScoreFactor("Price competitiveness", PRICE_WEIGHT, 0, "Above the budget.");
        }
        if (ctx.minPrice() != null && ctx.maxPrice() != null && ctx.maxPrice().compareTo(ctx.minPrice()) > 0) {
            double range = ctx.maxPrice().subtract(ctx.minPrice()).doubleValue();
            double fraction = ctx.maxPrice().subtract(price).doubleValue() / range;
            return new ScoreFactor("Price competitiveness", PRICE_WEIGHT,
                    clamp((int) Math.round(clamp01(fraction) * 100)),
                    "Priced against the other compared products.");
        }
        if (ctx.budget() != null && ctx.budget().signum() > 0) {
            double headroom = ctx.budget().subtract(price).doubleValue() / ctx.budget().doubleValue();
            return new ScoreFactor("Price competitiveness", PRICE_WEIGHT,
                    clamp((int) Math.round(clamp01(headroom) * 100)),
                    "Headroom below the budget.");
        }
        return new ScoreFactor("Price competitiveness", PRICE_WEIGHT, 50,
                "No other prices to compare against; neutral score.");
    }

    /** Share of the category's attributes, price and reviews that are present. */
    ScoreFactor completeness(Category category, Map<String, Object> values, ScoreInput input) {
        int total = category.attributes().size() + 2; // attributes + price + reviews
        int present = (int) category.attributes().stream().filter(a -> values.get(a.key()) != null).count()
                + (input.price() != null ? 1 : 0)
                + (input.reviewCount() > 0 ? 1 : 0);
        int score = clamp((int) Math.round(present * 100.0 / total));
        return new ScoreFactor("Data completeness", COMPLETENESS_WEIGHT, score,
                present + " of " + total + " data points present.");
    }

    /** A number without trailing zeros: 40 for 40.0, 5.3 for 5.3. */
    static String plain(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }

    static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
