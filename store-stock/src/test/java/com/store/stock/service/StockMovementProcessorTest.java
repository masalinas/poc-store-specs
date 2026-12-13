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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockMovementProcessorTest {

    @Mock
    private StockOperationRepository operationRepository;

    @Mock
    private StockLineRepository stockLineRepository;

    @Mock
    private ProductClient productClient;

    private StockMovementProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new StockMovementProcessor(
                operationRepository, stockLineRepository, productClient, Mappers.getMapper(StockMapper.class));
    }

    @Test
    void addCreatesNewStockLineWhenProductActiveAndNoExistingLine() {
        UUID opId = UUID.randomUUID();
        StockOperationEntity op = pendingOperation(opId, StockOperationType.ADD, 1L, "12.5000", "LOT-1", null);
        when(operationRepository.findById(opId)).thenReturn(Optional.of(op));
        when(productClient.findProductById(1L)).thenReturn(Optional.of(activeProduct(1L, true)));
        when(stockLineRepository.findByExactTuple(1L, "LOT-1", null)).thenReturn(Optional.empty());
        when(stockLineRepository.save(any(StockLineEntity.class))).thenAnswer(inv -> {
            StockLineEntity saved = inv.getArgument(0);
            saved.setStockId(100L);
            return saved;
        });

        processor.process(command(opId, StockOperationType.ADD, 1L, 12.5, "LOT-1", null));

        assertThat(op.getStatus()).isEqualTo(StockOperationState.COMPLETED);
        assertThat(op.getStockId()).isEqualTo(100L);
        assertThat(op.getErrorCode()).isNull();
        verify(operationRepository).save(op);
    }

    @Test
    void addIncrementsExistingStockLine() {
        UUID opId = UUID.randomUUID();
        StockOperationEntity op = pendingOperation(opId, StockOperationType.ADD, 1L, "0.2000", null, null);
        StockLineEntity existing = StockLineEntity.builder()
                .stockId(10L)
                .productId(1L)
                .quantity(new BigDecimal("0.1000"))
                .build();
        when(operationRepository.findById(opId)).thenReturn(Optional.of(op));
        when(productClient.findProductById(1L)).thenReturn(Optional.of(activeProduct(1L, true)));
        when(stockLineRepository.findByExactTuple(1L, null, null)).thenReturn(Optional.of(existing));
        when(stockLineRepository.save(existing)).thenReturn(existing);

        processor.process(command(opId, StockOperationType.ADD, 1L, 0.2, null, null));

        assertThat(existing.getQuantity()).isEqualByComparingTo("0.3000");
        assertThat(op.getStatus()).isEqualTo(StockOperationState.COMPLETED);
        assertThat(op.getStockId()).isEqualTo(10L);
    }

    @Test
    void addFailsWithProductNotFound() {
        UUID opId = UUID.randomUUID();
        StockOperationEntity op = pendingOperation(opId, StockOperationType.ADD, 99L, "5.0000", null, null);
        when(operationRepository.findById(opId)).thenReturn(Optional.of(op));
        when(productClient.findProductById(99L)).thenReturn(Optional.empty());

        processor.process(command(opId, StockOperationType.ADD, 99L, 5.0, null, null));

        assertThat(op.getStatus()).isEqualTo(StockOperationState.FAILED);
        assertThat(op.getErrorCode()).isEqualTo(StockErrorCode.PRODUCT_NOT_FOUND);
        verify(stockLineRepository, never()).save(any());
    }

    @Test
    void addFailsWithProductInactive() {
        UUID opId = UUID.randomUUID();
        StockOperationEntity op = pendingOperation(opId, StockOperationType.ADD, 2L, "5.0000", null, null);
        when(operationRepository.findById(opId)).thenReturn(Optional.of(op));
        when(productClient.findProductById(2L)).thenReturn(Optional.of(activeProduct(2L, false)));

        processor.process(command(opId, StockOperationType.ADD, 2L, 5.0, null, null));

        assertThat(op.getStatus()).isEqualTo(StockOperationState.FAILED);
        assertThat(op.getErrorCode()).isEqualTo(StockErrorCode.PRODUCT_INACTIVE);
        verify(stockLineRepository, never()).save(any());
    }

    @Test
    void removeDeletesLineOnExactBigDecimalMatch() {
        UUID opId = UUID.randomUUID();
        StockOperationEntity op = pendingOperation(opId, StockOperationType.REMOVE, 1L, "0.3000", null, null);
        StockLineEntity existing = StockLineEntity.builder()
                .stockId(10L)
                .productId(1L)
                .quantity(new BigDecimal("0.3000"))
                .build();
        when(operationRepository.findById(opId)).thenReturn(Optional.of(op));
        when(stockLineRepository.findByExactTuple(1L, null, null)).thenReturn(Optional.of(existing));

        processor.process(command(opId, StockOperationType.REMOVE, 1L, 0.3, null, null));

        verify(stockLineRepository).delete(existing);
        assertThat(op.getStatus()).isEqualTo(StockOperationState.COMPLETED);
        assertThat(op.getStockId()).isNull();
    }

    @Test
    void removeDecrementsQuantityWhenLessThanAvailable() {
        UUID opId = UUID.randomUUID();
        StockOperationEntity op = pendingOperation(opId, StockOperationType.REMOVE, 1L, "3.2500", "LOT-1", null);
        StockLineEntity existing = StockLineEntity.builder()
                .stockId(10L)
                .productId(1L)
                .quantity(new BigDecimal("10.0000"))
                .lot("LOT-1")
                .build();
        when(operationRepository.findById(opId)).thenReturn(Optional.of(op));
        when(stockLineRepository.findByExactTuple(1L, "LOT-1", null)).thenReturn(Optional.of(existing));
        when(stockLineRepository.save(existing)).thenReturn(existing);

        processor.process(command(opId, StockOperationType.REMOVE, 1L, 3.25, "LOT-1", null));

        assertThat(existing.getQuantity()).isEqualByComparingTo("6.7500");
        assertThat(op.getStatus()).isEqualTo(StockOperationState.COMPLETED);
        assertThat(op.getStockId()).isEqualTo(10L);
    }

    @Test
    void removeFailsWithStockNotFound() {
        UUID opId = UUID.randomUUID();
        StockOperationEntity op = pendingOperation(opId, StockOperationType.REMOVE, 1L, "1.0000", "MISSING", null);
        when(operationRepository.findById(opId)).thenReturn(Optional.of(op));
        when(stockLineRepository.findByExactTuple(1L, "MISSING", null)).thenReturn(Optional.empty());

        processor.process(command(opId, StockOperationType.REMOVE, 1L, 1.0, "MISSING", null));

        assertThat(op.getStatus()).isEqualTo(StockOperationState.FAILED);
        assertThat(op.getErrorCode()).isEqualTo(StockErrorCode.STOCK_NOT_FOUND);
    }

    @Test
    void removeFailsWithInsufficientStock() {
        UUID opId = UUID.randomUUID();
        StockOperationEntity op = pendingOperation(opId, StockOperationType.REMOVE, 1L, "20.0000", null, null);
        StockLineEntity existing = StockLineEntity.builder()
                .stockId(10L)
                .productId(1L)
                .quantity(new BigDecimal("10.0000"))
                .build();
        when(operationRepository.findById(opId)).thenReturn(Optional.of(op));
        when(stockLineRepository.findByExactTuple(1L, null, null)).thenReturn(Optional.of(existing));

        processor.process(command(opId, StockOperationType.REMOVE, 1L, 20.0, null, null));

        assertThat(op.getStatus()).isEqualTo(StockOperationState.FAILED);
        assertThat(op.getErrorCode()).isEqualTo(StockErrorCode.INSUFFICIENT_STOCK);
        assertThat(existing.getQuantity()).isEqualByComparingTo("10.0000");
        verify(stockLineRepository, never()).delete(any(StockLineEntity.class));
    }

    @Test
    void skipsRedeliveredAlreadyCompletedOperation() {
        UUID opId = UUID.randomUUID();
        StockOperationEntity op = pendingOperation(opId, StockOperationType.ADD, 1L, "5.0000", null, null);
        op.setStatus(StockOperationState.COMPLETED);
        when(operationRepository.findById(opId)).thenReturn(Optional.of(op));

        processor.process(command(opId, StockOperationType.ADD, 1L, 5.0, null, null));

        verify(productClient, never()).findProductById(any());
        verify(stockLineRepository, never()).save(any());
        verify(operationRepository, never()).save(any());
    }

    private StockOperationEntity pendingOperation(
            UUID id, StockOperationType type, Long productId, String qty, String lot, LocalDate exp) {
        return StockOperationEntity.builder()
                .operationId(id)
                .operationType(type)
                .status(StockOperationState.PENDING)
                .productId(productId)
                .quantity(new BigDecimal(qty))
                .lot(lot)
                .expirationDate(exp)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
    }

    private StockMovementCommandPayload command(
            UUID id, StockOperationType type, Long productId, Double qty, String lot, LocalDate exp) {
        return StockMovementCommandPayload.builder()
                .operationId(id)
                .operationType(type)
                .productId(productId)
                .quantity(qty)
                .lot(lot)
                .expirationDate(exp)
                .requestedAt(Instant.now())
                .build();
    }

    private ProductSummary activeProduct(Long id, boolean active) {
        return new ProductSummary().productId(id).code("P-" + id).description("Desc").active(active);
    }
}
