# Design

## Context

See `proposal.md` for motivation and scope. `store-stock` is a greenfield Spring Boot 3.4.5 / Java 21 / Maven microservice that implements the OpenAPI 3.0.3 (`contracts/stock/openapi.yaml`) and AsyncAPI 2.6.0 (`contracts/stock/asyncapi.yaml`) contracts while mirroring the build, layering, Lombok, Flyway, and RFC 9457 `ProblemDetail` conventions established in `store-product`. It communicates synchronously over HTTP with `store-product` (port `8080`, untouched by this change), persists state in PostgreSQL 16 (port `5433`), and decouples stock mutations via Apache Kafka (port `9092`).

## Goals / Non-Goals

**Goals:**
- Implement all `stock-inventory-api` HTTP endpoints (`GET /api/v1/stock`, `POST /api/v1/stock/add`, `POST /api/v1/stock/remove`, `GET /api/v1/stock/operations/{operationId}`) via contract-first generated interfaces.
- Guarantee per-product ordering via Kafka partitioning on stringified `productId` and atomic exact-tuple `(product_id, lot, expiration_date)` uniqueness including `NULL` values.
- Support independent horizontal scaling via `api` and `worker` Spring profiles while keeping a zero-config local/test experience (`spring.profiles.default: api,worker`).
- Provide deterministic end-to-end verification using JUnit 5, Mockito, Testcontainers (PostgreSQL 16 + Kafka), and WireMock for `store-product`.

**Non-Goals:**
- Modifying `store-product` (e.g., adding batch product lookup endpoints) or `store-portal`.
- Implementing a Transactional Outbox pattern or CDC relay (direct Kafka publishing after persisting `PENDING` is chosen for simplicity in this PoC).
- Maintaining a local replicated cache/projection of `store-product` catalog data.

## Decisions

### 1. Flyway Schema & Exact-Tuple Concurrency (`V1__create_stock_tables.sql`)
- **`stock_lines` table**:
  - `stock_id BIGSERIAL PRIMARY KEY`
  - `product_id BIGINT NOT NULL`
  - `quantity NUMERIC(18, 4) NOT NULL CHECK (quantity > 0)`
  - `lot VARCHAR(50) NULL`
  - `expiration_date DATE NULL`
  - `CONSTRAINT uq_stock_lines_tuple UNIQUE NULLS NOT DISTINCT (product_id, lot, expiration_date)`
  - `CREATE INDEX idx_stock_lines_product_id ON stock_lines (product_id)`
- **`stock_operations` table**:
  - `operation_id UUID PRIMARY KEY`
  - `operation_type VARCHAR(10) NOT NULL CHECK (operation_type IN ('ADD', 'REMOVE'))`
  - `status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED'))`
  - `product_id BIGINT NOT NULL`
  - `quantity NUMERIC(18, 4) NOT NULL CHECK (quantity > 0)`
  - `lot VARCHAR(50) NULL`
  - `expiration_date DATE NULL`
  - `stock_id BIGINT NULL` (no FK to `stock_lines` because exact `REMOVE` deletes the row and sets `stock_id = NULL`)
  - `error_code VARCHAR(32) NULL`
  - `error_detail VARCHAR(500) NULL`
  - `created_at TIMESTAMPTZ NOT NULL`
  - `updated_at TIMESTAMPTZ NOT NULL`
- **Rationale**: PostgreSQL 16 natively supports `UNIQUE NULLS NOT DISTINCT`, eliminating the need for sentinel values or functional expression indexes to treat `(product_id, NULL, NULL)` as a single logical key. Combined with Kafka partitioning by `productId`, all mutations for a given product execute sequentially within a single partition, and the unique constraint acts as a final database-level safety net.
- **Alternative considered**: `COALESCE(lot, '')` functional unique index. Rejected because it conflates empty strings with `NULL` and complicates JPA queries.

