package com.shopiqai.search;

import java.math.BigDecimal;
import java.util.List;

/**
 * What the parser understood from a free-text request. Shown back to the user so they can see
 * how their words were interpreted.
 *
 * @param category   key of the category the request was resolved to
 * @param budget     INR budget, or {@code null} when none was stated
 * @param priorities priority keys found in the text, in the category's order (may be empty)
 * @param brands     known brands the text mentioned (may be empty)
 */
public record SearchQuery(String text, String category, BigDecimal budget, List<String> priorities,
                          List<String> brands) {

    public SearchQuery {
        priorities = priorities == null ? List.of() : List.copyOf(priorities);
        brands = brands == null ? List.of() : List.copyOf(brands);
    }
}
