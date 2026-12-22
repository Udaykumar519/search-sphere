package com.searchsphere.search;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.searchsphere.product.Product;
import com.searchsphere.product.ProductResponse;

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
        Instant updatedAt,
        Long version) {

    public static ProductDocument from(Product product) {
        return new ProductDocument(product.getId().toString(), product.getName(), product.getDescription(),
                product.getBrand(), product.getCategory(), product.getPrice(), product.getRating(),
                product.isInStock(), product.getTags(), product.getCreatedAt(), product.getUpdatedAt(),
                product.getVersion());
    }

    ProductResponse toResponse() {
        // Solr leaves out a list field that has no values.
        List<String> tagList = tags == null ? List.of() : tags;
        return new ProductResponse(Long.parseLong(id), name, description, brand, category, price, rating,
                inStock, tagList, createdAt, updatedAt);
    }
}
