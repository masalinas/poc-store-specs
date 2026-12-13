package com.store.product.service;

import com.store.product.generated.model.CreateProductRequest;
import com.store.product.generated.model.Product;
import com.store.product.generated.model.ProductPage;
import com.store.product.generated.model.UpdateProductRequest;
import com.store.product.mapper.ProductMapper;
import com.store.product.persistence.ProductEntity;
import com.store.product.persistence.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    private ProductService productService;

    @BeforeEach
    void setUp() {
        productService = new ProductService(productRepository, Mappers.getMapper(ProductMapper.class));
    }

    @Test
    void listProductsWithoutActiveFilterReturnsAllProducts() {
        ProductEntity first = entity(1L, "PROD-001", "Milk", true);
        ProductEntity second = entity(2L, "PROD-002", "Bread", false);
        Page<ProductEntity> page = new PageImpl<>(List.of(first, second));
        when(productRepository.findAll(any(Pageable.class))).thenReturn(page);

        ProductPage result = productService.listProducts(0, 20, null);

        assertThat(result.getItems()).hasSize(2);
        assertThat(result.getTotalElements()).isEqualTo(2L);
        assertThat(result.getTotalPages()).isEqualTo(1);
        verify(productRepository).findAll(any(Pageable.class));
        verify(productRepository, never()).findByActive(eq(true), any(Pageable.class));
    }

    @Test
    void listProductsWithActiveFilterQueriesByActive() {
        ProductEntity active = entity(1L, "PROD-001", "Milk", true);
        Page<ProductEntity> page = new PageImpl<>(List.of(active));
        when(productRepository.findByActive(eq(true), any(Pageable.class))).thenReturn(page);

        ProductPage result = productService.listProducts(0, 20, true);

        assertThat(result.getItems()).hasSize(1);
        assertThat(result.getItems().get(0).getCode()).isEqualTo("PROD-001");
        verify(productRepository).findByActive(eq(true), any(Pageable.class));
    }

    @Test
    void getProductByIdReturnsProductWhenFound() {
        ProductEntity entity = entity(10L, "PROD-010", "Cheese", true);
        when(productRepository.findById(10L)).thenReturn(Optional.of(entity));

        Product result = productService.getProductById(10L);

        assertThat(result.getProductId()).isEqualTo(10L);
        assertThat(result.getCode()).isEqualTo("PROD-010");
        assertThat(result.getDescription()).isEqualTo("Cheese");
        assertThat(result.getActive()).isTrue();
    }

    @Test
    void getProductByIdThrowsNotFoundWhenMissing() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.getProductById(99L))
                .isInstanceOf(ProductNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void createProductDefaultsActiveToTrueWhenNull() {
        CreateProductRequest request = new CreateProductRequest("PROD-001", "Milk").active(null);
        when(productRepository.existsByCode("PROD-001")).thenReturn(false);
        when(productRepository.save(any(ProductEntity.class))).thenAnswer(invocation -> {
            ProductEntity saved = invocation.getArgument(0);
            saved.setProductId(1L);
            return saved;
        });

        Product result = productService.createProduct(request);

        ArgumentCaptor<ProductEntity> captor = ArgumentCaptor.forClass(ProductEntity.class);
        verify(productRepository).save(captor.capture());
        assertThat(captor.getValue().isActive()).isTrue();
        assertThat(result.getProductId()).isEqualTo(1L);
        assertThat(result.getActive()).isTrue();
    }

    @Test
    void createProductThrowsConflictOnDuplicateCode() {
        CreateProductRequest request = new CreateProductRequest("PROD-001", "Milk");
        when(productRepository.existsByCode("PROD-001")).thenReturn(true);

        assertThatThrownBy(() -> productService.createProduct(request))
                .isInstanceOf(DuplicateProductCodeException.class)
                .hasMessageContaining("PROD-001");
        verify(productRepository, never()).save(any());
    }

    @Test
    void updateProductUpdatesFieldsAndSupportsReactivation() {
        ProductEntity existing = entity(5L, "PROD-005", "Old Desc", false);
        UpdateProductRequest request = new UpdateProductRequest("PROD-005", "New Desc", true);
        when(productRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(productRepository.existsByCodeAndProductIdNot("PROD-005", 5L)).thenReturn(false);
        when(productRepository.save(any(ProductEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Product result = productService.updateProduct(5L, request);

        assertThat(result.getProductId()).isEqualTo(5L);
        assertThat(result.getDescription()).isEqualTo("New Desc");
        assertThat(result.getActive()).isTrue();
    }

    @Test
    void updateProductThrowsConflictWhenCodeUsedByAnotherProduct() {
        ProductEntity existing = entity(5L, "PROD-005", "Old Desc", true);
        UpdateProductRequest request = new UpdateProductRequest("PROD-001", "New Desc", true);
        when(productRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(productRepository.existsByCodeAndProductIdNot("PROD-001", 5L)).thenReturn(true);

        assertThatThrownBy(() -> productService.updateProduct(5L, request))
                .isInstanceOf(DuplicateProductCodeException.class)
                .hasMessageContaining("PROD-001");
        verify(productRepository, never()).save(any());
    }

    @Test
    void updateProductThrowsNotFoundWhenMissing() {
        UpdateProductRequest request = new UpdateProductRequest("PROD-099", "Desc", true);
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.updateProduct(99L, request))
                .isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    void deleteProductPerformsSoftDelete() {
        ProductEntity existing = entity(7L, "PROD-007", "Juice", true);
        when(productRepository.findById(7L)).thenReturn(Optional.of(existing));

        productService.deleteProduct(7L);

        assertThat(existing.isActive()).isFalse();
        verify(productRepository).save(existing);
        verify(productRepository, never()).delete(any());
        verify(productRepository, never()).deleteById(any());
    }

    @Test
    void deleteProductThrowsNotFoundWhenMissing() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.deleteProduct(99L))
                .isInstanceOf(ProductNotFoundException.class);
    }

    private ProductEntity entity(Long id, String code, String description, boolean active) {
        return ProductEntity.builder()
                .productId(id)
                .code(code)
                .description(description)
                .active(active)
                .build();
    }
}
