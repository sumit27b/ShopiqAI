package com.shopiqai.search;

import com.shopiqai.assistant.ChatTurn;
import com.shopiqai.assistant.LlmClient;
import com.shopiqai.scoring.ScoredProduct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writes a short, grounded summary of search results with a language model. The model sees only the listed
 * products with their prices and value scores, and may refer to them only by number. A reply that cites a
 * number with no matching product, or that is empty, is rejected so the caller shows the rule-based summary.
 */
@Component
public class AiSearchExplainer {

    private static final Logger log = LoggerFactory.getLogger(AiSearchExplainer.class);
    private static final Pattern PRODUCT_REFERENCE = Pattern.compile("\\[(\\d+)]");
    private static final int MAX_PRODUCTS = 5;
    private static final int MAX_SUMMARY_CHARS = 700;

    private static final String SYSTEM_PROMPT = """
            You write the summary for a shopping search. Write two or three short sentences in plain English.
            Refer to products only by their number in square brackets, such as [1].
            Use only the prices and value scores given. Do not invent specifications, reviews or prices.
            If two products trade off against each other, say so. If there are few results, suggest one next step, such as widening the budget.
            Plain text only, no markdown.
            """;

    private final LlmClient llm;

    public AiSearchExplainer(LlmClient llm) {
        this.llm = llm;
    }

    /** Empty when the model is unavailable, fails, or writes a reply that does not match the products. */
    public Optional<String> explain(SearchQuery query, List<ScoredProduct> results) {
        if (!llm.isConfigured() || results.isEmpty()) {
            return Optional.empty();
        }
        List<ScoredProduct> shown = results.subList(0, Math.min(MAX_PRODUCTS, results.size()));
        try {
            String reply = llm.complete(List.of(ChatTurn.system(SYSTEM_PROMPT), ChatTurn.user(userMessage(query, shown))));
            return validated(reply.trim(), shown.size());
        } catch (RuntimeException e) {
            log.warn("AI summary failed; showing the rule-based summary: {}", e.getMessage());
            return Optional.empty();
        }
    }

    static String userMessage(SearchQuery query, List<ScoredProduct> shown) {
        StringBuilder message = new StringBuilder("Request: \"").append(query.text()).append("\"\n");
        if (query.minBudget() != null) message.append("Lowest price asked: ₹").append(plain(query.minBudget())).append('\n');
        if (query.budget() != null) message.append("Highest price asked: ₹").append(plain(query.budget())).append('\n');
        message.append("Products:\n");
        for (int i = 0; i < shown.size(); i++) {
            ScoredProduct product = shown.get(i);
            message.append('[').append(i + 1).append("] ").append(product.displayName())
                    .append(" | price ₹").append(plain(product.price()))
                    .append(" | value score ").append(product.score().total()).append("/100\n");
        }
        return message.toString();
    }

    static Optional<String> validated(String reply, int productCount) {
        if (reply.isEmpty() || reply.contains("```") || reply.length() > MAX_SUMMARY_CHARS) {
            return Optional.empty();
        }
        Matcher references = PRODUCT_REFERENCE.matcher(reply);
        while (references.find()) {
            int number = Integer.parseInt(references.group(1));
            if (number < 1 || number > productCount) {
                return Optional.empty();
            }
        }
        return Optional.of(reply);
    }

    private static String plain(java.math.BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
    }
}
