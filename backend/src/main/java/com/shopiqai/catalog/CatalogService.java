package com.shopiqai.catalog;

import com.shopiqai.catalog.entity.ListingEntity;
import com.shopiqai.catalog.entity.MatchFlagEntity;
import com.shopiqai.catalog.entity.ProductEntity;
import com.shopiqai.catalog.entity.ReviewEntity;
import com.shopiqai.catalog.repository.MatchFlagRepository;
import com.shopiqai.catalog.repository.ProductRepository;
import com.shopiqai.domain.Listing;
import com.shopiqai.domain.Product;
import com.shopiqai.domain.Review;
import com.shopiqai.matching.ReviewFlag;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Read-only access to the catalogue, mapped to domain {@link Product}s. Entities never leave this class.
 */
@Service
@Transactional(readOnly = true)
public class CatalogService {

    private final ProductRepository products;
    private final MatchFlagRepository flags;

    public CatalogService(ProductRepository products, MatchFlagRepository flags) {
        this.products = products;
        this.flags = flags;
    }

    public List<Product> loadProducts() {
        return products.findAll().stream()
                .sorted(Comparator.comparing(ProductEntity::getId))
                .map(CatalogService::toDomain)
                .toList();
    }

    /** Products in one category, in id order. */
    public List<Product> loadProducts(String category) {
        return loadProducts().stream()
                .filter(p -> p.category().equals(category))
                .toList();
    }

    public Optional<Product> findProduct(String id) {
        Long numeric;
        try {
            numeric = Long.valueOf(id);
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
        return products.findById(numeric).map(CatalogService::toDomain);
    }

    public List<ReviewFlag> loadFlags() {
        return flags.findAll().stream()
                .map(CatalogService::toFlag)
                .toList();
    }

    /** Distinct brand names in one category, for detecting a brand mentioned in a search. */
    public Set<String> knownBrands(String category) {
        Set<String> brands = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        products.findAll().stream()
                .filter(p -> p.getCategory().equals(category))
                .forEach(p -> brands.add(p.getBrand()));
        return brands;
    }

    static Product toDomain(ProductEntity entity) {
        List<Listing> listings = entity.getListings().stream()
                .sorted(Comparator.comparing(ListingEntity::getPriceAmount))
                .map(CatalogService::toListing)
                .toList();
        List<Review> reviews = entity.getReviews().stream()
                .sorted(Comparator.comparing(ReviewEntity::getId))
                .map(r -> new Review(r.getRating(), r.getBody()))
                .toList();
        return new Product(
                String.valueOf(entity.getId()),
                entity.getCategory(),
                entity.getBrand(),
                entity.getModel(),
                entity.getDisplayName(),
                numbersAsDoubles(entity.getAttributes()),
                listings,
                reviews);
    }

    /**
     * Stored JSON reads back as Integer, Long or Double depending on the literal. Every number is handed to the
     * domain as a Double so a value never changes type between an import and a read.
     */
    static Map<String, Object> numbersAsDoubles(Map<String, Object> stored) {
        Map<String, Object> values = new LinkedHashMap<>();
        stored.forEach((key, value) -> {
            if (value instanceof Number number) {
                values.put(key, number.doubleValue());
            } else if (value instanceof Boolean || value instanceof String) {
                values.put(key, value);
            }
        });
        return values;
    }

    private static Listing toListing(ListingEntity entity) {
        if (Listing.SAMPLE_SOURCE.equals(entity.getSource())) {
            return Listing.sample(entity.getSourceProductId(), entity.getTitle(), entity.getPriceAmount(),
                    entity.getCurrency(), entity.getRetrievedAt());
        }
        return new Listing(entity.getSource(), entity.getSource(), entity.getSourceProductId(), entity.getTitle(),
                entity.getPriceAmount(), entity.getCurrency(), entity.getRetrievedAt());
    }

    private static ReviewFlag toFlag(MatchFlagEntity entity) {
        return new ReviewFlag(
                String.valueOf(entity.getProductA().getId()),
                String.valueOf(entity.getProductB().getId()),
                entity.getReason());
    }
}
