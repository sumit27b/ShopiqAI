package com.shopiqai.reviews;

import com.shopiqai.domain.Review;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewThemeAnalyzerTest {

    private final ReviewThemeAnalyzer analyzer = new ReviewThemeAnalyzer();

    @Test
    void themeSentimentReflectsTheSentenceThatMentionsIt() {
        var reviews = List.of(
                new Review(5, "Battery lasts well over a long trip. Sound is crisp."),
                new Review(2, "Battery is weak and dies fast. Comfort is great."));

        var insights = analyzer.analyse("1", reviews);

        var battery = insights.themes().stream().filter(t -> t.theme().equals("Battery")).findFirst().orElseThrow();
        assertThat(battery.mentions()).isEqualTo(2);
        assertThat(battery.positive()).isEqualTo(1);
        assertThat(battery.negative()).isEqualTo(1);
        assertThat(battery.positivePercent() + battery.neutralPercent() + battery.negativePercent()).isEqualTo(100);
    }

    @Test
    void sampleSizeIsTheNumberOfReviews() {
        var insights = analyzer.analyse("7", List.of(new Review(4, "Fine."), new Review(3, "Okay.")));

        assertThat(insights.reviewsAnalysed()).isEqualTo(2);
        assertThat(insights.productId()).isEqualTo("7");
        assertThat(insights.themes()).hasSize(5);
    }

    @Test
    void negationFlipsSentiment() {
        assertThat(analyzer.sentencePolarity("The sound is not good")).isNegative();
        assertThat(analyzer.sentencePolarity("The sound is good")).isPositive();
    }

    @Test
    void themeWithNoMentionsHasZeroPercentages() {
        var insights = analyzer.analyse("1", List.of(new Review(4, "Nice fit and comfy.")));

        var sound = insights.themes().stream().filter(t -> t.theme().equals("Sound")).findFirst().orElseThrow();
        assertThat(sound.mentions()).isZero();
        assertThat(sound.positivePercent()).isZero();
    }

    @Test
    void netSentimentIsNullWithoutReviewsAndSignedOtherwise() {
        assertThat(analyzer.netSentiment(List.of())).isNull();
        assertThat(analyzer.netSentiment(List.of(
                new Review(5, "Excellent and solid."),
                new Review(1, "Poor and flimsy.")))).isZero();
        assertThat(analyzer.netSentiment(List.of(new Review(5, "Great and comfortable."))))
                .isEqualTo(1.0);
    }
}
