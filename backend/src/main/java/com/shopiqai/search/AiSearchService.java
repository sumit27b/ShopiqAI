package com.shopiqai.search;

import com.shopiqai.scoring.ScoredProduct;
import com.shopiqai.search.SearchService.SearchResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * AI-assisted search. The model reads the request (category, price range, priorities) and writes the summary;
 * the search itself is the same deterministic search as {@link SearchService}, so prices and scores are never
 * decided by the model. Without a model, or when the model fails, the rule-based reading and summary are used
 * and the response says so.
 */
@Service
public class AiSearchService {

    /** Who produced a part of the answer: the language model, or the built-in rules. */
    public static final String BY_AI = "ai";
    public static final String BY_RULES = "rules";

    /**
     * @param search       the search results, exactly as the deterministic search returns them
     * @param understoodBy {@code ai} or {@code rules}: how the request was read
     * @param summary      a short description of the results
     * @param summarizedBy {@code ai} or {@code rules}: how the summary was written
     * @param aiAvailable  whether a language model is configured on the server
     */
    public record AiSearchResponse(SearchResponse search, String understoodBy, String summary, String summarizedBy,
                                   boolean aiAvailable) {
    }

    private final SearchService search;
    private final AiQueryInterpreter interpreter;
    private final AiSearchExplainer explainer;

    public AiSearchService(SearchService search, AiQueryInterpreter interpreter, AiSearchExplainer explainer) {
        this.search = search;
        this.interpreter = interpreter;
        this.explainer = explainer;
    }

    /**
     * @param text           the request as typed
     * @param categoryKey    a category picked in the UI, or blank to let the request decide
     * @param budgetOverride a maximum price from the UI, which wins over one written in the text
     */
    public AiSearchResponse search(String text, String categoryKey, BigDecimal budgetOverride) {
        if (budgetOverride != null && budgetOverride.signum() <= 0) {
            throw new IllegalArgumentException("budget must be positive");
        }
        SearchQuery rules = search.interpretRules(text, categoryKey);

        Optional<SearchQuery> reading = interpreter.interpret(text, categoryKey);
        SearchQuery understood = reading.map(ai -> merge(ai, rules)).orElse(rules);
        String understoodBy = reading.isPresent() ? BY_AI : BY_RULES;

        BigDecimal budget = budgetOverride != null ? budgetOverride : understood.budget();
        BigDecimal minBudget = understood.minBudget();
        if (budgetOverride != null && minBudget != null && minBudget.compareTo(budgetOverride) > 0) {
            minBudget = null; // a UI maximum below the text's minimum leaves no range to search
        }
        SearchQuery finalQuery = new SearchQuery(understood.text(), understood.category(), minBudget, budget,
                understood.priorities(), understood.brands());

        SearchResponse response = search.searchStructured(finalQuery);

        Optional<String> aiSummary = explainer.explain(finalQuery, response.results());
        String summary = aiSummary.orElseGet(() -> ruleSummary(finalQuery, response.results()));
        String summarizedBy = aiSummary.isPresent() ? BY_AI : BY_RULES;
        return new AiSearchResponse(response, understoodBy, summary, summarizedBy, interpreter.isAvailable());
    }

    /**
     * The model's reading, with gaps filled from the rules only when the model left a field empty. The rules
     * read the user's own words, so this never adds a price the user did not write.
     */
    static SearchQuery merge(SearchQuery ai, SearchQuery rules) {
        boolean sameCategory = ai.category().equals(rules.category());
        BigDecimal min = ai.minBudget() != null ? ai.minBudget() : rules.minBudget();
        BigDecimal max = ai.budget() != null ? ai.budget() : rules.budget();
        if (min != null && max != null && min.compareTo(max) > 0) {
            min = null; // the two sources disagree about the range; keep the stated maximum
        }
        List<String> priorities = ai.priorities().isEmpty() && sameCategory ? rules.priorities() : ai.priorities();
        List<String> brands = sameCategory ? rules.brands() : List.of();
        return new SearchQuery(ai.text(), ai.category(), min, max, priorities, brands);
    }

    /** Deterministic summary, used when the model is absent or its summary was rejected. */
    static String ruleSummary(SearchQuery query, List<ScoredProduct> results) {
        if (results.isEmpty()) {
            return "No products matched this request. Try a wider price range or a broader product name.";
        }
        String range = priceRange(query);
        ScoredProduct top = results.get(0);
        return "Found " + results.size() + " products" + (range.isEmpty() ? "" : " " + range)
                + ". Top value pick: " + top.displayName() + " at ₹" + top.price().stripTrailingZeros().toPlainString()
                + " (score " + top.score().total() + "/100).";
    }

    private static String priceRange(SearchQuery query) {
        if (query.minBudget() != null && query.budget() != null) {
            return "between ₹" + query.minBudget().stripTrailingZeros().toPlainString()
                    + " and ₹" + query.budget().stripTrailingZeros().toPlainString();
        }
        if (query.budget() != null) return "under ₹" + query.budget().stripTrailingZeros().toPlainString();
        if (query.minBudget() != null) return "above ₹" + query.minBudget().stripTrailingZeros().toPlainString();
        return "";
    }
}
