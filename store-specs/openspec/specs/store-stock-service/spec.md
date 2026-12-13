# store-stock-service Specification

## Purpose

Defines the runtime, build-time codegen, persistence, Kafka messaging, product enrichment, profile separation, and error-handling behavior of the `store-stock` backend microservice implementing the `stock-inventory-api` OpenAPI and AsyncAPI contracts.

## Requirements

### Requirement: Contract-first OpenAPI code generation build
The `store-stock` Maven build SHALL generate server API interfaces and DTOs from `contracts/stock/openapi.yaml` using a configurable spec path property defaulting to `${project.basedir}/../store-specs/contracts/stock/openapi.yaml`.

#### Scenario: Maven build generates API interfaces from sibling store-specs
- **WHEN** `mvn generate-sources` runs with `store-specs` checked out alongside `store-stock`
- **THEN** the build generates Jakarta-compatible controller interfaces (`StockApi`, `OperationsApi`) and DTOs (`StockMovementRequest`, `StockOperationAccepted`, `StockOperationStatus`, `StockPage`, `StockItem`, `ProductSummary`, `ProblemDetail`) without errors

#### Scenario: Spec path overridden via Maven property
- **WHEN** `mvn generate-sources -Dstock.openapi.spec=/custom/path/openapi.yaml` is executed
- **THEN** code generation reads the contract from the overridden path

### Requirement: PostgreSQL schema and Flyway migrations
The `store-stock` service SHALL manage its PostgreSQL schema via Flyway migrations, creating `stock_lines` (with `UNIQUE NULLS NOT DISTINCT (product_id, lot, expiration_date)` and `NUMERIC(18, 4)` positive quantity) and `stock_operations` for asynchronous operation tracking.

#### Scenario: Flyway initializes stock schema on startup
- **WHEN** `store-stock` starts against an empty PostgreSQL 16 database
- **THEN** Flyway executes `V1__create_stock_tables.sql` and creates `stock_lines` and `stock_operations` with primary keys, positive quantity check constraints, and `UNIQUE NULLS NOT DISTINCT` on `(product_id, lot, expiration_date)`

#### Scenario: Exact tuple uniqueness treats nulls as equal
- **WHEN** two inserts target the same `product_id` with both `lot` and `expiration_date` set to `NULL`
- **THEN** PostgreSQL enforces uniqueness on `(product_id, lot, expiration_date)` and rejects the duplicate row

### Requirement: Asynchronous stock movement ingestion
The `store-stock` API SHALL accept valid `POST /api/v1/stock/add` and `POST /api/v1/stock/remove` requests by persisting a `PENDING` operation, publishing a `StockMovementCommand` keyed by stringified `productId` to `stock.movements`, and returning `202 Accepted` with `StockOperationAccepted` and a `Location` header.

#### Scenario: Valid ADD request is accepted and queued
- **WHEN** a client submits a valid `POST /api/v1/stock/add` request with `quantity > 0`
- **THEN** the service persists a `PENDING` record in `stock_operations`, publishes an `ADD` command keyed by `productId` to `stock.movements`, and responds with `202 Accepted`, `Location: /api/v1/stock/operations/{operationId}`, and `status: "ACCEPTED"`

#### Scenario: Valid REMOVE request is accepted and queued
- **WHEN** a client submits a valid `POST /api/v1/stock/remove` request with `quantity > 0`
- **THEN** the service persists a `PENDING` record in `stock_operations`, publishes a `REMOVE` command keyed by `productId` to `stock.movements`, and responds with `202 Accepted`, `Location: /api/v1/stock/operations/{operationId}`, and `status: "ACCEPTED"`

#### Scenario: Invalid movement payload is rejected synchronously
- **WHEN** a client submits `POST /api/v1/stock/add` or `POST /api/v1/stock/remove` with `quantity <= 0` or missing `productId`
- **THEN** the service returns `400 Bad Request` with `Content-Type: application/problem+json` and an RFC 9457 `ProblemDetail` body without publishing to Kafka

