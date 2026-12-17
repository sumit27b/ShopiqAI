package com.shopiqai.catalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** An uncertain pair of products that matching kept separate and flagged for human review. */
@Entity
@Table(name = "match_flags")
public class MatchFlagEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "product_a_id", nullable = false)
    private ProductEntity productA;

    @ManyToOne(optional = false)
    @JoinColumn(name = "product_b_id", nullable = false)
    private ProductEntity productB;

    @Column(nullable = false, length = 255)
    private String reason;

    protected MatchFlagEntity() {
        // for JPA
    }

    public MatchFlagEntity(ProductEntity productA, ProductEntity productB, String reason) {
        this.productA = productA;
        this.productB = productB;
        this.reason = reason;
    }

    public Long getId() { return id; }
    public ProductEntity getProductA() { return productA; }
    public ProductEntity getProductB() { return productB; }
    public String getReason() { return reason; }
}
