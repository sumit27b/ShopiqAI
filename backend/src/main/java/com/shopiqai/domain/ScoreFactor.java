package com.shopiqai.domain;

/**
 * One component of the value score.
 *
 * @param name           factor name, e.g. "Specification fit"
 * @param weightPercent  the factor's share of the total score (the weights sum to 100)
 * @param score          factor score from 0 to 100
 * @param explanation    short, plain-language reason for the factor score
 */
public record ScoreFactor(String name, int weightPercent, int score, String explanation) {}
