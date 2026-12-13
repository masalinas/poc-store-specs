# Design

## Context

`store-specs` already hosts the `Product` contract at `contracts/product/openapi.yaml`. This change adds the `Stock` domain contracts under `contracts/stock/` (see `proposal.md` for motivation). Unlike `store-product`'s synchronous CRUD, `store-stock` processes stock additions and removals asynchronously via Kafka workers while serving synchronous, product-enriched queries over HTTP. Both the REST API and Kafka workers will live in the single `store-stock` repository and scale independently using Spring profiles (`api` and `worker`).

## Goals / Non-Goals

**Goals:**
- Provide a complete OpenAPI 3.0.3 HTTP contract at `contracts/stock/openapi.yaml` for async stock commands (`202 Accepted`), operation status polling, and paginated product-enriched stock queries.
- Provide a complete AsyncAPI 2.6.0 Kafka contract at `contracts/stock/asyncapi.yaml` for `stock.movements` (partitioned by `productId`) and `stock.movements.dlt`.
- Keep all descriptions, schemas, error codes, and comments in English.

**Non-Goals:**
- Implementing Spring Boot controllers, Kafka listeners, JPA entities, or PostgreSQL migrations in `store-stock`.
- Implementing UI screens or polling logic in `store-portal`.
- Introducing WebSocket or Server-Sent Events push notifications for operation completion (polling `GET /api/v1/stock/operations/{operationId}` is sufficient for v1).

## Decisions

### 1. Asynchronous command API with operation tracking (`202 Accepted`)
- **Choice**: `POST /api/v1/stock/add` and `POST /api/v1/stock/remove` validate input synchronously (`400`), persist/emit an operation with a UUID `operationId`, publish to Kafka, and return `202 Accepted` with `Location: /api/v1/stock/operations/{operationId}`. Clients poll `GET /api/v1/stock/operations/{operationId}` to inspect `PENDING` | `COMPLETED` | `FAILED` and structured business errors (`PRODUCT_NOT_FOUND`, `PRODUCT_INACTIVE`, `STOCK_NOT_FOUND`, `INSUFFICIENT_STOCK`).
- **Rationale**: Business rules (such as insufficient stock or missing lot/expiration line) can only be evaluated atomically by the Kafka worker processing the product's partition. Explicit operation tracking gives `store-portal` reliable user-facing feedback without blocking HTTP threads.
- **Alternative considered**: Fire-and-forget `202 Accepted` with DLT-only error handling; rejected because `store-portal` needs to inform users when a removal fails due to insufficient or missing stock.

### 2. Kafka partitioning by `productId` and AsyncAPI 2.6.0
- **Choice**: Publish `StockMovementCommand` messages to `stock.movements` with Kafka message key = `productId` (stringified `int64`), and route unprocessable/poison messages to `stock.movements.dlt`. Author the contract in AsyncAPI 2.6.0 at `contracts/stock/asyncapi.yaml`.
- **Rationale**: Keying by `productId` guarantees strict per-product ordering across `ADD` and `REMOVE` commands within a partition, eliminating race conditions between concurrent workers. AsyncAPI 2.6.0 offers the widest tooling compatibility for Spring Kafka / Java ecosystems.
- **Alternative considered**: Separate topics for adds and removes; rejected because splitting topics breaks ordering between an `ADD` and a subsequent `REMOVE` for the same product.

### 3. Single `store-stock` repository with `api` and `worker` Spring profiles
- **Choice**: Keep the REST API producer/query layer and the Kafka consumer workers in `store-stock`, designed for independent scaling via Spring profiles (`api`, `worker`).
- **Rationale**: Both layers own the same PostgreSQL tables (`stock` and `stock_operations`), JPA entities, and Flyway/Liquibase schema migrations. Keeping them in one repository avoids cross-repo entity duplication while preserving independent horizontal scaling.
- **Alternative considered**: Separate `store-stock-worker` repository; rejected to avoid two repositories writing/reading a shared database schema.

### 4. Exact composite matching key `(productId, lot, expirationDate)`
- **Choice**: Uniquely identify each stock line by `(productId, lot, expirationDate)` where `null == null` (mappable in PostgreSQL 15+ to `UNIQUE NULLS NOT DISTINCT (product_id, lot, expiration_date)`).
- **Rationale**: Eliminates ambiguity when a product has multiple lots/expiration dates or un-lotted stock (`lot = null, expirationDate = null`).

### 5. Nested `product` object in `GET /api/v1/stock`
- **Choice**: Each `StockItem` in `StockPage` embeds a nested `product` object matching `Product` from `contracts/product/openapi.yaml` alongside stock-level `stockId`, `quantity`, `lot`, and `expirationDate`.
- **Rationale**: Keeps catalog attributes (`Product`) cleanly separated from inventory batch attributes (`lot`, `expirationDate`, `quantity`) and lets `store-portal` reuse a single `Product` type.

## Risks / Trade-offs

- **[Eventual consistency between `202 Accepted` and `GET /api/v1/stock`]** -> Immediately after `POST /add` or `/remove` returns `202`, `GET /api/v1/stock` may still show the previous quantity until the worker commits. Mitigation: `store-portal` can poll `GET /api/v1/stock/operations/{operationId}` until `COMPLETED` before refreshing the table.
- **[Floating-point precision for `quantity`]** -> JSON `number` (`double`) can introduce binary rounding artifacts on exact-zero comparisons (`quantity == available`). Mitigation: Downstream `store-stock` should persist `quantity` as PostgreSQL `NUMERIC`/`DECIMAL` (`BigDecimal` in Java) so exact-match deletion (`quantity.compareTo(available) == 0`) is deterministic.
- **[`store-product` availability during enrichment/validation]** -> `store-stock` depends on `store-product` to validate products on `ADD` and enrich `GET /api/v1/stock`. Mitigation: Downstream implementation can handle timeouts cleanly (retry/DLT on workers, clear `503` handling on queries) in the `store-stock` implementation change.
