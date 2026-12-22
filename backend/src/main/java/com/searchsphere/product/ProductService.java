package com.searchsphere.product;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProductService {

    private final ProductRepository repository;
    private final ApplicationEventPublisher events;

    public ProductService(ProductRepository repository, ApplicationEventPublisher events) {
        this.repository = repository;
        this.events = events;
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
        return saveAndAnnounce(new Product(request), ProductChanged.Type.CREATED);
    }

    @Transactional
    public ProductResponse update(long id, ProductRequest request) {
        Product product = load(id);
        product.apply(request);
        return saveAndAnnounce(product, ProductChanged.Type.UPDATED);
    }

    @Transactional
    public void delete(long id) {
        Product product = load(id);
        repository.delete(product);
        repository.flush();
        events.publishEvent(new ProductChanged(ProductChanged.Type.DELETED, id, product.getVersion()));
    }

    // Flushing writes the change now, so the new version number is known. The outbox
    // listens for the event and stores it in this same transaction.
    private ProductResponse saveAndAnnounce(Product product, ProductChanged.Type type) {
        Product saved = repository.saveAndFlush(product);
        events.publishEvent(new ProductChanged(type, saved.getId(), saved.getVersion()));
        return ProductResponse.from(saved);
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
