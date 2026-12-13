# Tasks

## 1. Stock HTTP OpenAPI Contract

- [x] 1.1 [store-specs] Create `contracts/stock/openapi.yaml` with OpenAPI 3.0.3 metadata (`info`, `servers`, `tags`) and English-only descriptions/comments, and verify the file exists and parses as valid YAML
- [x] 1.2 [store-specs] Define HTTP component schemas (`StockMovementRequest`, `StockOperationAccepted`, `StockOperationStatus`, `StockItem`, `StockPage`, `ProductSummary`, `ProblemDetail`) with constraints (`quantity > 0`, `lot` max 50 nullable, `expirationDate` ISO date nullable, error code enum `PRODUCT_NOT_FOUND | PRODUCT_INACTIVE | STOCK_NOT_FOUND | INSUFFICIENT_STOCK`) and verify all `$ref` pointers resolve cleanly
- [x] 1.3 [store-specs] Define `/api/v1/stock/add` (`POST` -> `202` + `Location`, `400`), `/api/v1/stock/remove` (`POST` -> `202` + `Location`, `400`), `/api/v1/stock/operations/{operationId}` (`GET` -> `200`, `404`), and `/api/v1/stock` (`GET` paginated with optional `productId`, `lot`, `expirationDate`, `page`, `size` -> `200`, `400`) matching `specs/stock-inventory-api/spec.md`

## 2. Stock Kafka AsyncAPI Contract

- [x] 2.1 [store-specs] Create `contracts/stock/asyncapi.yaml` with AsyncAPI 2.6.0 metadata, Kafka broker server definition, `stock.movements` channel (keyed by `productId` with `StockMovementCommand` payload for `ADD` / `REMOVE` and documented worker semantics), and `stock.movements.dlt` dead-letter channel, and verify the file parses as valid YAML with all `$ref` pointers resolved

## 3. Contract Validation

- [x] 3.1 [store-specs] Validate both `contracts/stock/openapi.yaml` (OpenAPI 3.0.3) and `contracts/stock/asyncapi.yaml` (AsyncAPI 2.6.0) for YAML syntax, `$ref` integrity, required schemas/channels/status codes, and English-only text, confirming zero validation errors
