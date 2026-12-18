package com.shopiqai.search;

import com.shopiqai.assistant.ChatTurn;
import com.shopiqai.assistant.LlmClient;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.CategoryRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Reads a free-text shopping request into search fields with a language model: the product to search for,
 * the category, the price range and the priorities the user asked for.
 *
 * <p>The model only interprets. Every price it returns must appear in the user's own text, otherwise it is
 * dropped, so a price is never invented. Categories and priorities must be known keys. Brands are not taken
 * from the model at all; the caller gets them from the catalogue-based parser. If the model is absent, fails,
 * or returns something unusable, the result is empty and the caller uses the rule-based reading.
 */
@Component
public class AiQueryInterpreter {

    private static final Logger log = LoggerFactory.getLogger(AiQueryInterpreter.class);
    private static final BigDecimal MIN_PRICE = BigDecimal.valueOf(100);
    private static final BigDecimal MAX_PRICE = BigDecimal.valueOf(10_000_000);
    private static final int MAX_PRODUCT_QUERY_CHARS = 80;

    private final LlmClient llm;
    private final CategoryRegistry categories;
    private final ObjectMapper json = new ObjectMapper();

    public AiQueryInterpreter(LlmClient llm, CategoryRegistry categories) {
        this.llm = llm;
        this.categories = categories;
    }

    /** {@code true} when a language model is configured and could be asked. */
    public boolean isAvailable() {
        return llm.isConfigured();
    }

    /**
     * @param text             the shopper's request, as typed
     * @param explicitCategory a category the user picked in the UI, or {@code null} to let the model choose
     * @return the reading, with an empty brand list, or empty when the model is unavailable or unusable
     */
    public Optional<SearchQuery> interpret(String text, String explicitCategory) {
        if (!isAvailable() || text == null || text.isBlank()) {
            return Optional.empty();
        }
        try {
            String reply = llm.complete(List.of(ChatTurn.system(systemPrompt()), ChatTurn.user(text)));
            return parse(reply, text, explicitCategory);
        } catch (RuntimeException e) {
            log.warn("AI query interpretation failed; using rule-based parsing: {}", e.getMessage());
            return Optional.empty();
        }
    }

    String systemPrompt() {
        StringBuilder prompt = new StringBuilder("""
                You read a shopper's request and turn it into search fields. Reply with one JSON object and nothing else.
                Fields:
                - "productQuery": the product being searched, without price words. Example: "running shoes".
                - "category": one of the category keys below, or null if none fits.
                - "minBudget": the lowest price in INR the user asked for, or null.
                - "maxBudget": the highest price in INR the user asked for, or null.
                - "priorities": keys from the chosen category's list that the user asked for. Empty if none.
                Price rules:
                - Use only amounts the user wrote. Never guess or add a price.
                - "2000-4000", "2000 to 4000", "between 2000 and 4000" and "betn 2000-4000" give minBudget 2000 and maxBudget 4000.
                - "under 5k", "below 5000" and "upto 5000" give maxBudget only. "above 2000", "over 2000" and "at least 2000" give minBudget only.
                - "5k" means 5000.
                Categories:
                """);
        for (Category category : categories.all()) {
            prompt.append("- key=").append(category.key())
                    .append(" (").append(category.label()).append("); priorities: ")
                    .append(String.join(", ", category.priorities().keySet())).append('\n');
        }
        return prompt.toString();
    }

    Optional<SearchQuery> parse(String reply, String text, String explicitCategory) {
        JsonNode root = readObject(reply);
        if (root == null) {
            log.warn("AI query reply was not a JSON object; using rule-based parsing");
            return Optional.empty();
        }
        Category category = resolveCategory(explicitCategory, textValue(root.path("category")), text);

        BigDecimal min = verifiedPrice(root.path("minBudget"), text);
        BigDecimal max = verifiedPrice(root.path("maxBudget"), text);
        if (min != null && max != null && min.compareTo(max) > 0) {
            BigDecimal swap = min;
            min = max;
            max = swap;
        }

        List<String> priorities = new ArrayList<>();
        for (JsonNode key : root.path("priorities")) {
            String candidate = key.isString() ? key.stringValue().trim() : null;
            if (candidate != null && category.priorities().containsKey(candidate) && !priorities.contains(candidate)) {
                priorities.add(candidate);
            }
        }

        String productQuery = textValue(root.path("productQuery"));
        String searchText = productQuery == null || productQuery.isBlank() ? text : clip(productQuery.trim());
        return Optional.of(new SearchQuery(searchText, category.key(), min, max, priorities, List.of()));
    }

    private Category resolveCategory(String explicit, String modelChoice, String text) {
        if (explicit != null && !explicit.isBlank()) {
            Optional<Category> picked = categories.find(explicit.trim());
            if (picked.isPresent()) return picked.get();
        }
        if (modelChoice != null) {
            Optional<Category> chosen = categories.find(modelChoice.trim());
            if (chosen.isPresent()) return chosen.get();
        }
        return categories.resolveForSearch(null, text);
    }

    /**
     * A price the model returned, kept only if it is a plausible INR amount and appears in the user's text
     * (as "2000", "2,000" or "2k"). Anything else is dropped.
     */
    private static BigDecimal verifiedPrice(JsonNode node, String text) {
        BigDecimal value = null;
        if (node.isNumber()) {
            value = node.decimalValue();
        } else if (node.isString()) {
            try {
                value = new BigDecimal(node.stringValue().replace(",", "").trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (value == null || value.compareTo(MIN_PRICE) < 0 || value.compareTo(MAX_PRICE) > 0) {
            return null;
        }
        String compact = text.toLowerCase(Locale.ROOT).replace(",", "").replace(" ", "");
        String plain = value.stripTrailingZeros().toPlainString();
        boolean inText = compact.contains(plain)
                || (value.remainder(BigDecimal.valueOf(1000)).signum() == 0
                && compact.contains(value.divide(BigDecimal.valueOf(1000)).toPlainString() + "k"));
        return inText ? value.setScale(2) : null;
    }

    private JsonNode readObject(String reply) {
        if (reply == null) return null;
        int start = reply.indexOf('{');
        int end = reply.lastIndexOf('}');
        if (start < 0 || end <= start) return null;
        try {
            JsonNode node = json.readTree(reply.substring(start, end + 1));
            return node.isObject() ? node : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String textValue(JsonNode node) {
        return node.isString() ? node.stringValue() : null;
    }

    private static String clip(String value) {
        return value.length() <= MAX_PRODUCT_QUERY_CHARS ? value : value.substring(0, MAX_PRODUCT_QUERY_CHARS);
    }
}
