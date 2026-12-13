# Tasks

## 1. Project Scaffolding, OpenAPI Codegen & Local Infrastructure

- [x] 1.1 [store-stock] Create Maven project (`pom.xml`), `.gitignore`, `StoreStockApplication`, `application.yml` (port `8081`, PostgreSQL `5433`, Kafka `9092`, `spring.profiles.default: api,worker`, `store.product.base-url`), `application-worker.yml` (`web-application-type: none`), and `src/test/resources/docker-java.properties` (`api.version=1.44`); configure `openapi-generator-maven-plugin` reading `${stock.openapi.spec}` defaulting to `${project.basedir}/../store-specs/contracts/stock/openapi.yaml` and verify `mvn generate-sources` generates `StockApi`, `OperationsApi`, and all DTOs cleanly.
- [x] 1.2 [store-stock] Add `docker-compose.yml` defining PostgreSQL 16 (`5433:5432`, DB `store_stock`) and Apache Kafka KRaft (`9092:9092`) with healthchecks and verify `docker compose config` validates cleanly.

## 2. Persistence Layer & Flyway Schema

- [x] 2.1 [store-stock] Create Flyway migration `src/main/resources/db/migration/V1__create_stock_tables.sql` defining `stock_lines` (`NUMERIC(18, 4)`, `CHECK (quantity > 0)`, `UNIQUE NULLS NOT DISTINCT (product_id, lot, expiration_date)`, index on `product_id`) and `stock_operations` (`UUID` PK, status/type checks, error fields, timestamps), plus JPA entities (`StockLineEntity`, `StockOperationEntity` with Lombok without `@Data`) and repositories (`StockLineRepository` with `JpaSpecificationExecutor` and exact-tuple lookup query, `StockOperationRepository`); verify schema validation and `UNIQUE NULLS NOT DISTINCT` behavior with a repository/Testcontainers PostgreSQL test.

## 3. Product Client & Mapper Layer

- [x] 3.1 [store-stock] Implement `ProductClient` (`com.store.stock.client`) using Spring `RestClient` calling `GET /api/v1/products/{productId}`, mapping `404` to `Optional.empty()` and `5xx`/I/O errors to `ProductServiceUnavailableException`, plus `StockMapper` (`com.store.stock.mapper`) converting between `BigDecimal` entities and OpenAPI DTOs (`StockOperationAccepted`, `StockOperationStatus`, `StockItem`, `StockPage`, `ProductSummary`); verify with unit tests covering `200`, `404`, `5xx`, and `BigDecimal`/`Double` mapping.

## 4. Kafka Messaging, Worker Processing & DLT

- [x] 4.1 [store-stock] Implement AsyncAPI messaging models (`StockMovementCommandPayload`, `StockMovementDeadLetterPayload`), `KafkaConfig` (topics `stock.movements` and `stock.movements.dlt`, `ErrorHandlingDeserializer` + `JsonDeserializer`, `DefaultErrorHandler` with retry backoff and DLT recoverer routing deserialization and exhausted technical failures to `stock.movements.dlt`), `StockMovementProducer` (`@Profile("api")`, keyed by stringified `productId`), and `StockMovementConsumer` (`@Profile("worker")`, group `store-stock-workers`); verify serialization/keying and DLT recoverer wiring with unit tests.
- [x] 4.2 [store-stock] Implement `StockMovementProcessor` (`@Transactional`) enforcing idempotency (skip if operation is no longer `PENDING`), `ADD` product active validation (`PRODUCT_NOT_FOUND`, `PRODUCT_INACTIVE`) and exact-tuple insert/increment, and `REMOVE` decrement, exact-match row deletion (`stockId = null`), `STOCK_NOT_FOUND`, and `INSUFFICIENT_STOCK`; verify all branches, `BigDecimal` exact equality, and redelivery idempotency with JUnit 5 + Mockito unit tests.

## 5. REST API, Query Enrichment & Error Handling

- [x] 5.1 [store-stock] Implement `StockCommandService` (persist `PENDING` operation and publish to Kafka), `StockQueryService` (paginated `Specification` filtering on `productId`/`lot`/`expirationDate` + per-page deduplicated `ProductClient` enrichment + operation status lookup), `StockController`, `OperationsController` (`@Profile("api")`), and `GlobalExceptionHandler` returning RFC 9457 `ProblemDetail` (`application/problem+json`) for `400`, `404`, and `503`; verify controller validation, `202` + `Location` header, deduplication, and `ProblemDetail` responses with unit/WebMvc tests.

## 6. End-to-End Integration Verification

- [x] 6.1 [store-stock] Implement `@SpringBootTest` + `MockMvc` integration tests using Testcontainers PostgreSQL 16, Testcontainers Kafka, and WireMock for `store-product` covering: `ADD` create/increment (including `lot = null`, `expirationDate = null`), `REMOVE` decrement/exact-delete, all 4 business `FAILED` error codes (`PRODUCT_NOT_FOUND`, `PRODUCT_INACTIVE`, `STOCK_NOT_FOUND`, `INSUFFICIENT_STOCK`), `GET /api/v1/stock` filtering + enrichment, poison-message DLT routing to `stock.movements.dlt`, `400`/`404`/`503` `ProblemDetail` responses, and `worker`-only profile startup; verify `mvn test` passes completely.
