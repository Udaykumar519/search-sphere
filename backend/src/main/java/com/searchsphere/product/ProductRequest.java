package com.searchsphere.product;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// Body for creating or fully replacing a product. The server sets the id and timestamps.
public record ProductRequest(
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Size(max = 5000) String description,
        @NotBlank @Size(max = 100) String brand,
        @NotBlank @Size(max = 100) String category,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal price,
        @NotNull @DecimalMin("0") @DecimalMax("5") Double rating,
        @NotNull Boolean inStock,
        @NotNull @Size(max = 20) List<@NotBlank @Size(max = 50) String> tags) {
}
