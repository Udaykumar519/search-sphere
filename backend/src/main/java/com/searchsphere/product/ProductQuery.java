package com.searchsphere.product;

import java.math.BigDecimal;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Query parameters of GET /api/products. All are optional.
public record ProductQuery(
        @Size(max = 200) String q,
        String category,
        String brand,
        Boolean inStock,
        @DecimalMin("0") BigDecimal minPrice,
        @DecimalMin("0") BigDecimal maxPrice,
        @Pattern(regexp = "newest|price_asc|price_desc|rating|name",
                message = "must be one of newest, price_asc, price_desc, rating, name") String sort,
        @Min(0) @Max(100_000) Integer page,
        @Min(1) @Max(100) Integer size) {

    public ProductQuery {
        sort = sort == null ? "newest" : sort;
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
    }

    @AssertTrue(message = "minPrice must not be greater than maxPrice")
    public boolean isPriceRangeValid() {
        return minPrice == null || maxPrice == null || minPrice.compareTo(maxPrice) <= 0;
    }
}
