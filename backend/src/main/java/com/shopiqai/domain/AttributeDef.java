package com.shopiqai.domain;

/**
 * One attribute that products in a category can carry.
 *
 * @param key            unique within the category, e.g. {@code battery_hours}
 * @param unit           optional display unit, e.g. {@code h}
 * @param min            NUMBER only: the bottom of the scoring range
 * @param max            NUMBER only: the top of the scoring range, above {@code min}
 * @param higherIsBetter NUMBER only, required: whether a larger value scores higher
 */
public record AttributeDef(String key, String label, Kind kind, String unit, Double min, Double max,
                           Boolean higherIsBetter) {}
