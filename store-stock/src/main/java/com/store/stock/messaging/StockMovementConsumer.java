package com.store.stock.messaging;

import com.store.stock.service.StockMovementProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("worker")
@RequiredArgsConstructor
public class StockMovementConsumer {

    private final StockMovementProcessor stockMovementProcessor;

    @KafkaListener(
            topics = "${store.stock.kafka.movements-topic}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "stockMovementKafkaListenerContainerFactory"
    )
    public void consume(StockMovementCommandPayload command) {
        log.debug("Consuming stock movement command operationId={} type={} productId={}",
                command.getOperationId(), command.getOperationType(), command.getProductId());
        stockMovementProcessor.process(command);
    }
}
