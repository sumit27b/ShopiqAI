package com.shopiqai.scoring;

import com.shopiqai.domain.AttributeValues;
import com.shopiqai.domain.Listing;
import com.shopiqai.domain.ValueScore;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * A product ready to show: its best price, the listings within budget, and its value score.
 *
 * @param category    key of the product's category
 * @param attributes  values by attribute key, with only the keys that have a value
 * @param bestListing the cheapest listing; its price is the one scored
 * @param listings    listings priced within the budget (all listings when there is no budget), cheapest first
 */
public record ScoredProduct(
        String id,
        String category,
        String brand,
        String model,
        String displayName,
        Map<String, Object> attributes,
        Listing bestListing,
        List<Listing> listings,
        int reviewCount,
        ValueScore score) {

    public ScoredProduct {
        attributes = AttributeValues.normalise(attributes);
        listings = List.copyOf(listings);
    }

    public BigDecimal price() {
        return bestListing.price();
    }
}
