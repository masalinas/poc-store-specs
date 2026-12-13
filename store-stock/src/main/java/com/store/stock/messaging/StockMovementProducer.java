package com.store.stock.messaging;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@Profile("api")
@RequiredArgsConstructor
public class StockMovementProducer {

    private static final long SEND_TIMEOUT_SECONDS = 5L;

    private final KafkaTemplate<String, Object> stockKafkaTemplate;
    private final StockKafkaProperties stockKafkaProperties;

    public void publish(StockMovementCommandPayload command) {
        String key = String.valueOf(command.getProductId());
        try {
            stockKafkaTemplate.send(stockKafkaProperties.getMovementsTopic(), key, command)
                    .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing stock movement command to Kafka", ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new IllegalStateException("Failed to publish stock movement command to Kafka", ex);
        }
    }
}
