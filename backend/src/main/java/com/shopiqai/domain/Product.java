package com.shopiqai.domain;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A canonical product: one brand and model within one category, with every listing that matched it.
 *
 * @param id          stable identifier; catalogue products use their database id, live-only products use {@code live-<id>}
 * @param category    key of the product's category, e.g. {@code headphones}
 * @param attributes  values by attribute key (a number, a boolean or a string); a missing key means no value
 * @param reviews     review texts available for sentiment and theme analysis
 */
public record Product(
        String id,
        String category,
        String brand,
        String model,
        String displayName,
        Map<String, Object> attributes,
        List<Listing> listings,
        List<Review> reviews) {

    public Product {
        attributes = AttributeValues.normalise(attributes);
        listings = List.copyOf(listings);
        reviews = List.copyOf(reviews);
    }

    /** The lowest-priced listing, used as the product's price for comparison and scoring. */
    public Optional<Listing> cheapestListing() {
        return listings.stream().min(Comparator.comparing(Listing::price));
    }

    /** Lowest price across listings, or {@code null} when there are none. */
    public BigDecimal lowestPrice() {
        return cheapestListing().map(Listing::price).orElse(null);
    }
}
