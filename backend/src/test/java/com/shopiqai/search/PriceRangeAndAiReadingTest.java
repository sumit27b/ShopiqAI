package com.shopiqai.search;

import com.shopiqai.assistant.ChatTurn;
import com.shopiqai.assistant.LlmClient;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.CategoryRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import reactor.core.publisher.Flux;

import java.math.BigDecimal;
import java.util.List;

import static com.shopiqai.support.Fixtures.headphones;
import static com.shopiqai.support.Fixtures.headphonesRegistry;
import static org.assertj.core.api.Assertions.assertThat;

class PriceRangeAndAiReadingTest {

    private final SearchQueryParser parser = new SearchQueryParser();
    private final Category headphones = headphones();
    private final List<String> brands = List.of("Sonaro", "Bassfield");

    @Test
    void readsADashedRangeWithSpaces() {
        var query = parser.parse("running shoes price betn 2000- 4000", headphones, brands);

        assertThat(query.minBudget()).isEqualByComparingTo("2000");
        assertThat(query.budget()).isEqualByComparingTo("4000");
    }

    @Test
    void readsBetweenAndToRanges() {
        var between = parser.parse("shoes between 2000 and 4000", headphones, brands);
        var to = parser.parse("shoes 2k to 4k", headphones, brands);

        assertThat(between.minBudget()).isEqualByComparingTo("2000");
        assertThat(between.budget()).isEqualByComparingTo("4000");
        assertThat(to.minBudget()).isEqualByComparingTo("2000");
        assertThat(to.budget()).isEqualByComparingTo("4000");
    }

    @Test
    void aboveSetsOnlyAMinimum() {
        var query = parser.parse("headphones above 2000", headphones, brands);

        assertThat(query.minBudget()).isEqualByComparingTo("2000");
        assertThat(query.budget()).isNull();
    }

    @Test
    void aboveAndUnderTogetherSetBothBounds() {
        var query = parser.parse("headphones above 2000 under 4000", headphones, brands);

        assertThat(query.minBudget()).isEqualByComparingTo("2000");
        assertThat(query.budget()).isEqualByComparingTo("4000");
    }

    @Test
    void aModelCodeIsNotARange() {
        var query = parser.parse("Sonaro WH-1000XM5 under 20000", headphones, brands);

        assertThat(query.minBudget()).isNull();
        assertThat(query.budget()).isEqualByComparingTo("20000");
    }

    @Test
    void readsTheAiReplyWhenItIsWrappedInProse() {
        var reading = interpreter().parse("""
                Here you go:
                {"productQuery": "running shoes", "category": "headphones", "minBudget": 2000, "maxBudget": 4000,
                 "priorities": ["nonsense"]}
                """, "running shoes price betn 2000- 4000", null);

        assertThat(reading).isPresent();
        assertThat(reading.get().text()).isEqualTo("running shoes");
        assertThat(reading.get().minBudget()).isEqualByComparingTo("2000");
        assertThat(reading.get().budget()).isEqualByComparingTo("4000");
        assertThat(reading.get().priorities()).as("unknown priority keys are dropped").isEmpty();
    }

    @Test
    void dropsAPriceThatIsNotInTheUsersText() {
        var reading = interpreter().parse(
                "{\"productQuery\": \"shoes\", \"minBudget\": null, \"maxBudget\": 9999}",
                "running shoes", null);

        assertThat(reading).isPresent();
        assertThat(reading.get().budget()).as("9999 was never written by the user").isNull();
    }

    @Test
    void acceptsAPriceWrittenAsKiloSuffix() {
        var reading = interpreter().parse(
                "{\"productQuery\": \"shoes\", \"minBudget\": 2000, \"maxBudget\": 4000}",
                "shoes 2k-4k", null);

        assertThat(reading.get().minBudget()).isEqualByComparingTo("2000");
        assertThat(reading.get().budget()).isEqualByComparingTo("4000");
    }

    @Test
    void aReplyThatIsNotJsonIsRejected() {
        assertThat(interpreter().parse("Sure, I can help with that!", "shoes", null)).isEmpty();
    }

    @Test
    void aSummaryThatCitesAMissingProductIsRejected() {
        assertThat(AiSearchExplainer.validated("Try [1] for value and [3] for comfort.", 2)).isEmpty();
        assertThat(AiSearchExplainer.validated("Try [1] for value and [2] for comfort.", 2)).isPresent();
        assertThat(AiSearchExplainer.validated("```json {}```", 2)).isEmpty();
    }

    @Test
    void brandsFromTheRulesAreKeptOnlyForTheSameCategory() {
        var ai = new SearchQuery("shoes", "headphones", null, null, List.of(), List.of());
        var rules = new SearchQuery("sonaro shoes", "headphones", null, null, List.of(), List.of("Sonaro"));
        var rulesInOtherCategory = new SearchQuery("sonaro shoes", "speakers", null, null, List.of(),
                List.of("Sonaro"));

        assertThat(AiSearchService.merge(ai, rules).brands()).containsExactly("Sonaro");
        assertThat(AiSearchService.merge(ai, rulesInOtherCategory).brands()).isEmpty();
    }

    @Test
    void mergeFillsOnlyMissingBoundsFromTheRules() {
        var ai = new SearchQuery("shoes", "headphones", new BigDecimal("2000"), null, List.of(), List.of());
        var rules = new SearchQuery("shoes", "headphones", null, new BigDecimal("4000"), List.of(), List.of());

        var merged = AiSearchService.merge(ai, rules);

        assertThat(merged.minBudget()).isEqualByComparingTo("2000");
        assertThat(merged.budget()).isEqualByComparingTo("4000");
    }

    private static AiQueryInterpreter interpreter() {
        CategoryRegistry registry = headphonesRegistry();
        return new AiQueryInterpreter(new StubLlm(), registry);
    }

    /** Never called by the parsing tests; only here so the interpreter can be constructed. */
    private static final class StubLlm implements LlmClient {
        @Override
        public boolean isConfigured() {
            return true;
        }

        @Override
        public Flux<String> stream(List<ChatTurn> turns, List<ToolCallback> tools) {
            return Flux.error(new IllegalStateException("not used in parsing tests"));
        }
    }
}
