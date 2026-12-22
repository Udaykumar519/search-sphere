package com.searchsphere.product;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    @Query("select p.id as id, p.version as version from Product p")
    List<IdAndVersion> findVersions();

    record IdAndVersion(Long id, Long version) {
    }

    List<Product> findFirst500ByIdGreaterThanOrderById(long id);

    @Query("select distinct p.category from Product p order by p.category")
    List<String> findCategories();

    @Query("select distinct p.brand from Product p order by p.brand")
    List<String> findBrands();
}
