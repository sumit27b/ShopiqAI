package com.shopiqai.matching;

import com.shopiqai.matching.ProductMatcher.Decision;
import com.shopiqai.matching.ProductMatcher.Identity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProductMatcherTest {

    private final ProductMatcher matcher = new ProductMatcher(0.5);

    @Test
    void sameBrandAndModelWithSimilarTitlesAreMerged() {
        var a = new Identity("Sonaro", "Pulse X3", "Sonaro Pulse X3 Wireless ANC Headphones");
        var b = new Identity("Sonaro", "Pulse X3", "Sonaro Pulse X3 Bluetooth Over-Ear Headset");

        var result = matcher.decide(a, b);

        assertThat(result.decision()).isEqualTo(Decision.MERGE);
        assertThat(result.titleSimilarity()).isEqualTo(1.0);
    }

    @Test
    void similarTitleWithDifferentModelStaysSeparate() {
        var x3 = new Identity("Sonaro", "Pulse X3", "Sonaro Pulse X3 Wireless Headphones");
        var x4 = new Identity("Sonaro", "Pulse X4", "Sonaro Pulse X4 Wireless Headphones");

        var result = matcher.decide(x3, x4);

        assertThat(result.decision()).isNotEqualTo(Decision.MERGE);
        assertThat(result.decision()).isEqualTo(Decision.REVIEW); // one edit apart: flagged, never merged
        assertThat(result.modelDistance()).isEqualTo(1);
    }

    @Test
    void unrelatedModelsStaySeparateWithoutAFlag() {
        var mini = new Identity("Sonaro", "Pulse Mini", "Sonaro Pulse Mini Bluetooth On-Ear Headphones");
        var x3 = new Identity("Sonaro", "Pulse X3", "Sonaro Pulse X3 Wireless ANC Headphones");

        assertThat(matcher.decide(mini, x3).decision()).isEqualTo(Decision.SEPARATE);
    }

    @Test
    void differentBrandsNeverMerge() {
        var a = new Identity("Sonaro", "Pulse X3", "Pulse X3 Headphones");
        var b = new Identity("Bassfield", "Pulse X3", "Pulse X3 Headphones");

        assertThat(matcher.decide(a, b).decision()).isEqualTo(Decision.SEPARATE);
    }

    @Test
    void sameModelWithDissimilarTitlesIsFlaggedNotMerged() {
        var a = new Identity("Sonaro", "Pulse X3", "Sonaro Pulse X3 Wireless ANC Headphones");
        var b = new Identity("Sonaro", "Pulse X3", "Sonaro Sport Earbuds Limited Edition");

        assertThat(matcher.decide(a, b).decision()).isEqualTo(Decision.REVIEW);
    }

    @Test
    void missingModelCodeIsNeverMerged() {
        var a = new Identity("Sonaro", "", "Sonaro Headphones");
        var b = new Identity("Sonaro", "", "Sonaro Headphones");

        assertThat(matcher.decide(a, b).decision()).isEqualTo(Decision.SEPARATE);
    }

    @Test
    void modelKeysIgnorePunctuationAndCase() {
        assertThat(ProductMatcher.key("PULSE-X3")).isEqualTo("pulsex3");
        assertThat(ProductMatcher.key("Pulse X3")).isEqualTo("pulsex3");
        assertThat(ProductMatcher.key(null)).isEmpty();
    }

    @Test
    void levenshteinCountsEdits() {
        assertThat(ProductMatcher.levenshtein("aero2", "aeroii")).isEqualTo(2);
        assertThat(ProductMatcher.levenshtein("x3", "x4")).isEqualTo(1);
        assertThat(ProductMatcher.levenshtein("same", "same")).isZero();
    }
}
