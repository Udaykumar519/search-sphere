package com.searchsphere.product;

import java.util.List;

public record ProductFiltersResponse(List<String> categories, List<String> brands) {
}
