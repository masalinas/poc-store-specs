package com.store.stock.messaging;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StockMovementDeadLetterPayload {

    private String originalTopic;
    private UUID operationId;
    private String errorMessage;
    private String rawPayload;
    private Instant failedAt;
}
