package com.store.stock.service;

import java.util.UUID;

public class OperationNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

	public OperationNotFoundException(UUID operationId) {
        super("Stock operation not found with operationId=" + operationId + ".");
    }
}
