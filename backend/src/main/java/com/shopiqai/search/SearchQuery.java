package com.shopiqai.search;

import java.math.BigDecimal;
import java.util.List;

/**
 * What the request was understood to mean. Shown back to the user so they can see how their words were
 * interpreted. The interpretation comes from the rule-based parser or, when a model is configured, from
 * {@link AiQueryInterpreter}. Either way the prices are never invented: they are only copied from the request.
 *
 * @param category    key of the category the request was resolved to
 * @param minBudget   lowest acceptable price in INR, or {@code null} when none was stated
 * @param budget      highest acceptable price in INR, or {@code null} when none was stated
 * @param priorities  priority keys found in the text, in the category's order (may be empty)
 * @param brands      known brands the text mentioned (may be empty)
 */
public record SearchQuery(String text, String category, BigDecimal minBudget, BigDecimal budget,
                          List<String> priorities, List<String> brands) {

    public SearchQuery {
        priorities = priorities == null ? List.of() : List.copyOf(priorities);
        brands = brands == null ? List.of() : List.copyOf(brands);
        if (minBudget != null && budget != null && minBudget.compareTo(budget) > 0) {
            throw new IllegalArgumentException("minBudget must not be above budget");
        }
    }

    /** A query with only a maximum budget, as the rule-based parser produced before price ranges existed. */
    public SearchQuery(String text, String category, BigDecimal budget, List<String> priorities,
                       List<String> brands) {
        this(text, category, null, budget, priorities, brands);
    }
}
