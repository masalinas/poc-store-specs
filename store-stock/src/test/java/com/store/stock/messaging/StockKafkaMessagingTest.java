package com.store.stock.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.store.stock.persistence.StockOperationType;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.kafka.KafkaConnectionDetails;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.support.SendResult;
import org.springframework.kafka.support.serializer.DeserializationException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockKafkaMessagingTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    private StockKafkaProperties properties;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        properties = new StockKafkaProperties();
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    @Test
    void producerPublishesCommandKeyedByProductId() {
        @SuppressWarnings("unchecked")
        SendResult<String, Object> sendResult = mock(SendResult.class);
        when(kafkaTemplate.send(eq("stock.movements"), eq("42"), any()))
                .thenReturn(CompletableFuture.completedFuture(sendResult));

        StockMovementProducer producer = new StockMovementProducer(kafkaTemplate, properties);
        StockMovementCommandPayload command = StockMovementCommandPayload.builder()
                .operationId(UUID.randomUUID())
                .operationType(StockOperationType.ADD)
                .productId(42L)
                .quantity(10.5)
                .requestedAt(Instant.now())
                .build();

        producer.publish(command);

        verify(kafkaTemplate).send("stock.movements", "42", command);
    }

    @Test
    void dltRecovererBuildsDeadLetterPayloadForDeserializationFailure() {
        @SuppressWarnings("unchecked")
        ObjectProvider<KafkaConnectionDetails> connectionDetailsProvider = mock(ObjectProvider.class);
        KafkaConfig kafkaConfig = new KafkaConfig(
                new KafkaProperties(), connectionDetailsProvider, properties, objectMapper);
        ConsumerRecordRecoverer recoverer = kafkaConfig.stockMovementDltRecoverer(kafkaTemplate);

        ConsumerRecord<String, Object> record = new ConsumerRecord<>("stock.movements", 0, 5L, "7", null);
        DeserializationException deserEx = new DeserializationException(
                "Invalid JSON", "{bad-json".getBytes(StandardCharsets.UTF_8), false, new RuntimeException("Parse error"));

        recoverer.accept(record, deserEx);

        ArgumentCaptor<StockMovementDeadLetterPayload> captor =
                ArgumentCaptor.forClass(StockMovementDeadLetterPayload.class);
        verify(kafkaTemplate).send(eq("stock.movements.dlt"), eq("7"), captor.capture());

        StockMovementDeadLetterPayload dlt = captor.getValue();
        assertThat(dlt.getOriginalTopic()).isEqualTo("stock.movements");
        assertThat(dlt.getOperationId()).isNull();
        assertThat(dlt.getRawPayload()).isEqualTo("{bad-json");
        assertThat(dlt.getErrorMessage()).isEqualTo("Parse error");
        assertThat(dlt.getFailedAt()).isNotNull();
    }
}
