package com.store.stock.messaging;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "store.stock.kafka")
@Getter
@Setter
public class StockKafkaProperties {

    private String movementsTopic = "stock.movements";
    private String dltTopic = "stock.movements.dlt";
    private long retryBackoffMs = 1000L;
    private long retryMaxAttempts = 3L;
}