### 2. Numeric Precision (`NUMERIC(18, 4)` + `BigDecimal`)
- **Decision**: Persist quantities as `NUMERIC(18, 4)` in PostgreSQL and model them as `BigDecimal` in JPA entities and domain services; convert to/from `Double` only at the OpenAPI DTO boundary (`StockMapper`). Use `BigDecimal.compareTo(...) == 0` to detect exact-match deletion in `REMOVE`.
- **Rationale**: Avoids IEEE-754 floating-point drift (e.g., `0.3 - 0.1 - 0.2 != 0.0`) that would prevent exact-match `REMOVE` operations from deleting the row.
- **Alternative considered**: `DOUBLE PRECISION` + `Double` with epsilon tolerance. Rejected as error-prone for inventory arithmetic.

### 3. `store-product` Integration via `RestClient` with Page-Level Deduplication
- **Decision**: Create `com.store.stock.client.ProductClient` backed by Spring's `RestClient` targeting `${store.product.base-url:http://localhost:8080}/api/v1/products/{productId}`.
  - In **worker `ADD`**: fetch the product; `404` maps to business failure `PRODUCT_NOT_FOUND`, `active == false` maps to `PRODUCT_INACTIVE`, while `5xx`/timeouts throw a transient technical exception (triggering Kafka retry/DLT).
  - In **API `GET /api/v1/stock`**: query the page of `stock_lines` first using JPA `Specification` (optional `productId`, `lot`, `expirationDate` predicates) + `Pageable`, extract distinct `productId` values on that page, fetch each unique product once, and assemble `StockItem` with nested `ProductSummary`. If `store-product` is unreachable or returns `5xx`, throw `UpstreamServiceException` mapped to `503 Service Unavailable` (`ProblemDetail`).
- **Rationale**: Keeps `store-product` completely unchanged while avoiding redundant calls when multiple lots of the same product appear on the same page.
- **Alternative considered**: Adding `GET /api/v1/products?ids=...` to `store-product` or maintaining a local product projection. Rejected to keep scope confined to `store-stock`.

### 4. Kafka Publishing, Idempotent Worker Processing & DLT Strategy
- **Decision**:
  - **Producer (`api` profile)**: Persist `stock_operations` with `status = PENDING` and publish `StockMovementCommand` JSON to `stock.movements` with key `String.valueOf(productId)`.
  - **Consumer (`worker` profile)**: Single `@Transactional` method per record in group `store-stock-workers`. First loads `stock_operations` by `operationId`; if `status != PENDING`, returns immediately (idempotency guard against Kafka at-least-once redelivery). Applies `ADD`/`REMOVE` rules and persists `COMPLETED` or `FAILED` in the same DB transaction as the `stock_lines` mutation.
  - **Error handling & DLT**: Configure `ErrorHandlingDeserializer` wrapping `JsonDeserializer` for deserialization failures, plus `DefaultErrorHandler` with a `DeadLetterPublishingRecoverer` targeting `stock.movements.dlt` and `FixedBackOff(1000L, 3L)` for transient technical exceptions (e.g., `store-product` 5xx/timeout, DB connectivity). Deserialization errors are marked non-retryable and routed immediately to `stock.movements.dlt` wrapped as `StockMovementDeadLetterPayload`. Business failures (`PRODUCT_NOT_FOUND`, `PRODUCT_INACTIVE`, `STOCK_NOT_FOUND`, `INSUFFICIENT_STOCK`) are handled inside the transaction, never thrown to Kafka, and never sent to the DLT.
- **Alternative considered**: Transactional Outbox table + poller. Rejected as unnecessary operational complexity for this PoC.

### 5. Spring Profile Separation (`api` and `worker`) & Package Structure
- **Decision**: Configure `spring.profiles.default: api,worker` in `application.yml`.
  - Annotate REST controllers, `GlobalExceptionHandler`, `StockQueryService`, `StockCommandService`, and `StockMovementProducer` with `@Profile("api")`.
  - Annotate `StockMovementConsumer` and `KafkaConsumerConfig` with `@Profile("worker")`, and provide `application-worker.yml` with `spring.main.web-application-type: none` so worker-only pods do not start Tomcat.
  - Package layout under `com.store.stock`: `api`, `service`, `messaging`, `client`, `persistence`, `mapper`.
