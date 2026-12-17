package com.shopiqai.catalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "reviews")
public class ReviewEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private ProductEntity product;

    @Column(nullable = false, length = 60)
    private String source;

    @Column(nullable = false)
    private Integer rating;

    @Column(nullable = false, length = 1000)
    private String body;

    protected ReviewEntity() {
        // for JPA
    }

    public ReviewEntity(String source, int rating, String body) {
        this.source = source;
        this.rating = rating;
        this.body = body;
    }

    void setProduct(ProductEntity product) { this.product = product; }

    public Long getId() { return id; }
    public ProductEntity getProduct() { return product; }
    public String getSource() { return source; }
    public Integer getRating() { return rating; }
    public String getBody() { return body; }
}
