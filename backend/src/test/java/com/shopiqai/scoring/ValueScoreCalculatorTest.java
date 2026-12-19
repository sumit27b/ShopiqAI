package com.shopiqai.scoring;

import com.shopiqai.domain.Category;
import com.shopiqai.domain.ScoreFactor;
import com.shopiqai.domain.ValueScore;
import com.shopiqai.scoring.ValueScoreCalculator.PriceContext;
import com.shopiqai.scoring.ValueScoreCalculator.ScoreInput;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.shopiqai.support.Fixtures.headphoneAttributes;
import static com.shopiqai.support.Fixtures.headphones;
import static org.assertj.core.api.Assertions.assertThat;

class ValueScoreCalculatorTest {

    private final ValueScoreCalculator calculator = new ValueScoreCalculator();
    private final Category headphones = headphones();

    private static final List<String> BATTERY_AND_COMFORT = List.of("battery", "comfort");

    private ScoreInput input(Map<String, Object> attributes, String price, BigDecimal budget, Double sentiment,
                             int reviews) {
        return new ScoreInput(headphones, attributes, new BigDecimal(price),
                new PriceContext(budget, null, null), BATTERY_AND_COMFORT, sentiment, reviews);
    }

    private ScoreInput withPriorities(Map<String, Object> attributes, List<String> priorities) {
        return new ScoreInput(headphones, attributes, new BigDecimal("4999"),
                new PriceContext(null, null, null), priorities, 0.0, 1);
    }

    @Test
    void weightsSumToOneHundredAndFourFactorsAreReturnedInOrder() {
        ValueScore score = calculator.calculate(input(headphoneAttributes(40, 245, true, true), "4999",
                new BigDecimal("5000"), 0.5, 4));

        assertThat(score.factors()).extracting(ScoreFactor::name).containsExactly(
                "Specification fit", "Review sentiment", "Price competitiveness", "Data completeness");
        assertThat(score.factors().stream().mapToInt(ScoreFactor::weightPercent).sum()).isEqualTo(100);
    }

    @Test
    void scoreIsDeterministic() {
        var in = input(headphoneAttributes(40, 245, true, true), "4999", new BigDecimal("5000"), 0.5, 4);

        assertThat(calculator.calculate(in)).isEqualTo(calculator.calculate(in));
    }

    @Test
    void totalIsWithinZeroToOneHundred() {
        ValueScore best = calculator.calculate(input(headphoneAttributes(50, 180, true, true), "1000",
                new BigDecimal("5000"), 1.0, 10));
        ValueScore worst = calculator.calculate(input(Map.of(), "4999",
                new BigDecimal("5000"), -1.0, 10));

        assertThat(best.total()).isBetween(0, 100);
        assertThat(worst.total()).isBetween(0, 100);
        assertThat(best.total()).isGreaterThan(worst.total());
    }

    @Test
    void batteryLifeRaisesTheSpecFitForTheBatteryPriority() {
        var shortLife = withPriorities(headphoneAttributes(10, 300, true, true), List.of("battery"));
        var longLife = withPriorities(headphoneAttributes(40, 300, true, true), List.of("battery"));

        assertThat(calculator.calculate(longLife).factors().get(0).score())
                .isGreaterThan(calculator.calculate(shortLife).factors().get(0).score());
    }

    @Test
    void numericFitIsPlacedInItsRangeAndClamped() {
        var atTop = withPriorities(headphoneAttributes(60, 300, true, true), List.of("battery"));
        var atBottom = withPriorities(headphoneAttributes(0, 300, true, true), List.of("battery"));

        assertThat(calculator.calculate(atTop).factors().get(0).score()).isEqualTo(100);
        assertThat(calculator.calculate(atBottom).factors().get(0).score()).isZero();
    }

    @Test
    void travelPriorityUsesTheContractWeightsForFoldableWeightAndAnc() {
        // foldable yes (0.5 x 1) + weight 245 g on the comfort range (0.3 x 0.7) + anc yes (0.2 x 1) = 0.91
        var travel = withPriorities(headphoneAttributes(40, 245, true, true), List.of("travel"));

        ScoreFactor spec = calculator.calculate(travel).factors().get(0);
        assertThat(spec.score()).isEqualTo(91);
        assertThat(spec.explanation()).contains("Foldable: yes", "Weight: 245 g", "Noise cancelling: yes");
    }

