package com.store.stock.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.kafka.KafkaConnectionDetails;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.util.backoff.FixedBackOff;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class KafkaConfig {

    private final KafkaProperties kafkaProperties;
    private final ObjectProvider<KafkaConnectionDetails> kafkaConnectionDetailsProvider;
    private final StockKafkaProperties stockKafkaProperties;
    private final ObjectMapper objectMapper;

    @Bean
    public NewTopic stockMovementsTopic() {
        return TopicBuilder.name(stockKafkaProperties.getMovementsTopic())
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic stockMovementsDltTopic() {
        return TopicBuilder.name(stockKafkaProperties.getDltTopic())
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public ProducerFactory<String, Object> stockProducerFactory() {
        Map<String, Object> props = new HashMap<>(kafkaProperties.buildProducerProperties(null));
        KafkaConnectionDetails connectionDetails = kafkaConnectionDetailsProvider.getIfAvailable();
        if (connectionDetails != null) {
            props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, connectionDetails.getProducerBootstrapServers());
        }
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        JsonSerializer<Object> valueSerializer = new JsonSerializer<>(objectMapper);
        valueSerializer.setAddTypeInfo(false);
        return new DefaultKafkaProducerFactory<>(props, new StringSerializer(), valueSerializer);
    }

    @Bean
    public KafkaTemplate<String, Object> stockKafkaTemplate(
            ProducerFactory<String, Object> stockProducerFactory) {
        return new KafkaTemplate<>(stockProducerFactory);
    }

    @Bean
    @Profile("worker")
    public ConsumerFactory<String, StockMovementCommandPayload> stockMovementConsumerFactory() {
        Map<String, Object> props = new HashMap<>(kafkaProperties.buildConsumerProperties(null));
        KafkaConnectionDetails connectionDetails = kafkaConnectionDetailsProvider.getIfAvailable();
        if (connectionDetails != null) {
            props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, connectionDetails.getConsumerBootstrapServers());
        }
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class);

        JsonDeserializer<StockMovementCommandPayload> jsonDeserializer =
                new JsonDeserializer<>(StockMovementCommandPayload.class, objectMapper, false);
        jsonDeserializer.addTrustedPackages("com.store.stock.messaging");

        ErrorHandlingDeserializer<StockMovementCommandPayload> errorHandlingDeserializer =
                new ErrorHandlingDeserializer<>(jsonDeserializer);

        return new DefaultKafkaConsumerFactory<>(props, new StringDeserializer(), errorHandlingDeserializer);
    }

    @Bean
    @Profile("worker")
    public ConsumerRecordRecoverer stockMovementDltRecoverer(
            KafkaTemplate<String, Object> stockKafkaTemplate) {
        return (record, exception) -> {
            StockMovementDeadLetterPayload payload = buildDeadLetterPayload(record, exception);
            String key = record.key() != null ? record.key().toString() : null;
            log.warn("Routing failed record from topic={} partition={} offset={} to DLT={}: {}",
                    record.topic(), record.partition(), record.offset(),
                    stockKafkaProperties.getDltTopic(), payload.getErrorMessage());
            stockKafkaTemplate.send(stockKafkaProperties.getDltTopic(), key, payload);
        };
    }

    @Bean
    @Profile("worker")
    public DefaultErrorHandler stockMovementErrorHandler(ConsumerRecordRecoverer stockMovementDltRecoverer) {
        FixedBackOff backOff = new FixedBackOff(
                stockKafkaProperties.getRetryBackoffMs(),
                stockKafkaProperties.getRetryMaxAttempts());
        DefaultErrorHandler errorHandler = new DefaultErrorHandler(stockMovementDltRecoverer, backOff);
        errorHandler.addNotRetryableExceptions(DeserializationException.class);
        return errorHandler;
    }

    @Bean
    @Profile("worker")
    public ConcurrentKafkaListenerContainerFactory<String, StockMovementCommandPayload>
    stockMovementKafkaListenerContainerFactory(
            ConsumerFactory<String, StockMovementCommandPayload> stockMovementConsumerFactory,
            DefaultErrorHandler stockMovementErrorHandler) {
        ConcurrentKafkaListenerContainerFactory<String, StockMovementCommandPayload> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(stockMovementConsumerFactory);
        factory.setCommonErrorHandler(stockMovementErrorHandler);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        return factory;
    }

    StockMovementDeadLetterPayload buildDeadLetterPayload(ConsumerRecord<?, ?> record, Exception exception) {
        UUID operationId = null;
        String rawPayload = null;

        if (record.value() instanceof StockMovementCommandPayload command) {
            operationId = command.getOperationId();
            try {
                rawPayload = objectMapper.writeValueAsString(command);
            } catch (JsonProcessingException ignored) {
                rawPayload = command.toString();
            }
        } else {
            DeserializationException deserEx = findDeserializationException(exception);
            if (deserEx != null && deserEx.getData() != null) {
                rawPayload = new String(deserEx.getData(), StandardCharsets.UTF_8);
            } else if (record.value() != null) {
                rawPayload = record.value().toString();
            }
        }

        Throwable rootCause = exception;
        while (rootCause.getCause() != null) {
            rootCause = rootCause.getCause();
        }
        String errorMessage = rootCause.getMessage() != null
                ? rootCause.getMessage()
                : rootCause.getClass().getSimpleName();

        return StockMovementDeadLetterPayload.builder()
                .originalTopic(record.topic())
                .operationId(operationId)
                .errorMessage(errorMessage)
                .rawPayload(rawPayload)
                .failedAt(Instant.now())
                .build();
    }

    private DeserializationException findDeserializationException(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof DeserializationException deserEx) {
                return deserEx;
            }
            current = current.getCause();
        }
        return null;
    }

    private String extractRawDataFromHeaderOrValue(Object value) {
        return value == null ? null : value.toString();
    }
}
