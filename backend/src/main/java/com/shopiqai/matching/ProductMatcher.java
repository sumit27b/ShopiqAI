package com.shopiqai.matching;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Decides whether two listings describe the same canonical product.
 *
 * <p>Rules, in order:
 * <ol>
 *   <li>Brands must agree (after normalisation), otherwise {@link Decision#SEPARATE}.</li>
 *   <li>If model codes are identical and titles are similar enough, {@link Decision#MERGE}.</li>
 *   <li>If model codes are identical but titles disagree, or model codes differ by at most
 *       {@value #REVIEW_MODEL_DISTANCE} edits, {@link Decision#REVIEW}: kept separate and flagged.</li>
 *   <li>Anything else is {@link Decision#SEPARATE}.</li>
 * </ol>
 * A pair is never merged on title similarity alone, and an uncertain pair is never merged silently.
 */
public final class ProductMatcher {

    /** Model codes this close are flagged for review. "X3" vs "X4" is one edit apart. */
    static final int REVIEW_MODEL_DISTANCE = 2;

    private static final Set<String> STOP_WORDS = Set.of(
            "wireless", "bluetooth", "headphones", "headphone", "headset", "earbuds", "earphones", "over", "ear",
            "on", "in", "anc", "noise", "cancelling", "cancellation", "with", "the", "and", "for", "black", "white",
            "blue", "grey", "gray", "edition", "new", "wired", "true", "sale", "a", "of");

    public enum Decision { MERGE, REVIEW, SEPARATE }

    /** The identifying parts of a listing or product. */
    public record Identity(String brand, String model, String title) {}

    public record MatchResult(Decision decision, double titleSimilarity, int modelDistance, String reason) {}

    private final double titleThreshold;

    public ProductMatcher(double titleThreshold) {
        if (titleThreshold < 0 || titleThreshold > 1) {
            throw new IllegalArgumentException("titleThreshold must be between 0 and 1");
        }
        this.titleThreshold = titleThreshold;
    }

    public MatchResult decide(Identity a, Identity b) {
        String brandA = key(a.brand());
        String brandB = key(b.brand());
        String modelA = key(a.model());
        String modelB = key(b.model());
        double similarity = titleSimilarity(a, b);

        if (brandA.isEmpty() || !brandA.equals(brandB)) {
            return new MatchResult(Decision.SEPARATE, similarity, -1, "Different brand");
        }
        if (modelA.isEmpty() || modelB.isEmpty()) {
            return new MatchResult(Decision.SEPARATE, similarity, -1, "Model code missing");
        }
        if (modelA.equals(modelB)) {
            if (similarity >= titleThreshold) {
                return new MatchResult(Decision.MERGE, similarity, 0, "Same brand and model, similar title");
            }
            return new MatchResult(Decision.REVIEW, similarity, 0,
                    "Same brand and model but titles differ; kept separate for review");
        }
        int distance = levenshtein(modelA, modelB);
        if (distance <= REVIEW_MODEL_DISTANCE) {
            return new MatchResult(Decision.REVIEW, similarity, distance,
                    "Same brand, model codes differ slightly; kept separate for review");
        }
        return new MatchResult(Decision.SEPARATE, similarity, distance, "Different model");
    }

    /** Jaccard similarity of title tokens, ignoring brand, model-agnostic filler and stop words. */
    double titleSimilarity(Identity a, Identity b) {
        Set<String> tokensA = titleTokens(a);
        Set<String> tokensB = titleTokens(b);
        Set<String> union = new HashSet<>(tokensA);
        union.addAll(tokensB);
        if (union.isEmpty()) {
            return 1.0;
        }
        Set<String> intersection = new HashSet<>(tokensA);
        intersection.retainAll(tokensB);
        return intersection.size() / (double) union.size();
    }

    private static Set<String> titleTokens(Identity identity) {
        String brand = key(identity.brand());
        Set<String> tokens = new HashSet<>();
        for (String raw : identity.title() == null ? new String[0] : identity.title().toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (raw.isEmpty() || raw.equals(brand) || STOP_WORDS.contains(raw)) {
                continue;
            }
            tokens.add(raw);
        }
        return tokens;
    }

    /** Lower-case letters and digits only: "Pulse X3" and "PULSE-X3" both become "pulsex3". */
    public static String key(String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** Classic dynamic-programming edit distance. Inputs are short model codes. */
    static int levenshtein(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }
}
