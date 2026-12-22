package com.searchsphere.product;

import java.util.List;

import org.springframework.data.domain.Page;

public record ProductPageResponse(List<ProductResponse> items, int page, int size, long totalItems, int totalPages) {

    static ProductPageResponse from(Page<Product> result) {
        return new ProductPageResponse(result.map(ProductResponse::from).getContent(), result.getNumber(),
                result.getSize(), result.getTotalElements(), result.getTotalPages());
    }
}
