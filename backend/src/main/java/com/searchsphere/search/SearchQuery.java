package com.searchsphere.search;

import java.math.BigDecimal;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Query parameters of GET /api/search. Only q is required.
public record SearchQuery(
        @NotBlank @Size(max = 200) String q,
        String category,
        String brand,
        Boolean inStock,
        @DecimalMin("0") BigDecimal minPrice,
        @DecimalMin("0") BigDecimal maxPrice,
        @DecimalMin("0") @DecimalMax("5") Double minRating,
        @Pattern(regexp = "relevance|newest|price_asc|price_desc|rating",
                message = "must be one of relevance, newest, price_asc, price_desc, rating") String sort,
        @Min(0) @Max(100_000) Integer page,
        @Min(1) @Max(100) Integer size) {

    public SearchQuery {
        sort = sort == null ? "relevance" : sort;
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
    }

    @AssertTrue(message = "minPrice must not be greater than maxPrice")
    public boolean isPriceRangeValid() {
        return minPrice == null || maxPrice == null || minPrice.compareTo(maxPrice) <= 0;
    }
}
