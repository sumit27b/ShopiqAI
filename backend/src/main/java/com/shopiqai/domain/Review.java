package com.shopiqai.domain;

/** A customer review. Ratings are 1 to 5. */
public record Review(int rating, String body) {

    public Review {
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException("rating must be between 1 and 5, got " + rating);
        }
        body = body == null ? "" : body;
    }
}
