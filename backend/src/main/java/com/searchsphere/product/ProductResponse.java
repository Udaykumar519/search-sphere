package com.searchsphere.product;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ProductResponse(
        long id,
        String name,
        String description,
        String brand,
        String category,
        BigDecimal price,
        double rating,
        boolean inStock,
        List<String> tags,
        Instant createdAt,
        Instant updatedAt) {

    static ProductResponse from(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(),
                product.getBrand(), product.getCategory(), product.getPrice(), product.getRating(),
                product.isInStock(), product.getTags(), product.getCreatedAt(), product.getUpdatedAt());
    }
}
