package com.searchsphere.search;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.searchsphere.product.Product;

// A product as stored in Solr. Field names must match infrastructure/solr/products/conf/schema.xml.
public record ProductDocument(
        String id,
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

    public static ProductDocument from(Product product) {
        return new ProductDocument(product.getId().toString(), product.getName(), product.getDescription(),
                product.getBrand(), product.getCategory(), product.getPrice(), product.getRating(),
                product.isInStock(), product.getTags(), product.getCreatedAt(), product.getUpdatedAt());
    }
}
