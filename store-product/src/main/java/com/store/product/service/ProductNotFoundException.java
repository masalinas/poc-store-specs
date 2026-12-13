package com.store.product.service;

import lombok.Getter;

@Getter
public class ProductNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;
	private final Long productId;

    public ProductNotFoundException(Long productId) {
        super("Product with ID " + productId + " was not found.");
        this.productId = productId;
    }
}
