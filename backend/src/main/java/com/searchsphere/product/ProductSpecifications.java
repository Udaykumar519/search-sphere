package com.searchsphere.product;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

final class ProductSpecifications {

    private ProductSpecifications() {
    }

    // Adds a WHERE condition for each filter that was supplied.
    static Specification<Product> matching(ProductQuery query) {
        return (root, criteria, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (hasText(query.q())) {
                // Temporary baseline: a plain substring match on the name, until Solr replaces it.
                String pattern = "%" + escapeLike(query.q().strip().toLowerCase(Locale.ROOT)) + "%";
                conditions.add(cb.like(cb.lower(root.get("name")), pattern, '\\'));
            }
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
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    // % and _ are wildcards in LIKE, so a search for "50%" must escape them.
    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
