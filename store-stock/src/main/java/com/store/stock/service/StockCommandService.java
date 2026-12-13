package com.store.stock.service;

import com.store.stock.generated.model.StockMovementRequest;
import com.store.stock.generated.model.StockOperationAccepted;
import com.store.stock.mapper.StockMapper;
import com.store.stock.messaging.StockMovementCommandPayload;
import com.store.stock.messaging.StockMovementProducer;
import com.store.stock.persistence.StockOperationEntity;
import com.store.stock.persistence.StockOperationRepository;
import com.store.stock.persistence.StockOperationState;
import com.store.stock.persistence.StockOperationType;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@Profile("api")
@RequiredArgsConstructor
public class StockCommandService {

    private final StockOperationRepository stockOperationRepository;
    private final StockMovementProducer stockMovementProducer;
    private final StockMapper stockMapper;

    public StockOperationAccepted submitAdd(StockMovementRequest request) {
        return submit(StockOperationType.ADD, request);
    }

    public StockOperationAccepted submitRemove(StockMovementRequest request) {
        return submit(StockOperationType.REMOVE, request);
    }

    private StockOperationAccepted submit(StockOperationType operationType, StockMovementRequest request) {
        UUID operationId = UUID.randomUUID();
        Instant now = Instant.now();

        StockOperationEntity operation = StockOperationEntity.builder()
                .operationId(operationId)
                .operationType(operationType)
                .status(StockOperationState.PENDING)
                .productId(request.getProductId())
                .quantity(stockMapper.toQuantityDecimal(request.getQuantity()))
                .lot(request.getLot())
                .expirationDate(request.getExpirationDate())
                .createdAt(now)
                .updatedAt(now)
                .build();

        StockOperationEntity saved = stockOperationRepository.saveAndFlush(operation);

        StockMovementCommandPayload command = StockMovementCommandPayload.builder()
                .operationId(saved.getOperationId())
                .operationType(operationType)
                .productId(saved.getProductId())
                .quantity(request.getQuantity())
                .lot(saved.getLot())
                .expirationDate(saved.getExpirationDate())
                .requestedAt(now)
                .build();

        stockMovementProducer.publish(command);

        return stockMapper.toOperationAccepted(saved);
    }
}
