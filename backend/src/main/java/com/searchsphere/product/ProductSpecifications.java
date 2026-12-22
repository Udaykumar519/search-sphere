package com.searchsphere.product;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

final class ProductSpecifications {

    private ProductSpecifications() {
    }

    // Adds a WHERE condition for each filter that was supplied.
    static Specification<Product> matching(ProductQuery query) {
        return (root, criteria, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (hasText(query.category())) {
                conditions.add(cb.equal(root.get("category"), query.category()));
            }
            if (hasText(query.brand())) {
                conditions.add(cb.equal(root.get("brand"), query.brand()));
            }
            if (query.inStock() != null) {
                conditions.add(cb.equal(root.get("inStock"), query.inStock()));
            }
            if (query.minPrice() != null) {
                conditions.add(cb.greaterThanOrEqualTo(root.get("price"), query.minPrice()));
            }
            if (query.maxPrice() != null) {
                conditions.add(cb.lessThanOrEqualTo(root.get("price"), query.maxPrice()));
            }
            if (query.minRating() != null) {
                conditions.add(cb.greaterThanOrEqualTo(root.get("rating"), query.minRating()));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
