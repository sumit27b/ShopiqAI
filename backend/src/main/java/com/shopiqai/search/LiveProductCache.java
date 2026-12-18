package com.shopiqai.search;

import com.shopiqai.domain.Product;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Bounded in-memory cache of recently fetched live products so product details and side-by-side
 * comparisons work for {@code live-*} items returned by search.
 */
@Component
public class LiveProductCache {

    private static final int MAX_ENTRIES = 500;

    private final Map<String, Product> entries = Collections.synchronizedMap(
            new LinkedHashMap<>(MAX_ENTRIES, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Product> eldest) {
                    return size() > MAX_ENTRIES;
                }
            });

    public void put(Product product) {
        if (product != null && product.id() != null) {
            entries.put(product.id(), product);
        }
    }

    public Optional<Product> find(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(entries.get(id));
    }
}
