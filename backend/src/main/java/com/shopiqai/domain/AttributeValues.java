package com.shopiqai.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Checks and copies attribute maps. A value is a {@link Number}, a {@link Boolean} or a {@link String}; a
 * missing key means "no value", so null entries are dropped rather than stored.
 */
public final class AttributeValues {

    private AttributeValues() {}

    /** An unmodifiable, insertion-ordered copy without null values. */
    public static Map<String, Object> normalise(Map<String, Object> raw) {
        Map<String, Object> copy = new LinkedHashMap<>();
        if (raw != null) {
            for (Map.Entry<String, Object> entry : raw.entrySet()) {
                Object value = entry.getValue();
                if (value == null) {
                    continue;
                }
                if (!(value instanceof Number || value instanceof Boolean || value instanceof String)) {
                    throw new IllegalArgumentException("Attribute '" + entry.getKey()
                            + "' must be a number, a boolean or a string");
                }
                copy.put(entry.getKey(), value);
            }
        }
        return Collections.unmodifiableMap(copy);
    }
}