### Requirement: Idempotent worker processing of stock movements
The `store-stock` Kafka worker SHALL consume `stock.movements` under consumer group `store-stock-workers`, apply `ADD` and `REMOVE` business rules transactionally using exact decimal arithmetic, ignore already-processed operations, and update `stock_operations` to `COMPLETED` or `FAILED`.

#### Scenario: Worker processes ADD for an active product
- **WHEN** the worker consumes an `ADD` command for an active product confirmed by `store-product`
- **THEN** the worker inserts a new `stock_lines` row or increments the existing matching `(productId, lot, expirationDate)` row's quantity and marks the operation `COMPLETED` with the affected `stockId`

#### Scenario: Worker fails ADD when product is missing or inactive
- **WHEN** the worker consumes an `ADD` command and `store-product` returns `404` or `active: false`
- **THEN** the worker leaves `stock_lines` unchanged and marks the operation `FAILED` with `errorCode` set to `PRODUCT_NOT_FOUND` or `PRODUCT_INACTIVE`

#### Scenario: Worker processes REMOVE matching exact available quantity
- **WHEN** the worker consumes a `REMOVE` command whose `quantity` equals the matching stock line's available quantity
- **THEN** the worker deletes the `stock_lines` row (never leaving zero) and marks the operation `COMPLETED` with `stockId: null`

#### Scenario: Worker processes REMOVE exceeding available quantity or missing stock
- **WHEN** the worker consumes a `REMOVE` command for a non-existent stock line or with `quantity` greater than available stock
- **THEN** the worker leaves `stock_lines` unchanged and marks the operation `FAILED` with `STOCK_NOT_FOUND` or `INSUFFICIENT_STOCK`

#### Scenario: Duplicate Kafka delivery does not reapply mutation
- **WHEN** the worker receives a redelivered `StockMovementCommand` whose `operationId` is already `COMPLETED` or `FAILED`
- **THEN** the worker skips the stock mutation and commits the offset without altering `stock_lines` or `stock_operations`

### Requirement: Dead-letter routing for technical Kafka failures
The `store-stock` worker SHALL route unprocessable records (deserialization errors or technical failures exhausting configured retries) to `stock.movements.dlt` using the `StockMovementDeadLetter` payload without routing business errors to the DLT.

#### Scenario: Malformed JSON record routed to dead-letter topic
- **WHEN** a record with invalid JSON is published to `stock.movements`
- **THEN** the worker routes a `StockMovementDeadLetter` message to `stock.movements.dlt` and does not block subsequent records

#### Scenario: Business validation failure is not sent to DLT
- **WHEN** a `REMOVE` command fails with `INSUFFICIENT_STOCK`
- **THEN** the operation is marked `FAILED` in PostgreSQL and no record is published to `stock.movements.dlt`

### Requirement: Operation status and product-enriched stock queries
The `store-stock` API SHALL serve `GET /api/v1/stock/operations/{operationId}` and paginated `GET /api/v1/stock` with optional `productId`, `lot`, and `expirationDate` filters, enriching each stock item with `ProductSummary` fetched from `store-product` while deduplicating product lookups per page.

#### Scenario: Poll existing operation status
- **WHEN** a client requests `GET /api/v1/stock/operations/{operationId}` for a known operation
- **THEN** the service returns `200 OK` with `StockOperationStatus` reflecting `PENDING`, `COMPLETED`, or `FAILED` and any `errorCode`/`errorDetail`

#### Scenario: Poll unknown operation identifier
- **WHEN** a client requests `GET /api/v1/stock/operations/{operationId}` for a non-existent UUID
- **THEN** the service returns `404 Not Found` with `Content-Type: application/problem+json` `ProblemDetail`

#### Scenario: List stock lines enriched with product details
- **WHEN** a client requests `GET /api/v1/stock?productId=1&page=0&size=20` with matching stock lines in PostgreSQL
- **THEN** the service returns `200 OK` with a `StockPage` containing matching items enriched with `ProductSummary` from `store-product` and accurate pagination metadata

#### Scenario: Upstream store-product unavailable during stock listing
- **WHEN** a client requests `GET /api/v1/stock` and `store-product` fails with a connection error or `5xx`
- **THEN** the service returns `503 Service Unavailable` with `Content-Type: application/problem+json` `ProblemDetail`

