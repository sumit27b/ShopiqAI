package com.shopiqai.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The loaded categories, in file order. The first category is the default.
 *
 * <p>Pure logic: it holds the definitions and answers lookups. Reading the file is the loader's job.
 */
public final class CategoryRegistry {

    private final List<Category> categories;
    private final Map<String, Category> byKey;
    /** Detection pattern per category, index-aligned with {@link #categories}. */
    private final List<Pattern> detectionPatterns;

    private CategoryRegistry(List<Category> categories) {
        this.categories = List.copyOf(categories);
        Map<String, Category> keyed = new LinkedHashMap<>();
        List<Pattern> patterns = new ArrayList<>();
        for (Category category : this.categories) {
            if (keyed.put(category.key(), category) != null) {
                throw new IllegalArgumentException("Duplicate category key: " + category.key());
            }
            patterns.add(detectionPattern(category));
        }
        this.byKey = Collections.unmodifiableMap(keyed);
        this.detectionPatterns = List.copyOf(patterns);
    }

    /**
     * @throws IllegalArgumentException when the list is empty or two categories share a key
     */
    public static CategoryRegistry of(List<Category> categories) {
        if (categories == null || categories.isEmpty()) {
            throw new IllegalArgumentException("Define at least one category");
        }
        return new CategoryRegistry(categories);
    }

    public List<Category> all() {
        return categories;
    }

    public Category defaultCategory() {
        return categories.get(0);
    }

    public Optional<Category> find(String key) {
        return Optional.ofNullable(byKey.get(key));
    }

    /**
     * @throws IllegalArgumentException naming the unknown category and listing the valid keys
     */
    public Category require(String key) {
        return find(key).orElseThrow(() -> new IllegalArgumentException("Unknown category: " + key
                + ". Use one of: " + String.join(", ", byKey.keySet()) + "."));
    }

    /** The named category, or the default when no key is given. */
    public Category orDefault(String key) {
        return key == null || key.isBlank() ? defaultCategory() : require(key.trim());
    }

    /**
     * Category detection for a search: an explicit key wins, then a category label or key that appears as a
     * whole word in the text (the first such category in file order), then the default.
     */
    public Category resolveForSearch(String explicitKey, String text) {
        if (explicitKey != null && !explicitKey.isBlank()) {
            return require(explicitKey.trim());
        }
        return detect(text).orElseGet(this::defaultCategory);
    }

    /** The first category whose label or key appears as a whole word in the text. */
    public Optional<Category> detect(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        for (int i = 0; i < categories.size(); i++) {
            if (detectionPatterns.get(i).matcher(text).find()) {
                return Optional.of(categories.get(i));
            }
        }
        return Optional.empty();
    }

    private static Pattern detectionPattern(Category category) {
        List<String> terms = new ArrayList<>();
        terms.add(category.key());
        terms.add(category.label());
        StringBuilder alternatives = new StringBuilder();
        for (String term : terms) {
            if (alternatives.length() > 0) {
                alternatives.append('|');
            }
            alternatives.append(Pattern.quote(term.trim()));
        }
        return Pattern.compile("(?<![\\p{L}\\p{N}_])(?:" + alternatives + ")(?![\\p{L}\\p{N}_])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
