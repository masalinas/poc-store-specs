# Proposal

## Why

The `stock-inventory-api` HTTP (OpenAPI 3.0.3) and Kafka (AsyncAPI 2.6.0) contracts are already defined in `store-specs/contracts/stock/`, and `store-product` is implemented, but the `store-stock` microservice repository is currently empty. Implementing `store-stock` now delivers asynchronous inventory management, operation tracking, and product-enriched stock queries so `store-portal` can manage stock end-to-end.

## What Changes

- Bootstrap the `store-stock` Spring Boot 3.4.5 / Java 21 / Maven microservice targeting PostgreSQL 16 (port `5433`), Apache Kafka (`9092`), and HTTP port `8081`.
- Configure contract-first OpenAPI server code generation (`openapi-generator-maven-plugin`) reading `contracts/stock/openapi.yaml` via an overridable `-Dstock.openapi.spec` Maven property.
- Implement Flyway-managed PostgreSQL schema (`stock_lines` with `UNIQUE NULLS NOT DISTINCT (product_id, lot, expiration_date)` and `NUMERIC(18, 4)` quantities, plus `stock_operations` for asynchronous operation status tracking).
- Implement the `api` role: `POST /api/v1/stock/add` and `POST /api/v1/stock/remove` (`202 Accepted` + `Location` header, persisting `PENDING` operations and publishing `StockMovementCommand` keyed by `productId` to `stock.movements`), `GET /api/v1/stock/operations/{operationId}`, and paginated `GET /api/v1/stock` with optional `productId`/`lot`/`expirationDate` filters enriched via `RestClient` calls to `store-product`.
- Implement the `worker` role: Kafka consumer (`store-stock-workers`) applying idempotent `ADD`/`REMOVE` business rules, validating active products against `store-product`, deleting stock lines on exact removal, updating operation status (`COMPLETED` or `FAILED` with contract error codes), and routing deserialization/exhausted technical failures to `stock.movements.dlt`.
- Support independent scaling via `api` and `worker` Spring profiles, with both roles active by default (`spring.profiles.default=api,worker`) for local development and tests.
- Provide `docker-compose.yml` (PostgreSQL 16 + Kafka KRaft), RFC 9457 `ProblemDetail` error handling, and unit + Testcontainers integration tests (PostgreSQL, Kafka, and mocked `store-product`).

## Capabilities

### New Capabilities
- `store-stock-service`: Runtime, build-time OpenAPI codegen, PostgreSQL/Flyway persistence, Kafka producer/worker/DLT processing, `store-product` enrichment/validation, Spring profile separation (`api`/`worker`), and RFC 9457 error handling for the `store-stock` backend microservice.

### Modified Capabilities
<!-- None. Existing contracts in `stock-inventory-api` and `store-product-service` remain unchanged. -->

## Impact

- **Target repositories affected**:
  - `store-stock`: Full microservice implementation (Maven build, Flyway migrations, REST API, Kafka producer/consumer/DLT, `RestClient` integration, Docker Compose, unit and Testcontainers integration tests).
  - `store-product`: Not modified (consumed as-is via `GET /api/v1/products/{productId}`).
  - `store-portal`: Not modified in this change.
- **Dependencies & Infrastructure**: Requires PostgreSQL 16 (port `5433`), Apache Kafka (port `9092`, topics `stock.movements` and `stock.movements.dlt`), and network access to `store-product` (default `http://localhost:8080`).
