package com.store.product.service;

import com.store.product.generated.model.CreateProductRequest;
import com.store.product.generated.model.Product;
import com.store.product.generated.model.ProductPage;
import com.store.product.generated.model.UpdateProductRequest;
import com.store.product.mapper.ProductMapper;
import com.store.product.persistence.ProductEntity;
import com.store.product.persistence.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductMapper productMapper;

    public ProductPage listProducts(int page, int size, Boolean active) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "productId"));
        Page<ProductEntity> entityPage = (active == null)
                ? productRepository.findAll(pageable)
                : productRepository.findByActive(active, pageable);
        return productMapper.toPageDto(entityPage);
    }

    public Product getProductById(Long productId) {
        ProductEntity entity = findEntityOrThrow(productId);
        return productMapper.toDto(entity);
    }

    @Transactional
    public Product createProduct(CreateProductRequest request) {
        if (productRepository.existsByCode(request.getCode())) {
            throw new DuplicateProductCodeException(request.getCode());
        }
        ProductEntity entity = productMapper.toEntity(request);
        ProductEntity saved = productRepository.save(entity);
        return productMapper.toDto(saved);
    }

    @Transactional
    public Product updateProduct(Long productId, UpdateProductRequest request) {
        ProductEntity entity = findEntityOrThrow(productId);
        if (productRepository.existsByCodeAndProductIdNot(request.getCode(), productId)) {
            throw new DuplicateProductCodeException(request.getCode());
        }
        productMapper.updateEntity(request, entity);
        ProductEntity saved = productRepository.save(entity);
        return productMapper.toDto(saved);
    }

    @Transactional
    public void deleteProduct(Long productId) {
        ProductEntity entity = findEntityOrThrow(productId);
        entity.setActive(false);
        productRepository.save(entity);
    }

    private ProductEntity findEntityOrThrow(Long productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> new ProductNotFoundException(productId));
    }
}
