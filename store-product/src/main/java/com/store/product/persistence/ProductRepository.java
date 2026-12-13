package com.store.product.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<ProductEntity, Long> {

    Page<ProductEntity> findByActive(boolean active, Pageable pageable);

    boolean existsByCode(String code);

    boolean existsByCodeAndProductIdNot(String code, Long productId);
}
