package com.shopiqai.search;

import com.shopiqai.domain.Category;
import com.shopiqai.domain.Priority;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic parsing of a free-text request into budget, priorities and brands.
 *
 * <p>This is intentionally rule-based: the PRD requires that prices and budgets are never decided
 * by the language model, and these rules are unit-tested. Priority words come from the category's
 * definition, so a new category needs no parser change.
 */
public class SearchQueryParser {

    /**
     * An amount: optional currency marker, digits with optional thousands separators, optional "k".
     * The lookbehind and lookahead stop model codes such as "1000XM5" or "WH-1000" from matching.
     */
    private static final Pattern AMOUNT = Pattern.compile(
            "(?<![\\w-])(?:₹|rs\\.?\\s*|inr\\s*)?(\\d{1,3}(?:,\\d{2,3})+|\\d+)(\\s*k)?(?![\\w-])",
            Pattern.CASE_INSENSITIVE);

    private static final long MIN_BUDGET = 100;
    private static final long MAX_BUDGET = 10_000_000;

    public SearchQuery parse(String text, Category category, Collection<String> knownBrands) {
        String raw = text == null ? "" : text.trim();
        String lower = raw.toLowerCase(Locale.ROOT);
        return new SearchQuery(
                raw,
                category.key(),
                parseBudget(lower),
                parsePriorities(lower, category),
                parseBrands(lower, knownBrands));
    }

    /** First amount of at least {@value #MIN_BUDGET} INR. Small numbers like "40 hours" are ignored. */
    BigDecimal parseBudget(String lower) {
        Matcher matcher = AMOUNT.matcher(lower);
        while (matcher.find()) {
            String digits = matcher.group(1).replace(",", "");
            BigDecimal value = new BigDecimal(digits);
            if (matcher.group(2) != null) {
                value = value.multiply(BigDecimal.valueOf(1000));
            }
            if (value.compareTo(BigDecimal.valueOf(MIN_BUDGET)) >= 0
                    && value.compareTo(BigDecimal.valueOf(MAX_BUDGET)) <= 0) {
                return value.setScale(2);
            }
        }
        return null;
    }

    /**
     * Priority keys whose words appear in the text. Longer words are matched first, and each matched span is
     * blanked out, so a shorter word inside a longer match cannot select a second priority.
     *
     * @return keys in the category's own order
     */
    List<String> parsePriorities(String lower, Category category) {
        List<Map.Entry<String, String>> words = new ArrayList<>(); // normalised word -> priority key
        for (Priority priority : category.priorities().values()) {
            for (String word : priority.words()) {
                words.add(Map.entry(Category.normaliseWord(word), priority.key()));
            }
        }
        words.sort((a, b) -> Integer.compare(b.getKey().length(), a.getKey().length()));

        Set<String> found = new HashSet<>();
        String working = lower;
        for (Map.Entry<String, String> entry : words) {
            Matcher matcher = wholeWord(entry.getKey()).matcher(working);
            char[] blanked = null;
            while (matcher.find()) {
                found.add(entry.getValue());
                if (blanked == null) {
                    blanked = working.toCharArray();
                }
                Arrays.fill(blanked, matcher.start(), matcher.end(), ' ');
            }
            if (blanked != null) {
                working = new String(blanked);
            }
        }
        return category.priorityKeys().stream().filter(found::contains).toList();
    }

    private static Pattern wholeWord(String word) {
        return Pattern.compile("(?<![\\p{L}\\p{N}_])" + Pattern.quote(word) + "(?![\\p{L}\\p{N}_])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    List<String> parseBrands(String lower, Collection<String> knownBrands) {
        return knownBrands.stream()
                .filter(brand -> !brand.isBlank())
                .filter(brand -> Pattern.compile("\\b" + Pattern.quote(brand.toLowerCase(Locale.ROOT)) + "\\b")
                        .matcher(lower).find())
                .toList();
    }
}
