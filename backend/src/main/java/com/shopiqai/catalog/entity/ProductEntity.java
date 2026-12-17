package com.shopiqai.catalog.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

@Entity
@Table(name = "products")
public class ProductEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String category;

    @Column(nullable = false, length = 120)
    private String brand;

    @Column(nullable = false, length = 120)
    private String model;

    @Column(name = "display_name", nullable = false, length = 255)
    private String displayName;

    @Column(name = "brand_key", nullable = false, length = 120)
    private String brandKey;

    @Column(name = "model_key", nullable = false, length = 120)
    private String modelKey;

    /** Attribute values by key, stored as JSONB. Missing keys mean no value. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, Object> attributes = new LinkedHashMap<>();

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<ListingEntity> listings = new LinkedHashSet<>();

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<ReviewEntity> reviews = new LinkedHashSet<>();

    protected ProductEntity() {
        // for JPA
    }

    public ProductEntity(String category, String brand, String model, String displayName, String brandKey,
                         String modelKey) {
        this.category = category;
        this.brand = brand;
        this.model = model;
        this.displayName = displayName;
        this.brandKey = brandKey;
        this.modelKey = modelKey;
    }

    public void addListing(ListingEntity listing) {
        listing.setProduct(this);
        listings.add(listing);
    }

    public void addReview(ReviewEntity review) {
        review.setProduct(this);
        reviews.add(review);
    }

    public Long getId() { return id; }
    public String getCategory() { return category; }
    public String getBrand() { return brand; }
    public String getModel() { return model; }
    public String getDisplayName() { return displayName; }
    public String getBrandKey() { return brandKey; }
    public String getModelKey() { return modelKey; }
    public Map<String, Object> getAttributes() { return attributes; }
    public Set<ListingEntity> getListings() { return listings; }
    public Set<ReviewEntity> getReviews() { return reviews; }

    /** Adds attribute values that are not yet set. Existing values are never overwritten. */
    public void fillAttributesFrom(Map<String, Object> incoming) {
        Map<String, Object> merged = new LinkedHashMap<>(attributes);
        incoming.forEach((key, value) -> {
            if (value != null) {
                merged.putIfAbsent(key, value);
            }
        });
        attributes = merged;
    }
}
