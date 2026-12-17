package com.shopiqai.basket;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A single product requirement with a budget.
 *
 * @param category     category key; omitted means the default category
 * @param budget       INR budget; the basket total will never exceed it
 * @param priorities   priority keys used for ranking; omitted means the category's defaults
 * @param requirements attribute key to requirement: {@code true} for a FLAG attribute, a minimum number for a
 *                     NUMBER attribute; omitted means none
 */
public record BasketRequest(
        String category,
        @NotNull @Positive BigDecimal budget,
        List<String> priorities,
        Map<String, Object> requirements) {

    public BasketRequest {
        priorities = priorities == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(priorities));
        requirements = requirements == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(requirements));
    }
}
