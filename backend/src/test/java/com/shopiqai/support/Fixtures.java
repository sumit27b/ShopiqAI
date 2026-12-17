package com.shopiqai.support;

import com.shopiqai.config.CategoryFileLoader;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.domain.Listing;
import com.shopiqai.domain.Product;
import com.shopiqai.domain.Review;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small, readable builders for test data. */
public final class Fixtures {

    public static final Instant NOW = Instant.parse("2026-12-15T08:00:00Z");

    /** Same text as {@code data/categories.json}, so tests can break it in known ways. */
    public static final String HEADPHONES_JSON = """
            [
              {
                "key": "headphones",
                "label": "Headphones",
                "defaultPriorities": ["battery", "comfort"],
                "attributes": [
                  {"key": "headphone_type", "label": "Type", "kind": "TEXT"},
                  {"key": "wireless", "label": "Wireless", "kind": "FLAG"},
                  {"key": "anc", "label": "Noise cancelling", "kind": "FLAG"},
                  {"key": "battery_hours", "label": "Battery life", "kind": "NUMBER", "unit": "h", "min": 0, "max": 40, "higherIsBetter": true},
                  {"key": "weight_grams", "label": "Weight", "kind": "NUMBER", "unit": "g", "min": 200, "max": 350, "higherIsBetter": false},
                  {"key": "foldable", "label": "Foldable", "kind": "FLAG"},
                  {"key": "bluetooth_version", "label": "Bluetooth version", "kind": "TEXT"}
                ],
                "priorities": {
                  "battery": {"label": "Battery life", "words": ["battery", "battery life", "playback"],
                              "terms": [{"attribute": "battery_hours", "weight": 1}]},
                  "comfort": {"label": "Comfort", "words": ["comfort", "comfortable"],
                              "terms": [{"attribute": "weight_grams", "weight": 1}]},
                  "anc": {"label": "Noise cancelling", "words": ["anc", "noise cancelling", "noise cancellation", "noise canceling"],
                          "terms": [{"attribute": "anc", "weight": 1}]},
                  "travel": {"label": "Travel", "words": ["travel", "portable", "foldable"],
                             "terms": [{"attribute": "foldable", "weight": 0.5},
                                       {"attribute": "weight_grams", "weight": 0.3},
                                       {"attribute": "anc", "weight": 0.2}]},
                  "wireless": {"label": "Wireless", "words": ["wireless", "bluetooth"],
                               "terms": [{"attribute": "wireless", "weight": 1}]}
                }
              }
            ]
            """;

    /** A test-only second category, used to prove that a category works without code changes. */
    public static final String SPEAKERS_JSON = """
            {
              "key": "speakers",
              "label": "Speakers",
              "defaultPriorities": ["sound"],
              "attributes": [
                {"key": "power_watts", "label": "Power", "kind": "NUMBER", "unit": "W", "min": 0, "max": 100, "higherIsBetter": true},
                {"key": "bluetooth", "label": "Bluetooth", "kind": "FLAG"},
                {"key": "waterproof", "label": "Waterproof", "kind": "FLAG"},
                {"key": "weight_grams", "label": "Weight", "kind": "NUMBER", "unit": "g", "min": 200, "max": 5000, "higherIsBetter": false},
                {"key": "finish", "label": "Finish", "kind": "TEXT"}
              ],
              "priorities": {
                "sound": {"label": "Sound power", "words": ["sound", "loud", "power"],
                          "terms": [{"attribute": "power_watts", "weight": 1}]},
                "portable": {"label": "Portable", "words": ["portable", "outdoor"],
                             "terms": [{"attribute": "weight_grams", "weight": 0.6},
                                       {"attribute": "waterproof", "weight": 0.4}]},
                "wireless": {"label": "Wireless", "words": ["wireless"],
                             "terms": [{"attribute": "bluetooth", "weight": 1}]}
              }
            }
            """;

    /** Headphones first (the default), then the test-only speakers category. */
    public static final String TWO_CATEGORIES_JSON = "[\n"
            + HEADPHONES_JSON.strip().substring(1, HEADPHONES_JSON.strip().length() - 1).strip()
            + ",\n" + SPEAKERS_JSON + "]\n";

    private Fixtures() {}

    /** Loads a category file from a JSON string through the real loader. */
    public static CategoryRegistry registry(String json) {
        try {
            Path file = Files.createTempFile("categories", ".json");
            file.toFile().deleteOnExit();
            Files.writeString(file, json);
            return CategoryFileLoader.load(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The registry holding only the headphones sample category. */
    public static CategoryRegistry headphonesRegistry() {
        return registry(HEADPHONES_JSON);
    }

    public static Category headphones() {
        return headphonesRegistry().defaultCategory();
    }

    /** The registry holding headphones (default) and the test-only speakers category. */
    public static CategoryRegistry twoCategoryRegistry() {
        return registry(TWO_CATEGORIES_JSON);
    }

    /** Headphone attribute values as a catalogue row would hold them. Null arguments are omitted. */
    public static Map<String, Object> headphoneAttributes(Integer batteryHours, Integer weightGrams, Boolean anc,
                                                          Boolean foldable) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("headphone_type", "over-ear");
        values.put("wireless", true);
        values.put("bluetooth_version", "5.3");
        if (anc != null) {
            values.put("anc", anc);
        }
        if (batteryHours != null) {
            values.put("battery_hours", batteryHours.doubleValue());
        }
        if (weightGrams != null) {
            values.put("weight_grams", weightGrams.doubleValue());
        }
        if (foldable != null) {
            values.put("foldable", foldable);
        }
        return values;
    }

    public static Listing listing(String sourceId, String title, String price) {
        return Listing.sample(sourceId, title, new BigDecimal(price), "INR", NOW);
    }

    public static Product product(String id, String brand, String model, Map<String, Object> attributes,
                                  List<Listing> listings, List<Review> reviews) {
        return productIn("headphones", id, brand, model, attributes, listings, reviews);
    }

    public static Product product(String id, String brand, String model, Map<String, Object> attributes,
                                  String price) {
        return product(id, brand, model, attributes, List.of(listing(id + "-L", brand + " " + model, price)),
                List.of());
    }

    public static Product productIn(String category, String id, String brand, String model,
                                    Map<String, Object> attributes, List<Listing> listings, List<Review> reviews) {
        return new Product(id, category, brand, model, brand + " " + model, attributes, listings, reviews);
    }

    public static Review review(int rating, String body) {
        return new Review(rating, body);
    }
}
