package com.shopiqai.domain;

import java.util.List;

/**
 * The 0 to 100 value score with its breakdown.
 *
 * @param total    weighted total, rounded to the nearest integer
 * @param factors  the four factors in a fixed order
 * @param warnings missing-data warnings that limit how far the score can be trusted
 */
public record ValueScore(int total, List<ScoreFactor> factors, List<String> warnings) {

    public ValueScore {
        factors = List.copyOf(factors);
        warnings = List.copyOf(warnings);
    }
}
