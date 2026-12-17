package com.shopiqai.search;

import com.shopiqai.domain.Preference;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SearchQueryParserTest {

    private final SearchQueryParser parser = new SearchQueryParser();
    private final List<String> brands = List.of("Sonaro", "Bassfield", "Veda", "Trekka", "Quietly");

    @Test
    void readsIndianRupeeBudgetWithSeparators() {
        var query = parser.parse("headphones under ₹5,000 for travel", brands);

        assertThat(query.budget()).isEqualByComparingTo(new BigDecimal("5000"));
    }

    @Test
    void readsKiloSuffixAndRsPrefix() {
        assertThat(parser.parse("around 5k", brands).budget()).isEqualByComparingTo("5000");
        assertThat(parser.parse("Rs 3000 max", brands).budget()).isEqualByComparingTo("3000");
    }

    @Test
    void ignoresBatteryHoursAndModelCodesWhenLookingForBudget() {
        var query = parser.parse("40 hours battery, WH-1000XM5 style", brands);

        assertThat(query.budget()).isNull();
    }

    @Test
    void budgetIsFoundEvenWhenModelCodeComesFirst() {
        var query = parser.parse("WH-1000XM5 or under 20000", brands);

        assertThat(query.budget()).isEqualByComparingTo("20000");
    }

    @Test
    void detectsPreferencesFromNaturalLanguage() {
        var query = parser.parse("I need headphones under 5000 for travel. Battery life and comfort are important.",
                brands);

        assertThat(query.preferences()).containsExactlyInAnyOrder(
                Preference.TRAVEL, Preference.BATTERY, Preference.COMFORT);
    }

    @Test
    void detectsNoiseCancellingPhrasings() {
        assertThat(parser.parse("need noise cancelling", brands).preferences()).contains(Preference.ANC);
        assertThat(parser.parse("ANC please", brands).preferences()).contains(Preference.ANC);
    }

    @Test
    void detectsKnownBrandsCaseInsensitivelyAsWholeWords() {
        var query = parser.parse("something like the sonaro pulse", brands);

        assertThat(query.brands()).containsExactly("Sonaro");
        assertThat(parser.parse("soundaro headphones", brands).brands()).isEmpty();
    }

    @Test
    void unknownBrandWordIsIgnoredRatherThanInventedAsABrand() {
        var query = parser.parse("Zenith headphones under 5000", brands);

        assertThat(query.brands()).isEmpty();
    }

    @Test
    void emptyTextParsesToNothing() {
        var query = parser.parse("   ", brands);

        assertThat(query.budget()).isNull();
        assertThat(query.preferences()).isEmpty();
        assertThat(query.brands()).isEmpty();
    }
}
