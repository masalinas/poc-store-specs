# product-catalog-api Specification

## Purpose

Defines the authoritative OpenAPI 3.0.3 REST contract for managing `Product` catalog entities across the Store platform, enabling independent backend implementation in `store-product` and frontend consumption in `store-portal`.

## Requirements

### Requirement: Product OpenAPI contract location and format
The system SHALL publish the Product CRUD API contract as a valid OpenAPI 3.0.3 specification at `contracts/product/openapi.yaml` with all descriptions, schema names, and comments written in English.

#### Scenario: Valid OpenAPI 3.0.3 contract file exists
- **WHEN** a developer or code generator inspects `contracts/product/openapi.yaml`
- **THEN** the file declares OpenAPI version `3.0.3`, defines the `/api/v1/products` endpoints and schemas, and contains all documentation and comments in English

### Requirement: Product entity schema
The contract SHALL define the `Product` schema with `productId` (`int64`, read-only, required), `code` (`string`, length 1..50, unique, required), `description` (`string`, length 1..255, required), and `active` (`boolean`, required, default `true`).

#### Scenario: Product response representation
- **WHEN** a product is returned by the API
- **THEN** the payload includes `productId`, `code`, `description`, and `active`

### Requirement: Paginated product listing
The contract SHALL expose `GET /api/v1/products` accepting optional query parameters `page` (integer >= 0, default `0`), `size` (integer >= 1, default `20`), and `active` (optional boolean), returning a `200 OK` `ProductPage` response with `items`, `page`, `size`, `totalElements`, and `totalPages`.

#### Scenario: List products with default pagination and no active filter
- **WHEN** a client requests `GET /api/v1/products` without query parameters
- **THEN** the contract specifies a `200 OK` `ProductPage` response using `page=0` and `size=20` containing both active and inactive products

#### Scenario: Filter products by active status
- **WHEN** a client requests `GET /api/v1/products?active=true&page=0&size=10`
- **THEN** the contract specifies a `200 OK` `ProductPage` response filtered to products matching the requested `active` flag

### Requirement: Retrieve product by identifier
The contract SHALL expose `GET /api/v1/products/{productId}` returning `200 OK` with the matching `Product`, or `404 Not Found` with an RFC 9457 `ProblemDetail` payload when the product does not exist.

#### Scenario: Product exists
- **WHEN** a client requests `GET /api/v1/products/{productId}` for an existing product
- **THEN** the contract specifies a `200 OK` response containing the `Product` payload

#### Scenario: Product does not exist
- **WHEN** a client requests `GET /api/v1/products/{productId}` for an unknown `productId`
- **THEN** the contract specifies a `404 Not Found` response with `application/problem+json` `ProblemDetail`

### Requirement: Create product
The contract SHALL expose `POST /api/v1/products` accepting a `CreateProductRequest` (`code` required, `description` required, `active` optional defaulting to `true`), returning `201 Created` with the created `Product` (including the server-assigned `productId`), `400 Bad Request` on validation errors, or `409 Conflict` when `code` already exists.

#### Scenario: Create product with default active flag
- **WHEN** a client submits a valid `POST /api/v1/products` payload omitting `active`
- **THEN** the contract specifies a `201 Created` response with the generated `productId` and `active` set to `true`

#### Scenario: Duplicate product code on creation
- **WHEN** a client submits `POST /api/v1/products` with a `code` that already exists
- **THEN** the contract specifies a `409 Conflict` response with `application/problem+json` `ProblemDetail`

#### Scenario: Invalid product creation payload
- **WHEN** a client submits `POST /api/v1/products` missing required fields or violating length constraints
- **THEN** the contract specifies a `400 Bad Request` response with `application/problem+json` `ProblemDetail`

### Requirement: Update product
The contract SHALL expose `PUT /api/v1/products/{productId}` accepting an `UpdateProductRequest` containing all editable fields (`code`, `description`, `active`), returning `200 OK` with the updated `Product`, `400 Bad Request` on validation errors, `404 Not Found` when the product does not exist, or `409 Conflict` when the updated `code` conflicts with another product.

#### Scenario: Update existing product including reactivation
- **WHEN** a client submits a valid `PUT /api/v1/products/{productId}` setting `active` to `true` on an inactive product
- **THEN** the contract specifies a `200 OK` response with the updated `Product`

#### Scenario: Update with duplicate code
- **WHEN** a client submits `PUT /api/v1/products/{productId}` using a `code` already assigned to a different product
- **THEN** the contract specifies a `409 Conflict` response with `application/problem+json` `ProblemDetail`

### Requirement: Soft delete product
The contract SHALL expose `DELETE /api/v1/products/{productId}` performing a logical deletion by setting `active` to `false`, returning `204 No Content` on success or `404 Not Found` when the product does not exist.

#### Scenario: Soft delete existing product
- **WHEN** a client requests `DELETE /api/v1/products/{productId}` for an existing product
- **THEN** the contract specifies a `204 No Content` response and marks the product as inactive (`active = false`) without physically removing the record

#### Scenario: Soft delete unknown product
- **WHEN** a client requests `DELETE /api/v1/products/{productId}` for an unknown `productId`
- **THEN** the contract specifies a `404 Not Found` response with `application/problem+json` `ProblemDetail`

### Requirement: Standardized error responses
The contract SHALL model all `4xx` client error responses (`400`, `404`, `409`) using RFC 9457 `ProblemDetail` with media type `application/problem+json`.

#### Scenario: Error response schema
- **WHEN** any Product endpoint returns `400`, `404`, or `409`
- **THEN** the response conforms to the `ProblemDetail` schema (`type`, `title`, `status`, `detail`, `instance`) with content type `application/problem+json`
