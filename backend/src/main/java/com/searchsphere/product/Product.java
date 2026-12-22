package com.searchsphere.product;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String description;
    private String brand;
    private String category;
    private BigDecimal price;
    private double rating;
    private boolean inStock;

    @JdbcTypeCode(SqlTypes.ARRAY)
    private List<String> tags;

    // JPA raises this on every update, and refuses an update based on an older version.
    @Version
    private long version;

    private Instant createdAt;
    private Instant updatedAt;

    // Required by JPA.
    protected Product() {
    }

    public Product(ProductRequest request) {
        apply(request);
        this.createdAt = this.updatedAt;
    }

    public void apply(ProductRequest request) {
        this.name = request.name();
        this.description = request.description();
        this.brand = request.brand();
        this.category = request.category();
        this.price = request.price();
        this.rating = request.rating();
        this.inStock = request.inStock();
        this.tags = List.copyOf(request.tags());
        // PostgreSQL stores microseconds, so drop the nanoseconds it would lose.
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getBrand() {
        return brand;
    }

    public String getCategory() {
        return category;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public double getRating() {
        return rating;
    }

    public boolean isInStock() {
        return inStock;
    }

    public List<String> getTags() {
        return tags;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
