package com.store.product.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ProductRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private ProductRepository productRepository;

    @Test
    void flywayMigrationAndHibernateValidationSucceedAndQueriesWork() {
        ProductEntity active = productRepository.save(ProductEntity.builder()
                .code("PROD-001")
                .description("Active Milk")
                .active(true)
                .build());
        ProductEntity inactive = productRepository.save(ProductEntity.builder()
                .code("PROD-002")
                .description("Inactive Bread")
                .active(false)
                .build());

        assertThat(active.getProductId()).isNotNull().isPositive();
        assertThat(inactive.getProductId()).isNotNull().isPositive();
        assertThat(productRepository.existsByCode("PROD-001")).isTrue();
        assertThat(productRepository.existsByCode("MISSING")).isFalse();
        assertThat(productRepository.existsByCodeAndProductIdNot("PROD-001", active.getProductId())).isFalse();
        assertThat(productRepository.existsByCodeAndProductIdNot("PROD-001", inactive.getProductId())).isTrue();

        Page<ProductEntity> activePage = productRepository.findByActive(true, PageRequest.of(0, 10));
        assertThat(activePage.getTotalElements()).isEqualTo(1);
        assertThat(activePage.getContent().get(0).getCode()).isEqualTo("PROD-001");
    }
}
