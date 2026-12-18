package com.shopiqai.sources;

import com.shopiqai.domain.AttributeValues;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/**
 * A listing as a source reports it, before matching to a canonical product.
 *
 * @param category   key of the category the listing belongs to
 * @param attributes attribute values the source supplies; empty when it supplies none
 */
public record RawListing(
        String sourceProductId,
        String category,
        String brand,
        String model,
        String title,
        BigDecimal price,
        String currency,
        Instant retrievedAt,
        Map<String, Object> attributes,
        String imageUrl) {

    public RawListing {
        attributes = AttributeValues.normalise(attributes);
    }

    public RawListing(
            String sourceProductId,
            String category,
            String brand,
            String model,
            String title,
            BigDecimal price,
            String currency,
            Instant retrievedAt,
            Map<String, Object> attributes) {
        this(sourceProductId, category, brand, model, title, price, currency, retrievedAt, attributes, null);
    }
}
