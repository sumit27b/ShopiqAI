package com.shopiqai.basket;

import com.shopiqai.domain.AttributeDef;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.Kind;
import com.shopiqai.scoring.ScoredProduct;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Hard requirements a basket item must meet, one per attribute. Priorities only rank; requirements exclude.
 *
 * <p>A FLAG requirement must be {@code true} on the item. A NUMBER requirement is a minimum: the item's value
 * must be known and at least that. Pure logic, no Spring.
 */
public record BasketConstraints(List<Requirement> requirements) {

    /**
     * One requirement.
     *
     * @param minimum the NUMBER minimum; {@code null} for a FLAG requirement
     */
    public record Requirement(String attributeKey, String label, Kind kind, String unit, Double minimum) {}

    public static final BasketConstraints NONE = new BasketConstraints(List.of());

    public BasketConstraints {
        requirements = List.copyOf(requirements);
    }

    /**
     * Builds the requirements from the request's map, keyed by attribute key. A null value means no requirement.
     *
     * @throws IllegalArgumentException for an unknown or TEXT attribute, or a value that is not {@code true}
     *                                  (FLAG) or a number (NUMBER)
     */
    public static BasketConstraints from(Category category, Map<String, Object> raw) {
        if (raw == null || raw.isEmpty()) {
            return NONE;
        }
        List<Requirement> list = new ArrayList<>();
        for (Map.Entry<String, Object> entry : raw.entrySet()) {
            Object value = entry.getValue();
            if (value == null) {
                continue;
            }
            String key = entry.getKey();
            AttributeDef attribute = category.attribute(key)
                    .filter(a -> a.kind() != Kind.TEXT)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown requirement: " + key
                            + ". Use one of: " + requirableKeys(category) + "."));
            if (attribute.kind() == Kind.FLAG) {
                if (!Boolean.TRUE.equals(value)) {
                    throw new IllegalArgumentException("Requirement " + key + " takes true, meaning the item must have it.");
                }
                list.add(new Requirement(key, attribute.label(), Kind.FLAG, attribute.unit(), null));
            } else {
                if (!(value instanceof Number number)) {
                    throw new IllegalArgumentException("Requirement " + key + " takes a minimum number.");
                }
                list.add(new Requirement(key, attribute.label(), Kind.NUMBER, attribute.unit(), number.doubleValue()));
            }
        }
        return new BasketConstraints(list);
    }

    private static String requirableKeys(Category category) {
        return category.attributes().stream()
                .filter(a -> a.kind() != Kind.TEXT)
                .map(AttributeDef::key)
                .collect(Collectors.joining(", "));
    }

    public boolean allows(ScoredProduct product) {
        return requirements.stream().allMatch(r -> satisfies(r, product));
    }

    /** The first requirement the product fails, if any. */
    public Optional<Requirement> failing(ScoredProduct product) {
        return requirements.stream().filter(r -> !satisfies(r, product)).findFirst();
    }

    /**
     * The requirement that blocks the affordable items: the first one no affordable item meets. When every
     * requirement is met by some item but not by one item together, the first one the best item fails.
     * Only meaningful when at least one requirement exists.
     */
    public Requirement blocking(List<ScoredProduct> affordableRanked) {
        for (Requirement requirement : requirements) {
            if (affordableRanked.stream().noneMatch(p -> satisfies(requirement, p))) {
                return requirement;
            }
        }
        return failing(affordableRanked.get(0)).orElse(requirements.get(0));
    }

    /** Plain-language name for a requirement, for the suggestion text. */
    public static String describe(Requirement requirement) {
        String label = requirement.label().toLowerCase(Locale.ROOT);
        if (requirement.kind() == Kind.FLAG) {
            return "the " + label + " requirement";
        }
        String unit = requirement.unit() == null || requirement.unit().isBlank() ? "" : " " + requirement.unit();
        return "the minimum " + label + " of " + BasketOptimizer.plain(requirement.minimum()) + unit;
    }

    static boolean satisfies(Requirement requirement, ScoredProduct product) {
        Object value = product.attributes().get(requirement.attributeKey());
        if (requirement.kind() == Kind.FLAG) {
            return Boolean.TRUE.equals(value);
        }
        return value instanceof Number number && number.doubleValue() >= requirement.minimum();
    }
}
