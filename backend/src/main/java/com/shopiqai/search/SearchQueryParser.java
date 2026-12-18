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

    private static final String CURRENCY = "(?:₹|rs\\.?\\s*|inr\\s*)?";
    private static final String NUMBER = "(\\d{1,3}(?:,\\d{2,3})+|\\d+)(\\s*k)?";

    /** A range such as "2000-4000", "2000 to 4000", "between 2000 and 4000" or "betn 2000-4000". */
    private static final Pattern RANGE = Pattern.compile(
            "(?<![\\w-])(?:between|betn|btw|from)?\\s*" + CURRENCY + NUMBER
                    + "\\s*(?:-|–|to|and|till|upto)\\s*" + CURRENCY + NUMBER + "(?![\\w-])",
            Pattern.CASE_INSENSITIVE);

    /** "above 2000", "over ₹2,000", "at least 2000", "min 2000": sets a lower bound. */
    private static final Pattern MIN_KEYWORD = Pattern.compile(
            "(?<![\\w-])(?:above|over|more than|at least|minimum|min|starting at)\\s*" + CURRENCY + NUMBER
                    + "(?![\\w-])",
            Pattern.CASE_INSENSITIVE);

    private static final long MIN_BUDGET = 100;
    private static final long MAX_BUDGET = 10_000_000;

    /** Price bounds found in the text. Either side may be {@code null}. */
    record PriceRange(BigDecimal min, BigDecimal max) {
    }

    public SearchQuery parse(String text, Category category, Collection<String> knownBrands) {
        String raw = text == null ? "" : text.trim();
        String lower = raw.toLowerCase(Locale.ROOT);
        PriceRange range = parsePriceRange(lower);
        return new SearchQuery(
                raw,
                category.key(),
                range.min(),
                range.max(),
                parsePriorities(lower, category),
                parseBrands(lower, knownBrands));
    }

    /**
     * Price bounds from the text. A range ("2000-4000", "between 2000 and 4000") sets both bounds. Otherwise
     * "above X" sets the minimum and the first remaining amount sets the maximum. Small numbers like
     * "40 hours" are ignored.
     */
    PriceRange parsePriceRange(String lower) {
        Matcher range = RANGE.matcher(lower);
        if (range.find()) {
            BigDecimal low = amount(range.group(1), range.group(2));
            BigDecimal high = amount(range.group(3), range.group(4));
            if (low != null && high != null) {
                return low.compareTo(high) <= 0 ? new PriceRange(low, high) : new PriceRange(high, low);
            }
        }

        BigDecimal min = null;
        int minStart = -1;
        int minEnd = -1;
        Matcher keyword = MIN_KEYWORD.matcher(lower);
        if (keyword.find()) {
            min = amount(keyword.group(1), keyword.group(2));
            minStart = keyword.start();
            minEnd = keyword.end();
        }

        Matcher amounts = AMOUNT.matcher(lower);
        while (amounts.find()) {
            if (min != null && amounts.start() >= minStart && amounts.end() <= minEnd) {
                continue; // this amount is the minimum, not the maximum
            }
            BigDecimal value = amount(amounts.group(1), amounts.group(2));
            if (value != null) {
                return new PriceRange(min, value);
            }
        }
        return new PriceRange(min, null);
    }

    /** An amount in INR, or {@code null} when it is outside the plausible price range. */
    private static BigDecimal amount(String digits, String thousandsMarker) {
        BigDecimal value = new BigDecimal(digits.replace(",", ""));
        if (thousandsMarker != null) {
            value = value.multiply(BigDecimal.valueOf(1000));
        }
        if (value.compareTo(BigDecimal.valueOf(MIN_BUDGET)) < 0
                || value.compareTo(BigDecimal.valueOf(MAX_BUDGET)) > 0) {
            return null;
        }
        return value.setScale(2);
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
