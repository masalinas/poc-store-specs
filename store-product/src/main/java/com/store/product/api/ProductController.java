package com.store.product.api;

import com.store.product.generated.api.ProductsApi;
import com.store.product.generated.model.CreateProductRequest;
import com.store.product.generated.model.Product;
import com.store.product.generated.model.ProductPage;
import com.store.product.generated.model.UpdateProductRequest;
import com.store.product.service.ProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ProductController implements ProductsApi {

    private final ProductService productService;

    @Override
    public ResponseEntity<Product> createProduct(CreateProductRequest createProductRequest) {
        Product created = productService.createProduct(createProductRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Override
    public ResponseEntity<Void> deleteProduct(Long productId) {
        productService.deleteProduct(productId);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<Product> getProductById(Long productId) {
        return ResponseEntity.ok(productService.getProductById(productId));
    }

    @Override
    public ResponseEntity<ProductPage> listProducts(Integer page, Integer size, Boolean active) {
        return ResponseEntity.ok(productService.listProducts(page, size, active));
    }

    @Override
    public ResponseEntity<Product> updateProduct(Long productId, UpdateProductRequest updateProductRequest) {
        return ResponseEntity.ok(productService.updateProduct(productId, updateProductRequest));
    }
}
