# stock-inventory-api Specification

## Purpose

Defines the authoritative OpenAPI 3.0.3 HTTP contract and AsyncAPI 2.6.0 Kafka messaging contract for asynchronous inventory stock management in `store-stock`, operation status tracking, and product-enriched paginated stock queries consumed by `store-portal`.

## Requirements

### Requirement: Stock contract files and language
The system SHALL publish the Stock HTTP contract as OpenAPI 3.0.3 at `contracts/stock/openapi.yaml` and the Stock Kafka messaging contract as AsyncAPI 2.6.0 at `contracts/stock/asyncapi.yaml`, with all descriptions, schema names, and comments in English.

#### Scenario: Both contract files exist and are valid
- **WHEN** a developer or code generator inspects `contracts/stock/`
- **THEN** `openapi.yaml` declares OpenAPI `3.0.3` and `asyncapi.yaml` declares AsyncAPI `2.6.0`, both using English-only documentation and comments

### Requirement: Stock entity and composite matching key
The contracts SHALL model a stock line with `stockId` (`int64`, auto-increment PK, read-only), `productId` (`int64`, required), `quantity` (`double`, required, strictly `> 0`), `lot` (`string`, max 50, nullable, optional), and `expirationDate` (`date` in `YYYY-MM-DD`, nullable, optional), uniquely matched by the exact tuple `(productId, lot, expirationDate)` where `null` matches `null`.

#### Scenario: Exact tuple match with null values
- **WHEN** two stock operations target the same `productId` with both `lot` and `expirationDate` omitted or `null`
- **THEN** the contracts define them as targeting the same stock line, distinct from any line where `lot` or `expirationDate` is non-null

### Requirement: Asynchronous stock addition endpoint
The HTTP contract SHALL expose `POST /api/v1/stock/add` accepting a `StockMovementRequest` (`productId` required, `quantity > 0` required, optional `lot`, optional `expirationDate`), returning `202 Accepted` with `StockOperationAccepted` (`operationId`, `status`, `acceptedAt`) and a `Location` header pointing to `/api/v1/stock/operations/{operationId}`, or `400 Bad Request` (`ProblemDetail`) on validation failure.

#### Scenario: Valid stock addition request accepted
- **WHEN** a client submits a valid `POST /api/v1/stock/add` payload with `quantity > 0`
- **THEN** the contract specifies a `202 Accepted` response with `operationId`, `status: "ACCEPTED"`, `acceptedAt`, and `Location: /api/v1/stock/operations/{operationId}`

#### Scenario: Non-positive quantity rejected synchronously
- **WHEN** a client submits `POST /api/v1/stock/add` with `quantity <= 0` or missing `productId`
- **THEN** the contract specifies a `400 Bad Request` response with `application/problem+json` `ProblemDetail`

### Requirement: Asynchronous stock removal endpoint
The HTTP contract SHALL expose `POST /api/v1/stock/remove` accepting a `StockMovementRequest` (`productId` required, `quantity > 0` required, optional `lot`, optional `expirationDate`), returning `202 Accepted` with `StockOperationAccepted` and a `Location` header pointing to `/api/v1/stock/operations/{operationId}`, or `400 Bad Request` (`ProblemDetail`) on validation failure.

#### Scenario: Valid stock removal request accepted
- **WHEN** a client submits a valid `POST /api/v1/stock/remove` payload with `quantity > 0`
- **THEN** the contract specifies a `202 Accepted` response with `operationId`, `status: "ACCEPTED"`, `acceptedAt`, and `Location: /api/v1/stock/operations/{operationId}`

### Requirement: Operation status tracking endpoint
The HTTP contract SHALL expose `GET /api/v1/stock/operations/{operationId}` returning `200 OK` with `StockOperationStatus` (`operationId`, `operationType`, `status` in `PENDING | COMPLETED | FAILED`, `productId`, `quantity`, `lot`, `expirationDate`, nullable `stockId`, nullable `errorCode`, nullable `errorDetail`, `createdAt`, `updatedAt`), or `404 Not Found` (`ProblemDetail`) when the operation does not exist.

#### Scenario: Query completed stock operation
- **WHEN** a client requests `GET /api/v1/stock/operations/{operationId}` for a processed operation
- **THEN** the contract specifies `200 OK` with `status: "COMPLETED"` and `errorCode`/`errorDetail` set to `null`

