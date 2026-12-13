package com.store.stock.api;

import com.store.stock.generated.api.OperationsApi;
import com.store.stock.generated.model.StockOperationStatus;
import com.store.stock.service.StockQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@Profile("api")
@RequiredArgsConstructor
public class OperationsController implements OperationsApi {

    private final StockQueryService stockQueryService;

    @Override
    public ResponseEntity<StockOperationStatus> getStockOperationStatus(UUID operationId) {
        return ResponseEntity.ok(stockQueryService.getOperationStatus(operationId));
    }
}
