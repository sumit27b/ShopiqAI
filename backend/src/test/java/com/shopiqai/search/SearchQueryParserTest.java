package com.shopiqai.search;

import com.shopiqai.domain.Category;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static com.shopiqai.support.Fixtures.headphones;
import static com.shopiqai.support.Fixtures.twoCategoryRegistry;
import static org.assertj.core.api.Assertions.assertThat;

class SearchQueryParserTest {

    private final SearchQueryParser parser = new SearchQueryParser();
    private final Category headphones = headphones();
    private final List<String> brands = List.of("Sonaro", "Bassfield", "Veda", "Trekka", "Quietly");

    @Test
    void readsIndianRupeeBudgetWithSeparators() {
        var query = parser.parse("headphones under ₹5,000 for travel", headphones, brands);

        assertThat(query.budget()).isEqualByComparingTo(new BigDecimal("5000"));
        assertThat(query.category()).isEqualTo("headphones");
    }

    @Test
    void readsKiloSuffixAndRsPrefix() {
        assertThat(parser.parse("around 5k", headphones, brands).budget()).isEqualByComparingTo("5000");
        assertThat(parser.parse("Rs 3000 max", headphones, brands).budget()).isEqualByComparingTo("3000");
    }

    @Test
    void ignoresBatteryHoursAndModelCodesWhenLookingForBudget() {
        var query = parser.parse("40 hours battery, WH-1000XM5 style", headphones, brands);

        assertThat(query.budget()).isNull();
    }

    @Test
    void budgetIsFoundEvenWhenModelCodeComesFirst() {
        var query = parser.parse("WH-1000XM5 or under 20000", headphones, brands);

        assertThat(query.budget()).isEqualByComparingTo("20000");
    }

    @Test
    void detectsPrioritiesFromNaturalLanguageInTheCategoriesOrder() {
        var query = parser.parse("I need headphones under 5000 for travel. Battery life and comfort are important.",
                headphones, brands);

        assertThat(query.priorities()).containsExactly("battery", "comfort", "travel");
    }

    @Test
    void detectsNoiseCancellingPhrasings() {
        assertThat(parser.parse("need noise cancelling", headphones, brands).priorities()).contains("anc");
        assertThat(parser.parse("ANC please", headphones, brands).priorities()).contains("anc");
    }

    @Test
    void priorityWordsComeFromTheCategoryNotFromCode() {
        Category speakers = twoCategoryRegistry().require("speakers");

        assertThat(parser.parse("loud portable speaker", speakers, brands).priorities())
                .containsExactly("sound", "portable");
        assertThat(parser.parse("wireless headphones", speakers, brands).priorities()).containsExactly("wireless");
        assertThat(parser.parse("battery and comfort", speakers, brands).priorities()).isEmpty();
    }

    @Test
    void detectsKnownBrandsCaseInsensitivelyAsWholeWords() {
        var query = parser.parse("something like the sonaro pulse", headphones, brands);

        assertThat(query.brands()).containsExactly("Sonaro");
        assertThat(parser.parse("soundaro headphones", headphones, brands).brands()).isEmpty();
    }

    @Test
    void unknownBrandWordIsIgnoredRatherThanInventedAsABrand() {
        var query = parser.parse("Zenith headphones under 5000", headphones, brands);

        assertThat(query.brands()).isEmpty();
    }

    @Test
    void emptyTextParsesToNothingButTheCategory() {
        var query = parser.parse("   ", headphones, brands);

        assertThat(query.budget()).isNull();
        assertThat(query.priorities()).isEmpty();
        assertThat(query.brands()).isEmpty();
        assertThat(query.category()).isEqualTo("headphones");
    }
}
