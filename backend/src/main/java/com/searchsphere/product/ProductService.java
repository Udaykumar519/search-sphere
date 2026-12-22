package com.searchsphere.product;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProductService {

    private final ProductRepository repository;

    public ProductService(ProductRepository repository) {
        this.repository = repository;
    }

    public ProductPageResponse find(ProductQuery query) {
        PageRequest page = PageRequest.of(query.page(), query.size(), sortFor(query.sort()));
        return ProductPageResponse.from(repository.findAll(ProductSpecifications.matching(query), page));
    }

    public ProductFiltersResponse findFilters() {
        return new ProductFiltersResponse(repository.findCategories(), repository.findBrands());
    }

    public ProductResponse findById(long id) {
        return ProductResponse.from(load(id));
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        return ProductResponse.from(repository.save(new Product(request)));
    }

    // No save() needed: JPA writes changes to a loaded entity when the transaction commits.
    @Transactional
    public ProductResponse update(long id, ProductRequest request) {
        Product product = load(id);
        product.apply(request);
        return ProductResponse.from(product);
    }

    private Product load(long id) {
        return repository.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
    }

    private static Sort sortFor(String sort) {
        Sort primary = switch (sort) {
            case "newest" -> Sort.by("createdAt").descending();
            case "price_asc" -> Sort.by("price").ascending();
            case "price_desc" -> Sort.by("price").descending();
            case "rating" -> Sort.by("rating").descending();
            case "name" -> Sort.by("name").ascending();
            default -> throw new IllegalArgumentException("Unknown sort: " + sort);
        };
        // The id breaks ties; otherwise equal prices could repeat or go missing between pages.
        return primary.and(Sort.by("id"));
    }
}
