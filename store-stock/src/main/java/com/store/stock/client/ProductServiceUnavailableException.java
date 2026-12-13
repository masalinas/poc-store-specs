package com.store.stock.client;

public class ProductServiceUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

	public ProductServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public ProductServiceUnavailableException(String message) {
        super(message);
    }
}
