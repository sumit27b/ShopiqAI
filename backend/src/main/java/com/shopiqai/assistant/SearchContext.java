package com.shopiqai.assistant;

import java.math.BigDecimal;
import java.util.List;

/**
 * What the user is looking at on the search page: the request, its price range, and the results shown, in order.
 * The assistant answers about these results, so a question such as "which is the best value?" refers to them.
 * Values come from the page and are only described to the model; the assistant still fetches any figure it
 * states through its tools.
 *
 * @param query     the search text as shown on the page
 * @param category  the category key being searched, or null
 * @param minBudget the lowest price asked for, or null
 * @param budget    the highest price asked for, or null
 * @param products  the results on the page, best first, at most {@value #MAX_PRODUCTS}
 */
public record SearchContext(String query, String category, BigDecimal minBudget, BigDecimal budget,
                            List<Shown> products) {

    public static final int MAX_PRODUCTS = 6;
    private static final int MAX_TEXT = 200;

    /** One result on the page. */
    public record Shown(String id, String name, BigDecimal price, Integer score) {
        public Shown {
            name = clip(name);
        }
    }

    public SearchContext {
        query = clip(query);
        products = products == null ? List.of() : List.copyOf(products.subList(0, Math.min(MAX_PRODUCTS, products.size())));
    }

    private static String clip(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.length() <= MAX_TEXT ? trimmed : trimmed.substring(0, MAX_TEXT);
    }
}
