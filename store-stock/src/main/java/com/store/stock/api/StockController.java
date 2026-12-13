package com.store.stock.api;

import com.store.stock.generated.api.StockApi;
import com.store.stock.generated.model.StockMovementRequest;
import com.store.stock.generated.model.StockOperationAccepted;
import com.store.stock.generated.model.StockPage;
import com.store.stock.service.StockCommandService;
import com.store.stock.service.StockQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.LocalDate;

@RestController
@Profile("api")
@RequiredArgsConstructor
public class StockController implements StockApi {

    private final StockCommandService stockCommandService;
    private final StockQueryService stockQueryService;

    @Override
    public ResponseEntity<StockOperationAccepted> addStock(StockMovementRequest stockMovementRequest) {
        StockOperationAccepted accepted = stockCommandService.submitAdd(stockMovementRequest);
        return ResponseEntity.accepted()
                .location(URI.create("/api/v1/stock/operations/" + accepted.getOperationId()))
                .body(accepted);
    }

    @Override
    public ResponseEntity<StockOperationAccepted> removeStock(StockMovementRequest stockMovementRequest) {
        StockOperationAccepted accepted = stockCommandService.submitRemove(stockMovementRequest);
        return ResponseEntity.accepted()
                .location(URI.create("/api/v1/stock/operations/" + accepted.getOperationId()))
                .body(accepted);
    }

    @Override
    public ResponseEntity<StockPage> listStock(
            Long productId,
            String lot,
            LocalDate expirationDate,
            Integer page,
            Integer size) {
        int resolvedPage = page != null ? page : 0;
        int resolvedSize = size != null ? size : 20;
        return ResponseEntity.ok(stockQueryService.listStock(productId, lot, expirationDate, resolvedPage, resolvedSize));
    }
}
