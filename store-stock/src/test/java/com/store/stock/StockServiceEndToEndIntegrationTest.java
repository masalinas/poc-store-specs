package com.store.stock;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.store.stock.messaging.StockMovementDeadLetterPayload;
import com.store.stock.persistence.StockLineRepository;
import com.store.stock.persistence.StockOperationRepository;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.github.tomakehurst.wiremock.client.WireMock;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class StockServiceEndToEndIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka-native:3.8.0");

    @RegisterExtension
    static WireMockExtension wireMock = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("store.product.base-url", wireMock::baseUrl);
        registry.add("store.stock.kafka.retry-backoff-ms", () -> "100");
        registry.add("store.stock.kafka.retry-max-attempts", () -> "1");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private StockLineRepository stockLineRepository;

    @Autowired
    private StockOperationRepository stockOperationRepository;

    @BeforeEach
    void cleanState() {
        wireMock.resetAll();
        stockLineRepository.deleteAll();
        stockOperationRepository.deleteAll();
    }

    @Test
    void addCreateAndIncrementWithNullTupleAndListEnrichedAndFiltered() throws Exception {
        stubProduct(1L, "PROD-001", "Organic Milk", true);
        stubProduct(2L, "PROD-002", "Sourdough Bread", true);

        String op1 = submitMovement("/api/v1/stock/add", """
                {"productId": 1, "quantity": 10.25}
                """);
        JsonNode status1 = waitForTerminalStatus(op1);
        assertThat(status1.get("status").asText()).isEqualTo("COMPLETED");
        long stockId1 = status1.get("stockId").asLong();

        String op2 = submitMovement("/api/v1/stock/add", """
                {"productId": 1, "quantity": 4.75}
                """);
        JsonNode status2 = waitForTerminalStatus(op2);
        assertThat(status2.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(status2.get("stockId").asLong()).isEqualTo(stockId1);

        String op3 = submitMovement("/api/v1/stock/add", """
                {"productId": 2, "quantity": 8.0, "lot": "LOT-2026-01", "expirationDate": "2027-06-30"}
                """);
        JsonNode status3 = waitForTerminalStatus(op3);
        assertThat(status3.get("status").asText()).isEqualTo("COMPLETED");

        mockMvc.perform(get("/api/v1/stock"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].quantity").value(15.0))
                .andExpect(jsonPath("$.items[0].product.code").value("PROD-001"))
                .andExpect(jsonPath("$.items[1].lot").value("LOT-2026-01"))
                .andExpect(jsonPath("$.items[1].product.code").value("PROD-002"));

        mockMvc.perform(get("/api/v1/stock")
                        .param("lot", "LOT-2026-01")
                        .param("expirationDate", "2027-06-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].product.productId").value(2));
    }

    @Test
    void removeDecrementAndExactDeleteRemovesRowWithoutZero() throws Exception {
        stubProduct(3L, "PROD-003", "Olive Oil", true);

        String addOp = submitMovement("/api/v1/stock/add", """
                {"productId": 3, "quantity": 10.0, "lot": "LOT-DEL"}
                """);
        assertThat(waitForTerminalStatus(addOp).get("status").asText()).isEqualTo("COMPLETED");

        String decOp = submitMovement("/api/v1/stock/remove", """
                {"productId": 3, "quantity": 3.5, "lot": "LOT-DEL"}
                """);
        JsonNode decStatus = waitForTerminalStatus(decOp);
        assertThat(decStatus.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(decStatus.get("stockId").isNull()).isFalse();

        String exactOp = submitMovement("/api/v1/stock/remove", """
                {"productId": 3, "quantity": 6.5, "lot": "LOT-DEL"}
                """);
        JsonNode exactStatus = waitForTerminalStatus(exactOp);
        assertThat(exactStatus.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(exactStatus.get("stockId").isNull()).isTrue();

        mockMvc.perform(get("/api/v1/stock").param("productId", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void businessFailureErrorCodesArePersistedOnOperationStatus() throws Exception {
        wireMock.stubFor(WireMock.get(urlEqualTo("/api/v1/products/404"))
                .willReturn(aResponse().withStatus(404)));
        stubProduct(5L, "PROD-005", "Discontinued", false);
        stubProduct(6L, "PROD-006", "Coffee", true);

        String notFoundOp = submitMovement("/api/v1/stock/add", """
                {"productId": 404, "quantity": 1.0}
                """);
        JsonNode notFoundStatus = waitForTerminalStatus(notFoundOp);
        assertThat(notFoundStatus.get("status").asText()).isEqualTo("FAILED");
        assertThat(notFoundStatus.get("errorCode").asText()).isEqualTo("PRODUCT_NOT_FOUND");

        String inactiveOp = submitMovement("/api/v1/stock/add", """
                {"productId": 5, "quantity": 1.0}
                """);
        JsonNode inactiveStatus = waitForTerminalStatus(inactiveOp);
        assertThat(inactiveStatus.get("status").asText()).isEqualTo("FAILED");
        assertThat(inactiveStatus.get("errorCode").asText()).isEqualTo("PRODUCT_INACTIVE");

        String missingStockOp = submitMovement("/api/v1/stock/remove", """
                {"productId": 6, "quantity": 1.0}
                """);
        JsonNode missingStockStatus = waitForTerminalStatus(missingStockOp);
        assertThat(missingStockStatus.get("status").asText()).isEqualTo("FAILED");
        assertThat(missingStockStatus.get("errorCode").asText()).isEqualTo("STOCK_NOT_FOUND");

        String addOp = submitMovement("/api/v1/stock/add", """
                {"productId": 6, "quantity": 5.0}
                """);
        assertThat(waitForTerminalStatus(addOp).get("status").asText()).isEqualTo("COMPLETED");

        String insufficientOp = submitMovement("/api/v1/stock/remove", """
                {"productId": 6, "quantity": 9.0}
                """);
        JsonNode insufficientStatus = waitForTerminalStatus(insufficientOp);
        assertThat(insufficientStatus.get("status").asText()).isEqualTo("FAILED");
        assertThat(insufficientStatus.get("errorCode").asText()).isEqualTo("INSUFFICIENT_STOCK");
    }

    @Test
    void poisonJsonRecordIsRoutedToDeadLetterTopic() throws Exception {
        try (KafkaProducer<String, String> rawProducer = new KafkaProducer<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName(),
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName()
        ))) {
            rawProducer.send(new ProducerRecord<>("stock.movements", "99", "{not-valid-json")).get();
        }

        try (KafkaConsumer<String, String> dltConsumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "dlt-verifier-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName(),
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName()
        ))) {
            dltConsumer.subscribe(List.of("stock.movements.dlt"));
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                ConsumerRecords<String, String> records = dltConsumer.poll(Duration.ofMillis(500));
                assertThat(records.count()).isGreaterThanOrEqualTo(1);
                ConsumerRecord<String, String> dltRecord = records.iterator().next();
                StockMovementDeadLetterPayload payload =
                        objectMapper.readValue(dltRecord.value(), StockMovementDeadLetterPayload.class);
                assertThat(payload.getOriginalTopic()).isEqualTo("stock.movements");
                assertThat(payload.getRawPayload()).isEqualTo("{not-valid-json");
                assertThat(payload.getErrorMessage()).isNotBlank();
            });
        }
    }

    @Test
    void returnsRfc9457ProblemDetailFor400And404And503() throws Exception {
        mockMvc.perform(post("/api/v1/stock/add")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": 1, "quantity": -5}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/v1/stock/operations/{operationId}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        stubProduct(7L, "PROD-007", "Tea", true);
        String addOp = submitMovement("/api/v1/stock/add", """
                {"productId": 7, "quantity": 2.0}
                """);
        assertThat(waitForTerminalStatus(addOp).get("status").asText()).isEqualTo("COMPLETED");

        wireMock.stubFor(WireMock.get(urlEqualTo("/api/v1/products/7"))
                .willReturn(aResponse().withStatus(503)));

        mockMvc.perform(get("/api/v1/stock").param("productId", "7"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(503));
    }

    @Test
    void actuatorHealthAndProbesReportUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"));

        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void swaggerUiAndOpenApiDocsAreAccessible() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").isNotEmpty())
                .andExpect(jsonPath("$.paths['/api/v1/stock']").exists());

        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }

    @Test
    void asyncApiUiAndSpecAreAccessible() throws Exception {
        mockMvc.perform(get("/asyncapi/asyncapi.yaml"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("asyncapi: 2.6.0")))
                .andExpect(content().string(containsString("stock.movements")))
                .andExpect(content().string(containsString("stock.movements.dlt")));

        mockMvc.perform(get("/asyncapi-ui.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("asyncapi-component")))
                .andExpect(content().string(containsString("/asyncapi/asyncapi.yaml")));
    }

    private void stubProduct(Long id, String code, String description, boolean active) {
        wireMock.stubFor(WireMock.get(urlEqualTo("/api/v1/products/" + id))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "productId": %d,
                                  "code": "%s",
                                  "description": "%s",
                                  "active": %s
                                }
                                """.formatted(id, code, description, active))));
    }

    private String submitMovement(String path, String jsonBody) throws Exception {
        MvcResult result = mockMvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonBody))
                .andExpect(status().isAccepted())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("operationId").asText();
    }

    private JsonNode waitForTerminalStatus(String operationId) {
        final JsonNode[] holder = new JsonNode[1];
        await().atMost(Duration.ofSeconds(15)).pollInterval(Duration.ofMillis(200)).untilAsserted(() -> {
            MvcResult res = mockMvc.perform(get("/api/v1/stock/operations/{operationId}", operationId))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode node = objectMapper.readTree(res.getResponse().getContentAsString());
            assertThat(node.get("status").asText()).isIn("COMPLETED", "FAILED");
            holder[0] = node;
        });
        return holder[0];
    }
}
