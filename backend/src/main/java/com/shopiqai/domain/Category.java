package com.shopiqai.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A product category defined as data in {@code data/categories.json}: its attributes, the priorities a
 * shopper can ask for, and the priorities used when a request names none.
 *
 * <p>The constructor enforces the category rules, and every message starts with the category key so a
 * bad file can be fixed without reading the code.
 *
 * @param defaultPriorities priority keys used when a request gives none; must name keys in {@code priorities}
 * @param priorities        keyed by priority name, in the order the file lists them
 */
public record Category(String key, String label, List<String> defaultPriorities, List<AttributeDef> attributes,
                       Map<String, Priority> priorities) {

    static final Pattern KEY = Pattern.compile("[a-z0-9_]+");

    public Category {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("category key '" + key
                    + "' must use lowercase letters, digits and underscores only");
        }
        String where = "category '" + key + "': ";
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException(where + "label is required");
        }
        attributes = attributes == null ? List.of() : List.copyOf(attributes);
        validateAttributes(where, attributes);

        Map<String, AttributeDef> byKey = new HashMap<>();
        for (AttributeDef attribute : attributes) {
            byKey.put(attribute.key(), attribute);
        }

        if (priorities == null || priorities.isEmpty()) {
            throw new IllegalArgumentException(where + "at least one priority is required");
        }
        Map<String, Priority> checked = new LinkedHashMap<>();
        Map<String, String> wordOwner = new HashMap<>();
        for (Map.Entry<String, Priority> entry : priorities.entrySet()) {
            checked.put(entry.getKey(), validatePriority(where, entry.getKey(), entry.getValue(), byKey, wordOwner));
        }
        priorities = Collections.unmodifiableMap(checked);

        if (defaultPriorities == null || defaultPriorities.isEmpty()) {
            throw new IllegalArgumentException(where + "defaultPriorities must name at least one priority");
        }
        for (String name : defaultPriorities) {
            if (!priorities.containsKey(name)) {
                throw new IllegalArgumentException(where + "defaultPriorities names unknown priority '" + name + "'");
            }
        }
        defaultPriorities = List.copyOf(defaultPriorities);
    }

    private static void validateAttributes(String where, List<AttributeDef> attributes) {
        Set<String> seen = new HashSet<>();
        for (AttributeDef attribute : attributes) {
            if (attribute == null || attribute.key() == null || attribute.key().isBlank()) {
                throw new IllegalArgumentException(where + "every attribute needs a key");
            }
            String name = attribute.key();
            if (!seen.add(name)) {
                throw new IllegalArgumentException(where + "attribute '" + name + "' is defined twice");
            }
            if (attribute.label() == null || attribute.label().isBlank()) {
                throw new IllegalArgumentException(where + "attribute '" + name + "' needs a label");
            }
            if (attribute.kind() == null) {
                throw new IllegalArgumentException(where + "attribute '" + name + "' needs a kind (NUMBER, FLAG or TEXT)");
            }
            if (attribute.kind() == Kind.NUMBER) {
                if (attribute.min() == null || attribute.max() == null) {
                    throw new IllegalArgumentException(where + "attribute '" + name + "' is NUMBER and needs min and max");
                }
                if (!(attribute.min() < attribute.max())) {
                    throw new IllegalArgumentException(where + "attribute '" + name + "' needs min below max");
                }
                if (attribute.higherIsBetter() == null) {
                    throw new IllegalArgumentException(where + "attribute '" + name + "' is NUMBER and needs higherIsBetter");
                }
            }
        }
    }

    private static Priority validatePriority(String where, String name, Priority priority,
                                             Map<String, AttributeDef> attributes, Map<String, String> wordOwner) {
        if (name == null || !KEY.matcher(name).matches()) {
            throw new IllegalArgumentException(where + "priority key '" + name
                    + "' must use lowercase letters, digits and underscores only");
        }
        if (priority == null) {
            throw new IllegalArgumentException(where + "priority '" + name + "' has no definition");
        }
        if (!name.equals(priority.key())) {
            throw new IllegalArgumentException(where + "priority '" + name + "' has a mismatched key '"
                    + priority.key() + "'");
        }
        if (priority.label() == null || priority.label().isBlank()) {
            throw new IllegalArgumentException(where + "priority '" + name + "' needs a label");
        }
        if (priority.terms().isEmpty()) {
            throw new IllegalArgumentException(where + "priority '" + name + "' needs at least one term");
        }
        for (Term term : priority.terms()) {
            AttributeDef attribute = attributes.get(term.attribute());
            if (attribute == null) {
                throw new IllegalArgumentException(where + "priority '" + name + "' uses unknown attribute '"
                        + term.attribute() + "'");
            }
            if (attribute.kind() == Kind.TEXT) {
                throw new IllegalArgumentException(where + "priority '" + name + "' uses attribute '"
                        + term.attribute() + "', which is TEXT and cannot be scored");
            }
            if (!(term.weight() > 0) || !Double.isFinite(term.weight())) {
                throw new IllegalArgumentException(where + "priority '" + name + "' has a term for '"
                        + term.attribute() + "' whose weight must be a positive number");
            }
        }
        for (String word : priority.words()) {
            if (word == null || word.isBlank()) {
                throw new IllegalArgumentException(where + "priority '" + name + "' has a blank word");
            }
            String normalised = normaliseWord(word);
            String owner = wordOwner.putIfAbsent(normalised, name);
            if (owner != null && !owner.equals(name)) {
                throw new IllegalArgumentException(where + "word '" + word + "' belongs to both '" + owner
                        + "' and '" + name + "'");
            }
        }
        return priority;
    }

    /** Lower case, trimmed, with inner whitespace collapsed, so word matching ignores case and spacing. */
    public static String normaliseWord(String word) {
        return word.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /** The attribute with this key, if the category defines it. */
    public Optional<AttributeDef> attribute(String attributeKey) {
        return attributes.stream().filter(a -> a.key().equals(attributeKey)).findFirst();
    }

    /** Priority keys in the order the category lists them. */
    public List<String> priorityKeys() {
        return List.copyOf(priorities.keySet());
    }

    /**
     * Turns requested priority names into the keys to score by. Names are trimmed and lower-cased; blank
     * names are ignored. With none requested, {@link #defaultPriorities()} apply.
     *
     * @throws IllegalArgumentException naming the unknown priority and listing the valid keys
     */
    public List<String> resolvePriorityKeys(List<String> requested) {
        List<String> keys = new ArrayList<>();
        if (requested != null) {
            for (String raw : requested) {
                if (raw == null || raw.isBlank()) {
                    continue;
                }
                String name = raw.trim().toLowerCase(Locale.ROOT);
                if (!priorities.containsKey(name)) {
                    throw new IllegalArgumentException("Unknown priority: " + raw.trim() + ". Use one of: "
                            + String.join(", ", priorities.keySet()) + ".");
                }
                if (!keys.contains(name)) {
                    keys.add(name);
                }
            }
        }
        return keys.isEmpty() ? defaultPriorities : List.copyOf(keys);
    }
}
