package com.store.stock.mapper;

import com.store.stock.generated.model.ProductSummary;
import com.store.stock.generated.model.StockOperationAccepted;
import com.store.stock.generated.model.StockOperationStatus;
import com.store.stock.generated.model.StockPage;
import com.store.stock.persistence.StockErrorCode;
import com.store.stock.persistence.StockLineEntity;
import com.store.stock.persistence.StockOperationEntity;
import com.store.stock.persistence.StockOperationState;
import com.store.stock.persistence.StockOperationType;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class StockMapperTest {

    private final StockMapper mapper = Mappers.getMapper(StockMapper.class);

    @Test
    void mapsBigDecimalAndDoublePreservingScale() {
        BigDecimal decimal = mapper.toQuantityDecimal(12.5);
        assertThat(decimal).isEqualByComparingTo("12.5000");
        assertThat(decimal.scale()).isEqualTo(4);
        assertThat(mapper.toQuantityDouble(decimal)).isEqualTo(12.5);
    }

    @Test
    void mapsOperationAcceptedAndStatusWithErrorCode() {
        UUID opId = UUID.randomUUID();
        Instant now = Instant.parse("2026-12-12T22:30:00Z");
        StockOperationEntity entity = StockOperationEntity.builder()
                .operationId(opId)
                .operationType(StockOperationType.REMOVE)
                .status(StockOperationState.FAILED)
                .productId(1L)
                .quantity(new BigDecimal("50.0000"))
                .lot("LOT-01")
                .expirationDate(LocalDate.of(2027, 6, 30))
                .errorCode(StockErrorCode.INSUFFICIENT_STOCK)
                .errorDetail("Insufficient stock")
                .createdAt(now)
                .updatedAt(now.plusSeconds(1))
                .build();

        StockOperationAccepted accepted = mapper.toOperationAccepted(entity);
        assertThat(accepted.getOperationId()).isEqualTo(opId);
        assertThat(accepted.getStatus()).isEqualTo(StockOperationAccepted.StatusEnum.ACCEPTED);

        StockOperationStatus status = mapper.toOperationStatus(entity);
        assertThat(status.getOperationType()).isEqualTo(StockOperationStatus.OperationTypeEnum.REMOVE);
        assertThat(status.getStatus()).isEqualTo(StockOperationStatus.StatusEnum.FAILED);
        assertThat(status.getErrorCode()).isEqualTo(StockOperationStatus.ErrorCodeEnum.INSUFFICIENT_STOCK);
        assertThat(status.getQuantity()).isEqualTo(50.0);
        assertThat(status.getStockId()).isNull();
    }

    @Test
    void mapsStockPageWithProductSummary() {
        StockLineEntity line = StockLineEntity.builder()
                .stockId(10L)
                .productId(1L)
                .quantity(new BigDecimal("25.5000"))
                .lot("LOT-01")
                .expirationDate(LocalDate.of(2027, 6, 30))
                .build();
        ProductSummary product = new ProductSummary()
                .productId(1L)
                .code("PROD-001")
                .description("Milk")
                .active(true);

        Page<StockLineEntity> page = new PageImpl<>(List.of(line), PageRequest.of(0, 20), 1);
        StockPage stockPage = mapper.toStockPage(page, Map.of(1L, product));

        assertThat(stockPage.getItems()).hasSize(1);
        assertThat(stockPage.getItems().getFirst().getStockId()).isEqualTo(10L);
        assertThat(stockPage.getItems().getFirst().getQuantity()).isEqualTo(25.5);
        assertThat(stockPage.getItems().getFirst().getProduct().getCode()).isEqualTo("PROD-001");
        assertThat(stockPage.getTotalElements()).isEqualTo(1L);
        assertThat(stockPage.getTotalPages()).isEqualTo(1);
    }
}
