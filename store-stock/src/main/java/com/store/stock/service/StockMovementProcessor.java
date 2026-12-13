package com.store.stock.service;

import com.store.stock.client.ProductClient;
import com.store.stock.generated.model.ProductSummary;
import com.store.stock.mapper.StockMapper;
import com.store.stock.messaging.StockMovementCommandPayload;
import com.store.stock.persistence.StockErrorCode;
import com.store.stock.persistence.StockLineEntity;
import com.store.stock.persistence.StockLineRepository;
import com.store.stock.persistence.StockOperationEntity;
import com.store.stock.persistence.StockOperationRepository;
import com.store.stock.persistence.StockOperationState;
import com.store.stock.persistence.StockOperationType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class StockMovementProcessor {

    private final StockOperationRepository stockOperationRepository;
    private final StockLineRepository stockLineRepository;
    private final ProductClient productClient;
    private final StockMapper stockMapper;

    @Transactional
    public void process(StockMovementCommandPayload command) {
        Optional<StockOperationEntity> operationOpt = stockOperationRepository.findById(command.getOperationId());
        if (operationOpt.isEmpty()) {
            log.warn("Ignoring stock movement command for unknown operationId={}", command.getOperationId());
            return;
        }

        StockOperationEntity operation = operationOpt.get();
        if (operation.getStatus() != StockOperationState.PENDING) {
            log.debug("Skipping already processed operationId={} with status={}",
                    operation.getOperationId(), operation.getStatus());
            return;
        }

        BigDecimal quantity = stockMapper.toQuantityDecimal(command.getQuantity());
        if (operation.getOperationType() == StockOperationType.ADD) {
            processAdd(operation, quantity);
        } else {
            processRemove(operation, quantity);
        }
    }

    private void processAdd(StockOperationEntity operation, BigDecimal quantity) {
        Optional<ProductSummary> productOpt = productClient.findProductById(operation.getProductId());
        if (productOpt.isEmpty()) {
            markFailed(operation, StockErrorCode.PRODUCT_NOT_FOUND,
                    "Product not found for productId=" + operation.getProductId() + ".");
            return;
        }

        ProductSummary product = productOpt.get();
        if (!Boolean.TRUE.equals(product.getActive())) {
            markFailed(operation, StockErrorCode.PRODUCT_INACTIVE,
                    "Product is inactive for productId=" + operation.getProductId() + ".");
            return;
        }

        Optional<StockLineEntity> existingOpt = stockLineRepository.findByExactTuple(
                operation.getProductId(), operation.getLot(), operation.getExpirationDate());

        StockLineEntity savedLine;
        if (existingOpt.isPresent()) {
            StockLineEntity existing = existingOpt.get();
            existing.setQuantity(existing.getQuantity().add(quantity));
            savedLine = stockLineRepository.save(existing);
        } else {
            StockLineEntity created = StockLineEntity.builder()
                    .productId(operation.getProductId())
                    .quantity(quantity)
                    .lot(operation.getLot())
                    .expirationDate(operation.getExpirationDate())
                    .build();
            savedLine = stockLineRepository.save(created);
        }

        markCompleted(operation, savedLine.getStockId());
    }

    private void processRemove(StockOperationEntity operation, BigDecimal quantity) {
        Optional<StockLineEntity> existingOpt = stockLineRepository.findByExactTuple(
                operation.getProductId(), operation.getLot(), operation.getExpirationDate());

        if (existingOpt.isEmpty()) {
            markFailed(operation, StockErrorCode.STOCK_NOT_FOUND,
                    "Stock line not found for productId=" + operation.getProductId()
                            + ", lot=" + operation.getLot()
                            + ", expirationDate=" + operation.getExpirationDate() + ".");
            return;
        }

        StockLineEntity existing = existingOpt.get();
        int comparison = quantity.compareTo(existing.getQuantity());
        if (comparison > 0) {
            markFailed(operation, StockErrorCode.INSUFFICIENT_STOCK,
                    "Insufficient stock quantity available for productId=" + operation.getProductId()
                            + ", lot=" + operation.getLot()
                            + ", expirationDate=" + operation.getExpirationDate() + ".");
            return;
        }

        if (comparison == 0) {
            stockLineRepository.delete(existing);
            markCompleted(operation, null);
        } else {
            existing.setQuantity(existing.getQuantity().subtract(quantity));
            StockLineEntity saved = stockLineRepository.save(existing);
            markCompleted(operation, saved.getStockId());
        }
    }

    private void markCompleted(StockOperationEntity operation, Long stockId) {
        operation.setStatus(StockOperationState.COMPLETED);
        operation.setStockId(stockId);
        operation.setErrorCode(null);
        operation.setErrorDetail(null);
        operation.setUpdatedAt(Instant.now());
        stockOperationRepository.save(operation);
    }

    private void markFailed(StockOperationEntity operation, StockErrorCode errorCode, String errorDetail) {
        operation.setStatus(StockOperationState.FAILED);
        operation.setStockId(null);
        operation.setErrorCode(errorCode);
        operation.setErrorDetail(errorDetail);
        operation.setUpdatedAt(Instant.now());
        stockOperationRepository.save(operation);
    }
}