- **Rationale**: Allows running a single JAR locally and in integration tests with zero extra flags while enabling independent API and worker deployments in production.

### 6. RFC 9457 `ProblemDetail` Error Mapping
- `@RestControllerAdvice` (`GlobalExceptionHandler`) returns `application/problem+json` `ProblemDetail` for:
  - `400 Bad Request`: `MethodArgumentNotValidException`, `ConstraintViolationException`, `MethodArgumentTypeMismatchException`, `HttpMessageNotReadableException`, `IllegalArgumentException`.
  - `404 Not Found`: `OperationNotFoundException` (`GET /api/v1/stock/operations/{operationId}`).
  - `503 Service Unavailable`: `ProductServiceUnavailableException` when `store-product` cannot be reached during `GET /api/v1/stock`.

### 7. Local Infrastructure & Testcontainers Verification Strategy
- `store-stock/docker-compose.yml`: PostgreSQL 16 (`5433:5432`, DB/user/pass `store_stock`) + Apache Kafka KRaft (`apache/kafka:3.9.0`, `9092:9092`, auto-creating or initializing `stock.movements` and `stock.movements.dlt`).
- **Unit tests** (JUnit 5 + Mockito): `StockMovementProcessor` (`ADD` create/increment/not-found/inactive, `REMOVE` decrement/exact-delete/not-found/insufficient, `BigDecimal` precision, idempotency guard), `StockQueryService` (deduplication), `StockMapper`.
- **Integration tests** (`@SpringBootTest` + `MockMvc` + Testcontainers `PostgreSQLContainer("postgres:16-alpine")` + Testcontainers `KafkaContainer("apache/kafka:3.9.0")` + WireMock for `store-product`, plus `src/test/resources/docker-java.properties` with `api.version=1.44`):
  - End-to-end `POST /api/v1/stock/add` -> `202` + `Location` -> worker consumes -> `GET /api/v1/stock/operations/{id}` (`COMPLETED`) -> `GET /api/v1/stock` enriched with `ProductSummary`.
  - Exact-tuple matching with `lot = null` and `expirationDate = null`.
  - End-to-end `REMOVE` decrement, exact-match row deletion (`stockId: null`), `STOCK_NOT_FOUND`, `INSUFFICIENT_STOCK`.
  - `ADD` with `PRODUCT_NOT_FOUND` and `PRODUCT_INACTIVE`.
  - Poison/malformed Kafka record routed to `stock.movements.dlt`.
  - Synchronous `400`, `404`, and `503` RFC 9457 `ProblemDetail` responses.

## Risks / Trade-offs

- **[Dual-write gap between PostgreSQL `PENDING` insert and Kafka publish]** -> If Kafka is unavailable immediately after committing `stock_operations`, the operation remains `PENDING` and the HTTP call fails. Mitigation: keep Kafka publish synchronous (`kafkaTemplate.send(...).get(...)`) before returning `202`, or if it fails, mark the operation failed / return `503` so the caller knows to retry.
- **[N+1 HTTP calls to `store-product` on `GET /api/v1/stock`]** -> Up to `size` distinct products per page (default 20, max 100) result in individual HTTP calls. Mitigation: deduplicate `productId` values per page; if latency becomes an issue later, introduce a batch endpoint in `store-product` or short-TTL caching without changing `store-stock`'s external API.
- **[`Double` <-> `BigDecimal` conversion at API boundary]** -> Extreme floating-point inputs with more than 4 fractional digits would be rounded to `NUMERIC(18, 4)`. Mitigation: `BigDecimal.valueOf(double)` avoids binary representation artifacts for normal decimal inputs, and 4 decimal places cover standard inventory units.
