package com.store.product.service;

import lombok.Getter;

@Getter
public class DuplicateProductCodeException extends RuntimeException {

	private static final long serialVersionUID = 1L;
    private final String code;

    public DuplicateProductCodeException(String code) {
        super("A product with code '" + code + "' already exists.");
        this.code = code;
    }
}
