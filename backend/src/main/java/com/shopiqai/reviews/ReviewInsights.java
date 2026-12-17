package com.shopiqai.reviews;

import java.util.List;

/**
 * Theme-level review summary for one product.
 *
 * @param reviewsAnalysed number of reviews the themes were computed from (the sample size)
 * @param themes          one entry per theme, in the order of {@link ReviewTheme}
 */
public record ReviewInsights(String productId, int reviewsAnalysed, List<ThemeInsight> themes) {

    /**
     * Sentiment for one theme. Proportions are whole percentages of the theme's mentions and sum to
     * 100 when there is at least one mention.
     */
    public record ThemeInsight(
            String theme,
            int mentions,
            int positive,
            int neutral,
            int negative,
            int positivePercent,
            int neutralPercent,
            int negativePercent) {}
}
