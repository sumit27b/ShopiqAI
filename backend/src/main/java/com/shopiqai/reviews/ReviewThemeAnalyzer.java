package com.shopiqai.reviews;

import com.shopiqai.domain.Review;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Deterministic, lexicon-based review analysis. It runs offline and never calls a model.
 *
 * <p>Each sentence that mentions a theme keyword is one mention of that theme. The mention's
 * sentiment comes from positive and negative lexicon words in the same sentence, flipped when the
 * sentence contains a negation.
 */
public final class ReviewThemeAnalyzer {

    private static final Pattern SENTENCE_SPLIT = Pattern.compile("[.!?;]+");
    private static final Pattern WORD = Pattern.compile("[a-z']+");

    private static final Set<String> POSITIVE = Set.of(
            "good", "great", "excellent", "comfortable", "comfy", "solid", "clear", "long", "love", "loved",
            "sturdy", "reliable", "stable", "impressive", "nice", "strong", "premium", "crisp", "punchy", "deep",
            "smooth", "perfect", "best", "awesome", "amazing", "durable", "easy", "fantastic", "balanced");

    private static final Set<String> NEGATIVE = Set.of(
            "poor", "bad", "weak", "flimsy", "uncomfortable", "drops", "dropped", "disconnects", "short", "tight",
            "creak", "creaks", "cheap", "sore", "muffled", "hiss", "annoying", "lousy", "dull", "slow", "heavy",
            "hurts", "broke", "broken", "fragile", "buggy", "laggy", "unreliable");

    private static final Set<String> NEGATIONS = Set.of(
            "not", "no", "never", "isn't", "doesn't", "wasn't", "don't", "didn't", "can't", "won't");

    /** Net sentiment across all reviews, from -1 (all negative) to +1 (all positive), or {@code null} when there are none. */
    public Double netSentiment(List<Review> reviews) {
        if (reviews == null || reviews.isEmpty()) {
            return null;
        }
        int positive = 0;
        int negative = 0;
        for (Review review : reviews) {
            int polarity = polarity(review.body());
            if (polarity > 0) {
                positive++;
            } else if (polarity < 0) {
                negative++;
            }
        }
        return (positive - negative) / (double) reviews.size();
    }

    public ReviewInsights analyse(String productId, List<Review> reviews) {
        List<ReviewInsights.ThemeInsight> themes = new ArrayList<>();
        for (ReviewTheme theme : ReviewTheme.values()) {
            int positive = 0;
            int neutral = 0;
            int negative = 0;
            for (Review review : reviews) {
                for (String sentence : sentences(review.body())) {
                    if (!mentions(sentence, theme)) {
                        continue;
                    }
                    int polarity = sentencePolarity(sentence);
                    if (polarity > 0) {
                        positive++;
                    } else if (polarity < 0) {
                        negative++;
                    } else {
                        neutral++;
                    }
                }
            }
            int mentions = positive + neutral + negative;
            themes.add(new ReviewInsights.ThemeInsight(
                    theme.label(),
                    mentions,
                    positive,
                    neutral,
                    negative,
                    percent(positive, mentions),
                    percent(neutral, mentions),
                    percent(negative, mentions)));
        }
        return new ReviewInsights(productId, reviews.size(), themes);
    }

    /** Sign of the review's overall polarity, summed over its sentences. */
    int polarity(String body) {
        int total = 0;
        for (String sentence : sentences(body)) {
            total += sentencePolarity(sentence);
        }
        return Integer.signum(total);
    }

    int sentencePolarity(String sentence) {
        int score = 0;
        boolean negated = false;
        for (String word : words(sentence)) {
            if (NEGATIONS.contains(word)) {
                negated = true;
            }
            if (POSITIVE.contains(word)) {
                score++;
            } else if (NEGATIVE.contains(word)) {
                score--;
            }
        }
        return Integer.signum(negated ? -score : score);
    }

    static boolean mentions(String sentence, ReviewTheme theme) {
        Set<String> tokens = Set.copyOf(words(sentence));
        return theme.keywords().stream().anyMatch(tokens::contains);
    }

    static List<String> sentences(String body) {
        List<String> result = new ArrayList<>();
        for (String part : SENTENCE_SPLIT.split(body == null ? "" : body)) {
            if (!part.isBlank()) {
                result.add(part);
            }
        }
        return result;
    }

    static List<String> words(String text) {
        List<String> words = new ArrayList<>();
        var matcher = WORD.matcher(text.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            words.add(matcher.group());
        }
        return words;
    }

    static int percent(int part, int whole) {
        return whole == 0 ? 0 : (int) Math.round(part * 100.0 / whole);
    }
}
