package com.shopiqai.basket;

import com.shopiqai.basket.BasketConstraints.Requirement;
import com.shopiqai.basket.BasketResult.BasketItem;
import com.shopiqai.domain.ScoreFactor;
import com.shopiqai.scoring.ScoredProduct;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Greedy basket heuristic for one requirement.
 *
 * <p>Among items that are affordable and meet the hard constraints, pick the one with the highest
 * value score (ties already resolved by price, then id). The chosen price is always within the
 * budget, so the total can never exceed it. This class performs no I/O.
 */
public class BasketOptimizer {

    private static final int WEAK_FACTOR_THRESHOLD = 60;

    /**
     * @param affordableRanked products priced within the budget, best value first
     * @param cheapestOverall  the cheapest product ignoring the budget, used to suggest a fix; may be {@code null}
     */
    public BasketResult optimise(BigDecimal budget, List<ScoredProduct> affordableRanked,
                                 BasketConstraints constraints, ScoredProduct cheapestOverall) {
        if (budget == null || budget.signum() <= 0) {
            throw new IllegalArgumentException("budget must be positive");
        }

        if (affordableRanked.isEmpty()) {
            String suggestion = cheapestOverall == null
                    ? "The catalogue has no matching products to recommend."
                    : "The cheapest option is " + cheapestOverall.displayName() + " at ₹"
                    + money(cheapestOverall.price()) + ". Raise the budget to at least ₹"
                    + money(cheapestOverall.price()) + " to see it.";
            return noMatch("budget", suggestion, budget);
        }

        List<ScoredProduct> eligible = affordableRanked.stream().filter(constraints::allows).toList();
        if (eligible.isEmpty()) {
            ScoredProduct best = affordableRanked.get(0);
            Requirement blocking = constraints.blocking(affordableRanked);
            String suggestion = "Relax " + BasketConstraints.describe(blocking) + " to include "
                    + best.displayName() + " at ₹" + money(best.price()) + ", the best affordable option.";
            return noMatch(blocking.attributeKey(), suggestion, budget);
        }

        ScoredProduct chosen = eligible.get(0);
        BigDecimal total = money(chosen.price());
        if (total.compareTo(budget) > 0) {
            // Unreachable by construction; kept as a guard for the invariant.
            throw new IllegalStateException("selected item exceeds budget");
        }
        BigDecimal remaining = money(budget.subtract(total));
        ScoredProduct runnerUp = eligible.size() > 1 ? eligible.get(1) : null;

        return new BasketResult(
                BasketResult.FOUND,
                money(budget),
                List.of(new BasketItem(
                        chosen.id(),
                        chosen.displayName(),
                        total,
                        chosen.bestListing().currency(),
                        chosen.bestListing().sourceLabel(),
                        chosen.score().total())),
                total,
                remaining,
                tradeOffs(chosen, runnerUp, remaining),
                null,
                null);
    }

    private List<String> tradeOffs(ScoredProduct chosen, ScoredProduct runnerUp, BigDecimal remaining) {
        List<String> notes = new ArrayList<>();
        for (ScoreFactor factor : chosen.score().factors()) {
            if (factor.score() < WEAK_FACTOR_THRESHOLD) {
                notes.add("Weaker on " + factor.name().toLowerCase() + " (" + factor.score() + "/100): "
                        + factor.explanation());
            }
        }
        for (String warning : chosen.score().warnings()) {
            notes.add("Unverified: " + warning);
        }
        if (chosen.bestListing().isSample()) {
            notes.add("Price comes from sample data, not a live listing.");
        }
        if (runnerUp != null) {
            notes.add("Next best: " + runnerUp.displayName() + " at ₹" + money(runnerUp.price())
                    + " (score " + runnerUp.score().total() + ").");
        }
        if (remaining.signum() > 0) {
            notes.add("₹" + remaining + " of the budget is left unspent.");
        }
        return notes;
    }

    private static BasketResult noMatch(String blocking, String suggestion, BigDecimal budget) {
        return new BasketResult(BasketResult.NO_MATCH, money(budget), List.of(), BigDecimal.ZERO.setScale(2),
                money(budget), List.of(), blocking, suggestion);
    }

    static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    /** A number without trailing zeros: 20 for 20.0, 2.5 for 2.5. */
    static String plain(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
