package com.shopiqai.basket;

import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.domain.Product;
import com.shopiqai.reviews.ReviewThemeAnalyzer;
import com.shopiqai.scoring.ProductScorer;
import com.shopiqai.scoring.ScoredProduct;
import com.shopiqai.scoring.ValueScoreCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static com.shopiqai.support.Fixtures.headphoneAttributes;
import static com.shopiqai.support.Fixtures.headphones;
import static com.shopiqai.support.Fixtures.headphonesRegistry;
import static com.shopiqai.support.Fixtures.product;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BasketOptimizerTest {

    private final BasketOptimizer optimizer = new BasketOptimizer();
    private final CategoryRegistry registry = headphonesRegistry();
    private final ProductScorer scorer = new ProductScorer(registry, new ValueScoreCalculator(),
            new ReviewThemeAnalyzer());
    private final List<String> priorities = List.of("battery", "comfort");

    private final List<Product> catalogue = List.of(
            product("1", "Sonaro", "Pulse X3", headphoneAttributes(40, 245, true, true), "4999"),
            product("2", "Sonaro", "Pulse Mini", headphoneAttributes(18, 170, false, true), "1999"),
            product("3", "Bassfield", "Trail Lite", headphoneAttributes(30, 190, false, true), "2499"),
            product("4", "Trekka", "Commute ANC", headphoneAttributes(35, 280, true, true), "3999"),
            product("5", "Bassfield", "Boom Pro", headphoneAttributes(60, 320, true, false), "8499"));

    @Test
    void totalNeverExceedsBudgetAcrossManyBudgets() {
        for (int budget = 500; budget <= 10_000; budget += 137) {
            BigDecimal limit = BigDecimal.valueOf(budget);
            BasketResult result = optimizer.optimise(limit, scorer.score(catalogue, limit, priorities),
                    BasketConstraints.NONE, null);

            if (result.status().equals(BasketResult.FOUND)) {
                assertThat(result.total()).isLessThanOrEqualTo(limit);
                assertThat(result.remaining()).isEqualByComparingTo(limit.subtract(result.total()));
                assertThat(result.items()).hasSize(1);
            }
        }
    }

    @Test
    void picksTheHighestScoringAffordableItem() {
        BigDecimal budget = new BigDecimal("5000");
        List<ScoredProduct> ranked = scorer.score(catalogue, budget, priorities);

        BasketResult result = optimizer.optimise(budget, ranked, BasketConstraints.NONE, null);

        assertThat(result.status()).isEqualTo(BasketResult.FOUND);
        assertThat(result.items().get(0).productId()).isEqualTo(ranked.get(0).id());
        assertThat(result.items().get(0).productId()).isNotEqualTo("5"); // Boom Pro is over budget
    }

    @Test
    void remainingBudgetIsBudgetMinusTotal() {
        BigDecimal budget = new BigDecimal("5000.00");
        BasketResult result = optimizer.optimise(budget, scorer.score(catalogue, budget, priorities),
                BasketConstraints.NONE, null);

        assertThat(result.total().add(result.remaining())).isEqualByComparingTo(budget);
    }

    @Test
    void nothingAffordableNamesTheBudgetAndSuggestsCheapestOption() {
        BigDecimal budget = new BigDecimal("1000");
        ScoredProduct cheapest = scorer.score(catalogue, null, priorities).stream()
                .min(Comparator.comparing(ScoredProduct::price)).orElseThrow();

        BasketResult result = optimizer.optimise(budget, scorer.score(catalogue, budget, priorities),
                BasketConstraints.NONE, cheapest);

        assertThat(result.status()).isEqualTo(BasketResult.NO_MATCH);
        assertThat(result.blockingConstraint()).isEqualTo("budget");
        assertThat(result.items()).isEmpty();
        assertThat(result.suggestion()).contains(cheapest.displayName()).contains("₹1999.00");
    }

    @Test
    void flagRequirementBlocksAndNamesItsAttributeKey() {
        BigDecimal budget = new BigDecimal("2600");
        BasketConstraints constraints = BasketConstraints.from(headphones(), Map.of("anc", true));
        List<ScoredProduct> affordable = scorer.score(catalogue, budget, priorities); // the 2600 options have no ANC

        BasketResult result = optimizer.optimise(budget, affordable, constraints, null);

        assertThat(result.status()).isEqualTo(BasketResult.NO_MATCH);
        assertThat(result.blockingConstraint()).isEqualTo("anc");
        assertThat(result.suggestion()).startsWith("Relax the noise cancelling requirement");
    }

    @Test
    void numberRequirementBlocksAndNamesItsAttributeKey() {
        BigDecimal budget = new BigDecimal("2600");
        // Affordable items have 18 h and 30 h, so no item reaches 35 h.
        BasketConstraints constraints = BasketConstraints.from(headphones(), Map.of("battery_hours", 35));

        BasketResult result = optimizer.optimise(budget, scorer.score(catalogue, budget, priorities), constraints,
                null);

        assertThat(result.status()).isEqualTo(BasketResult.NO_MATCH);
        assertThat(result.blockingConstraint()).isEqualTo("battery_hours");
        assertThat(result.suggestion()).contains("the minimum battery life of 35 h");
    }

    @Test
    void minimumNumberRequirementExcludesUnknownValues() {
        var unknownBattery = product("9", "Veda", "Mystery", headphoneAttributes(null, null, true, null), "1000");
        BasketConstraints constraints = BasketConstraints.from(headphones(), Map.of("battery_hours", 20));

        ScoredProduct item = scorer.score(List.of(unknownBattery), null, priorities).get(0);
        assertThat(constraints.allows(item)).isFalse();
    }

    @Test
    void requirementsAreValidatedAgainstTheCategory() {
        assertThatThrownBy(() -> BasketConstraints.from(headphones(), Map.of("headphone_type", true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("Unknown requirement: headphone_type.");
        assertThatThrownBy(() -> BasketConstraints.from(headphones(), Map.of("anc", false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Requirement anc takes true, meaning the item must have it.");
        assertThatThrownBy(() -> BasketConstraints.from(headphones(), Map.of("battery_hours", "20")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Requirement battery_hours takes a minimum number.");
    }

    @Test
    void tradeOffsMentionRunnerUpAndWeakFactors() {
        BigDecimal budget = new BigDecimal("5000");
        BasketResult result = optimizer.optimise(budget, scorer.score(catalogue, budget, priorities),
                BasketConstraints.NONE, null);

        assertThat(result.tradeOffs()).anyMatch(note -> note.startsWith("Next best:"));
        assertThat(result.tradeOffs()).anyMatch(note -> note.startsWith("Unverified:") || note.startsWith("Weaker"));
    }
}
