# Proposal

## Why

The Store platform needs an authoritative, contract-first definition for inventory stock management before implementing `store-stock` and integrating `store-portal`. Because stock additions and removals will be processed asynchronously through Kafka workers while queries remain synchronous and enriched with `Product` data, defining both the HTTP OpenAPI contract and the Kafka AsyncAPI contract centrally in `store-specs` prevents drift across services.

## What Changes

- Add the OpenAPI 3.0.3 contract at `contracts/stock/openapi.yaml` defining:
  - Asynchronous stock addition (`POST /api/v1/stock/add`) and removal (`POST /api/v1/stock/remove`) returning `202 Accepted` with `operationId` and `Location` header.
  - Operation status lookup (`GET /api/v1/stock/operations/{operationId}`) returning `PENDING`, `COMPLETED`, or `FAILED` with structured business error details.
  - Paginated stock listing (`GET /api/v1/stock`) with optional `productId`, `lot`, and `expirationDate` filters returning enriched items with a nested `product` object.
  - Standardized RFC 9457 `ProblemDetail` (`application/problem+json`) error responses.
- Add the AsyncAPI 2.6.0 contract at `contracts/stock/asyncapi.yaml` defining the `stock.movements` Kafka topic (partitioned by `productId`), the `StockMovementCommand` message schema (`ADD` / `REMOVE`), and the `stock.movements.dlt` dead-letter topic.
- Keep all contract descriptions, schemas, and comments in English.
- Scope this change strictly to contract definitions in `store-specs`; service implementations in `store-stock` (using Spring profiles `api` and `worker`) and UI integration in `store-portal` will follow in separate changes.

## Capabilities

### New Capabilities
- `stock-inventory-api`: Defines the HTTP REST (OpenAPI 3.0.3) and Kafka messaging (AsyncAPI 2.6.0) contracts for asynchronous stock additions/removals, operation status tracking, exact `(productId, lot, expirationDate)` matching rules, zero-row deletion on exact removal, and paginated product-enriched stock queries.

### Modified Capabilities

## Impact

- **Affected target repositories**:
  - `store-stock`: Downstream implementer of both `contracts/stock/openapi.yaml` and `contracts/stock/asyncapi.yaml` (Spring Boot + PostgreSQL + Spring Kafka, scalable via `api` and `worker` Spring profiles). No code changes in this contract-only change.
  - `store-product`: Downstream read dependency for `store-stock` to validate product existence/active status and enrich `GET /api/v1/stock` responses. No changes required to `contracts/product/openapi.yaml`.
  - `store-portal`: Downstream consumer of `contracts/stock/openapi.yaml` (`POST /add`, `POST /remove`, `GET /operations/{operationId}`, `GET /stock`). No code changes in this contract-only change.
- **Central store (`store-specs`)**: Adds `contracts/stock/openapi.yaml` and `contracts/stock/asyncapi.yaml`.
