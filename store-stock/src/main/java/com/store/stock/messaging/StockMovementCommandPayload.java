package com.store.stock.messaging;

import com.store.stock.persistence.StockOperationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StockMovementCommandPayload {

    private UUID operationId;
    private StockOperationType operationType;
    private Long productId;
    private Double quantity;
    private String lot;
    private LocalDate expirationDate;
    private Instant requestedAt;
}
