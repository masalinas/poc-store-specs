package com.store.stock;

import com.store.stock.api.OperationsController;
import com.store.stock.api.StockController;
import com.store.stock.messaging.StockMovementConsumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("worker")
@Testcontainers
class WorkerProfileStartupIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka-native:3.8.0");

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    void workerOnlyProfileLoadsConsumerWithoutRestControllersOrWebContext() {
        assertThat(applicationContext).isNotInstanceOf(WebApplicationContext.class);
        assertThat(applicationContext.getBeansOfType(StockMovementConsumer.class)).hasSize(1);
        assertThat(applicationContext.getBeansOfType(StockController.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(OperationsController.class)).isEmpty();
    }
}