### Requirement: Spring profiles for API and worker separation
The `store-stock` service SHALL support `api` and `worker` Spring profiles so HTTP ingestion/query and Kafka consumption can scale independently, with both profiles active by default when no active profile is specified.

#### Scenario: Default startup activates both API and worker roles
- **WHEN** `store-stock` starts with no explicit `spring.profiles.active`
- **THEN** both HTTP endpoints on port `8081` and the `stock.movements` Kafka listener are active

#### Scenario: Worker-only profile runs without HTTP server
- **WHEN** `store-stock` starts with `spring.profiles.active=worker`
- **THEN** the Kafka consumer runs without registering REST controllers or starting the web server

### Requirement: English-only codebase and automated verification
All source files, SQL migrations, configuration comments, and tests in `store-stock` SHALL be written in English, and the Maven test suite SHALL verify API endpoints, worker business rules, DLT routing, and RFC 9457 error responses against PostgreSQL and Kafka.

#### Scenario: Full test suite passes
- **WHEN** `mvn test` runs in `store-stock`
- **THEN** unit tests and Testcontainers integration tests pass covering `200`, `202`, `400`, `404`, `503`, worker `ADD`/`REMOVE` outcomes, idempotency, and DLT routing

### Requirement: Operational health endpoints via Spring Boot Actuator
The `store-stock` service SHALL expose Spring Boot Actuator `health` (including liveness and readiness probes with health details) and `info` web endpoints over HTTP in web-enabled profiles (`api` and default `api,worker`) while preserving non-web startup for `worker`-only deployments and existing RFC 9457 error handling.

#### Scenario: Health endpoint reports UP with database component
- **WHEN** a client requests `GET /actuator/health` against a running `store-stock` instance in default or `api` profile connected to PostgreSQL
- **THEN** the service returns `200 OK` with `status: "UP"` and `components.db.status: "UP"`

#### Scenario: Liveness and readiness probes report UP
- **WHEN** a client requests `GET /actuator/health/liveness` and `GET /actuator/health/readiness`
- **THEN** both endpoints return `200 OK` with `status: "UP"`

#### Scenario: Existing stock error handling remains RFC 9457 compliant
- **WHEN** a client requests `GET /api/v1/stock/operations/{operationId}` for an unknown UUID after enabling Actuator and MapStruct
- **THEN** the service still returns `404 Not Found` with `Content-Type: application/problem+json` and a populated `ProblemDetail` body

### Requirement: Contract-first AsyncAPI UI and specification endpoints
The `store-stock` service SHALL package the authoritative `contracts/stock/asyncapi.yaml` specification at build time using an overridable Maven property (`-Dstock.asyncapi.spec`, defaulting to `${project.basedir}/../store-specs/contracts/stock/asyncapi.yaml`) and expose both `GET /asyncapi/asyncapi.yaml` and `GET /asyncapi-ui.html` over HTTP in web-enabled profiles (`api` and default `api,worker`), while preserving `worker`-only non-web startup and existing RFC 9457 error handling.

#### Scenario: Raw AsyncAPI contract is served over HTTP
- **WHEN** a client requests `GET /asyncapi/asyncapi.yaml` against a running `store-stock` instance in default or `api` profile
- **THEN** the service returns `200 OK` containing the `asyncapi: 2.6.0` contract defining the `stock.movements` and `stock.movements.dlt` channels

#### Scenario: AsyncAPI UI HTML page is served over HTTP
- **WHEN** a client requests `GET /asyncapi-ui.html` against a running `store-stock` instance in default or `api` profile
- **THEN** the service returns `200 OK` with HTML referencing `/asyncapi/asyncapi.yaml` and the AsyncAPI web component renderer

#### Scenario: Existing RFC 9457 error handling remains unchanged
- **WHEN** a client requests `GET /api/v1/stock/operations/{operationId}` for a non-existent UUID after enabling the AsyncAPI UI static resources
- **THEN** the service still returns `404 Not Found` with `Content-Type: application/problem+json` and a populated `ProblemDetail` body