#### Scenario: Query failed stock operation
- **WHEN** a client requests `GET /api/v1/stock/operations/{operationId}` for an operation rejected by the worker
- **THEN** the contract specifies `200 OK` with `status: "FAILED"` and `errorCode` set to one of `PRODUCT_NOT_FOUND`, `PRODUCT_INACTIVE`, `STOCK_NOT_FOUND`, or `INSUFFICIENT_STOCK` alongside a descriptive `errorDetail`

#### Scenario: Query unknown operation identifier
- **WHEN** a client requests `GET /api/v1/stock/operations/{operationId}` for an unknown `operationId`
- **THEN** the contract specifies `404 Not Found` with `application/problem+json` `ProblemDetail`

### Requirement: Paginated product-enriched stock query
The HTTP contract SHALL expose `GET /api/v1/stock` accepting optional query parameters `productId`, `lot`, `expirationDate`, `page` (integer >= 0, default `0`), and `size` (integer >= 1, default `20`), returning `200 OK` with a `StockPage` where each item contains `stockId`, `quantity`, `lot`, `expirationDate`, and a nested `product` object with all `Product` fields.

#### Scenario: List all stock lines when no filters are supplied
- **WHEN** a client requests `GET /api/v1/stock` without `productId`, `lot`, or `expirationDate`
- **THEN** the contract specifies a `200 OK` `StockPage` response using `page=0` and `size=20` with all stock lines and their nested `product` objects

#### Scenario: Filter stock lines by lot and expirationDate
- **WHEN** a client requests `GET /api/v1/stock?lot=LOT-2026-01&expirationDate=2027-06-30`
- **THEN** the contract specifies a `200 OK` `StockPage` response containing only matching stock lines with nested `product` details

### Requirement: Kafka movement topic and dead-letter channel
The AsyncAPI contract SHALL define the `stock.movements` Kafka topic keyed by `productId` carrying `StockMovementCommand` (`operationId`, `operationType: ADD | REMOVE`, `productId`, `quantity`, `lot`, `expirationDate`, `requestedAt`), and the `stock.movements.dlt` dead-letter topic for unprocessable messages.

#### Scenario: Kafka command message published with productId key
- **WHEN** the API publishes an accepted stock movement to `stock.movements`
- **THEN** the contract specifies keying the Kafka record by `productId` and conforming the payload to `StockMovementCommand`

### Requirement: Worker stock movement business rules
The AsyncAPI contract SHALL document worker processing semantics: `ADD` creates or increments the matching `(productId, lot, expirationDate)` stock line (failing on unknown or inactive product), and `REMOVE` decrements stock, deletes the row on exact match without leaving zero, or fails on missing stock or insufficient quantity.

#### Scenario: Worker processes ADD for non-existent stock line
- **WHEN** a worker consumes an `ADD` `StockMovementCommand` for an active product whose `(productId, lot, expirationDate)` line does not exist
- **THEN** the contract specifies creating a new stock line with `quantity` and marking the operation `COMPLETED`

#### Scenario: Worker processes REMOVE matching exact available quantity
- **WHEN** a worker consumes a `REMOVE` `StockMovementCommand` whose `quantity` equals the existing stock line's `quantity`
- **THEN** the contract specifies deleting the stock line rather than leaving `quantity` at zero and marking the operation `COMPLETED`

#### Scenario: Worker processes REMOVE exceeding available quantity
- **WHEN** a worker consumes a `REMOVE` `StockMovementCommand` whose `quantity` exceeds the existing stock line's `quantity`
- **THEN** the contract specifies leaving stock unchanged and marking the operation `FAILED` with `errorCode: "INSUFFICIENT_STOCK"`

#### Scenario: Worker processes REMOVE for missing stock line
- **WHEN** a worker consumes a `REMOVE` `StockMovementCommand` whose `(productId, lot, expirationDate)` line does not exist
- **THEN** the contract specifies marking the operation `FAILED` with `errorCode: "STOCK_NOT_FOUND"`

### Requirement: Standardized HTTP error responses
The HTTP contract SHALL model all `4xx` client error responses (`400`, `404`) using RFC 9457 `ProblemDetail` with media type `application/problem+json`.

#### Scenario: HTTP error payload format
- **WHEN** any Stock HTTP endpoint returns `400` or `404`
- **THEN** the response conforms to `ProblemDetail` (`type`, `title`, `status`, `detail`, `instance`) with content type `application/problem+json`