    @Test
    void aMissingFlagIsUnknownAndScoresZero() {
        var noAnc = withPriorities(headphoneAttributes(40, 245, null, true), List.of("anc"));

        ScoreFactor spec = calculator.calculate(noAnc).factors().get(0);
        assertThat(spec.score()).isZero();
        assertThat(spec.explanation()).isEqualTo("Noise cancelling unknown");
    }

    @Test
    void noRequestedPrioritiesUsesTheCategoryDefaults() {
        ScoreFactor spec = calculator.calculate(withPriorities(headphoneAttributes(40, 245, true, true), List.of()))
                .factors().get(0);

        assertThat(spec.explanation()).contains("Battery life: 40 h", "Weight: 245 g");
    }

    @Test
    void missingValuesProduceWarningsNotFakeValues() {
        ValueScore score = calculator.calculate(input(Map.of(), "2000", null, 0.0, 2));

        assertThat(score.warnings()).contains("Missing data: Battery life", "Missing data: Weight");
        assertThat(score.factors().get(0).explanation()).contains("Battery life unknown");
    }

    @Test
    void noReviewsGivesNeutralSentimentAndAWarning() {
        ValueScore score = calculator.calculate(input(headphoneAttributes(40, 245, true, true), "4999", null, null, 0));

        ScoreFactor sentiment = score.factors().get(1);
        assertThat(sentiment.score()).isEqualTo(50);
        assertThat(score.warnings()).contains("No reviews: sentiment is neutral");
    }

    @Test
    void priceAboveBudgetScoresZeroOnPriceFactor() {
        ValueScore score = calculator.calculate(input(headphoneAttributes(40, 245, true, true), "6000",
                new BigDecimal("5000"), 0.0, 1));

        assertThat(score.factors().get(2).score()).isZero();
        assertThat(score.factors().get(2).explanation()).isEqualTo("Above the budget.");
    }

    @Test
    void cheapestOfPeersScoresHighestOnPrice() {
        var cheap = new ScoreInput(headphones, headphoneAttributes(40, 245, true, true), new BigDecimal("2000"),
                new PriceContext(null, new BigDecimal("2000"), new BigDecimal("6000")), BATTERY_AND_COMFORT, 0.0, 1);
        var dear = new ScoreInput(headphones, headphoneAttributes(40, 245, true, true), new BigDecimal("6000"),
                new PriceContext(null, new BigDecimal("2000"), new BigDecimal("6000")), BATTERY_AND_COMFORT, 0.0, 1);

        assertThat(calculator.calculate(cheap).factors().get(2).score()).isEqualTo(100);
        assertThat(calculator.calculate(dear).factors().get(2).score()).isZero();
    }

    @Test
    void completenessCountsAttributesPriceAndReviews() {
        ValueScore full = calculator.calculate(input(headphoneAttributes(40, 245, true, true), "4999", null, 0.2, 3));

        // 7 attributes + price + reviews = 9 of 9 present
        assertThat(full.factors().get(3).score()).isEqualTo(100);
        assertThat(full.factors().get(3).explanation()).isEqualTo("9 of 9 data points present.");
    }

    @Test
    void generalListingScoresWithoutMissingHeadphoneWarnings() {
        ValueScore score = calculator.calculateGeneralListing(
                new BigDecimal("499"),
                new PriceContext(null, new BigDecimal("499"), new BigDecimal("1999")),
                null,
                0,
                true,
                true,
                true);

        // Spec 50*0.40 (20) + Sentiment 50*0.30 (15) + Price 100*0.20 (20) + Completeness 100*0.10 (10) = 65
        assertThat(score.total()).isEqualTo(65);
        assertThat(score.factors().get(0).score()).isEqualTo(50);
        assertThat(score.factors().get(0).explanation()).doesNotContain("Battery life").doesNotContain("Weight");
        assertThat(score.factors().get(3).score()).isEqualTo(100);
        assertThat(score.factors().get(3).explanation()).isEqualTo("4 of 4 listing fields present.");
        assertThat(score.warnings()).noneMatch(w -> w.startsWith("Missing data:"));
    }
}
