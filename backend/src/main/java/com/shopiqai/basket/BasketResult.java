package com.shopiqai.basket;

import java.math.BigDecimal;
import java.util.List;

/**
 * Outcome of a basket request.
 *
 * <p>Invariant: when {@code status} is {@code FOUND}, {@code total <= budget} and
 * {@code remaining == budget - total}.
 *
 * @param status             {@code FOUND} or {@code NO_MATCH}
 * @param blockingConstraint on {@code NO_MATCH}: {@code "budget"} or the constraint that excluded everything
 * @param suggestion         on {@code NO_MATCH}: the closest sensible next step
 */
public record BasketResult(
        String status,
        BigDecimal budget,
        List<BasketItem> items,
        BigDecimal total,
        BigDecimal remaining,
        List<String> tradeOffs,
        String blockingConstraint,
        String suggestion) {

    public static final String FOUND = "FOUND";
    public static final String NO_MATCH = "NO_MATCH";

    public BasketResult {
        items = List.copyOf(items);
        tradeOffs = List.copyOf(tradeOffs);
    }

    /** One item in the basket. */
    public record BasketItem(
            String productId,
            String displayName,
            BigDecimal price,
            String currency,
            String sourceLabel,
            int score) {}
}
