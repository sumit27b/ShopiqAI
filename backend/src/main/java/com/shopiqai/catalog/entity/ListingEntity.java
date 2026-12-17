package com.shopiqai.catalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "listings")
public class ListingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private ProductEntity product;

    @Column(nullable = false, length = 60)
    private String source;

    @Column(name = "source_product_id", nullable = false, length = 120)
    private String sourceProductId;

    @Column(nullable = false, length = 400)
    private String title;

    @Column(name = "price_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal priceAmount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "retrieved_at", nullable = false)
    private Instant retrievedAt;

    protected ListingEntity() {
        // for JPA
    }

    public ListingEntity(String source, String sourceProductId, String title, BigDecimal priceAmount,
                         String currency, Instant retrievedAt) {
        this.source = source;
        this.sourceProductId = sourceProductId;
        this.title = title;
        this.priceAmount = priceAmount;
        this.currency = currency;
        this.retrievedAt = retrievedAt;
    }

    void setProduct(ProductEntity product) { this.product = product; }

    public Long getId() { return id; }
    public ProductEntity getProduct() { return product; }
    public String getSource() { return source; }
    public String getSourceProductId() { return sourceProductId; }
    public String getTitle() { return title; }
    public BigDecimal getPriceAmount() { return priceAmount; }
    public String getCurrency() { return currency; }
    public Instant getRetrievedAt() { return retrievedAt; }
}
