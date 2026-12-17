package com.shopiqai.domain;

/**
 * One part of a priority's score.
 *
 * @param attribute the NUMBER or FLAG attribute this term reads
 * @param weight    positive share of the priority's score
 */
public record Term(String attribute, double weight) {}
