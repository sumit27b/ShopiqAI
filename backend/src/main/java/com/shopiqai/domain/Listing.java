package com.shopiqai.domain;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One seller listing for a product, with its provenance.
 *
 * @param source           {@code "sample"} for curated catalogue rows, or {@code "live:<name>"} for a live source
 * @param sourceLabel      label shown to the user, e.g. "Sample data" or "Live: example"
 * @param sourceProductId  the identifier the source uses for this listing
 * @param price            price in {@code currency}; never a floating-point type
 * @param currency         ISO 4217 code, e.g. {@code INR}
 * @param retrievedAt      when this listing was read from its source
 */
public record Listing(
        String source,
        String sourceLabel,
        String sourceProductId,
        String title,
        BigDecimal price,
        String currency,
        Instant retrievedAt,
        String imageUrl,
        String productUrl) {

    public static final String SAMPLE_SOURCE = "sample";
    public static final String SAMPLE_LABEL = "Sample data";

    public Listing(
            String source,
            String sourceLabel,
            String sourceProductId,
            String title,
            BigDecimal price,
            String currency,
            Instant retrievedAt) {
        this(source, sourceLabel, sourceProductId, title, price, currency, retrievedAt, null, null);
    }

    public static Listing sample(String sourceProductId, String title, BigDecimal price, String currency,
                                 Instant retrievedAt) {
        return new Listing(SAMPLE_SOURCE, SAMPLE_LABEL, sourceProductId, title, price, currency, retrievedAt, null, null);
    }

    public static Listing live(String sourceName, String sourceProductId, String title, BigDecimal price,
                               String currency, Instant retrievedAt) {
        return live(sourceName, sourceProductId, title, price, currency, retrievedAt, null, null);
    }

    public static Listing live(String sourceName, String sourceProductId, String title, BigDecimal price,
                               String currency, Instant retrievedAt, String imageUrl) {
        return live(sourceName, sourceProductId, title, price, currency, retrievedAt, imageUrl, null);
    }

    public static Listing live(String sourceName, String sourceProductId, String title, BigDecimal price,
                               String currency, Instant retrievedAt, String imageUrl, String productUrl) {
        return new Listing("live:" + sourceName, "Live: " + sourceName, sourceProductId, title, price, currency,
                retrievedAt, imageUrl, productUrl);
    }

    public boolean isSample() {
        return SAMPLE_SOURCE.equals(source);
    }
}
