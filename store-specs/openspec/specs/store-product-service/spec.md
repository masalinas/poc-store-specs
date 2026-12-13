# store-product-service Specification

## Purpose

Defines the runtime, build-time codegen, persistence, and error-handling behavior of the `store-product` backend microservice implementing the `product-catalog-api` OpenAPI contract on PostgreSQL.

## Requirements

### Requirement: Contract-first OpenAPI code generation build
The `store-product` Maven build SHALL generate server API interfaces and DTOs from `contracts/product/openapi.yaml` using a configurable spec path property defaulting to `${project.basedir}/../store-specs/contracts/product/openapi.yaml`.

#### Scenario: Maven build generates API interfaces from sibling store-specs
- **WHEN** `mvn generate-sources` runs with `store-specs` checked out alongside `store-product`
- **THEN** the build generates Jakarta-compatible controller interfaces and DTOs (`Product`, `CreateProductRequest`, `UpdateProductRequest`, `ProductPage`, `ProblemDetail`) without errors

#### Scenario: Spec path overridden via Maven property
- **WHEN** `mvn generate-sources -Dproduct.openapi.spec=/custom/path/openapi.yaml` is executed
- **THEN** code generation reads the contract from the overridden path

### Requirement: PostgreSQL schema and Flyway migrations
The `store-product` service SHALL manage its PostgreSQL schema via Flyway migrations, creating a `products` table with auto-incremented `product_id`, unique non-null `code` (max 50), non-null `description` (max 255), and non-null `active` defaulting to `true`.

#### Scenario: Flyway initializes schema on startup
- **WHEN** `store-product` starts against an empty PostgreSQL database
- **THEN** Flyway executes `V1__create_products_table.sql` and creates the `products` table with primary key and unique `code` constraint

### Requirement: Product CRUD persistence behavior
The `store-product` service SHALL persist and serve all `/api/v1/products` operations defined by `product-catalog-api`, including paginated listing with optional `active` filtering, creation with `active` defaulting to `true`, full update supporting reactivation, and logical soft delete (`active = false`) on `DELETE`.

#### Scenario: Soft delete retains row and allows reactivation
- **WHEN** a client deletes an existing product via `DELETE /api/v1/products/{productId}` and subsequently updates it via `PUT /api/v1/products/{productId}` with `active: true`
- **THEN** `DELETE` returns `204 No Content` with `active` persisted as `false`, and `PUT` returns `200 OK` with `active` restored to `true`

#### Scenario: Paginated listing returns all products when active filter is omitted
- **WHEN** a client requests `GET /api/v1/products?page=0&size=20` with both active and soft-deleted products in PostgreSQL
- **THEN** the service returns `200 OK` with a `ProductPage` containing both active and inactive products and accurate `totalElements` and `totalPages`

### Requirement: RFC 9457 ProblemDetail error responses
The `store-product` service SHALL translate validation failures (`400`), missing product lookups (`404`), and duplicate `code` violations (`409`) into RFC 9457 `ProblemDetail` payloads with content type `application/problem+json`.

#### Scenario: Duplicate product code returns 409 ProblemDetail
- **WHEN** a client submits `POST /api/v1/products` or `PUT /api/v1/products/{productId}` with a `code` already used by another product
- **THEN** the service returns `409 Conflict` with `Content-Type: application/problem+json` and a populated `ProblemDetail` body

#### Scenario: Unknown productId returns 404 ProblemDetail
- **WHEN** a client requests `GET`, `PUT`, or `DELETE` on `/api/v1/products/{productId}` for a non-existent ID
- **THEN** the service returns `404 Not Found` with `Content-Type: application/problem+json` and a populated `ProblemDetail` body

### Requirement: English-only codebase and automated verification
All source files, SQL migrations, configuration comments, and tests in `store-product` SHALL be written in English, and the Maven test suite SHALL verify CRUD, pagination, soft delete, and error responses against PostgreSQL.

#### Scenario: Full test suite passes
- **WHEN** `mvn test` runs in `store-product`
- **THEN** unit tests and PostgreSQL integration tests pass covering `200`, `201`, `204`, `400`, `404`, and `409` contract scenarios

### Requirement: Operational health endpoints via Spring Boot Actuator
The `store-product` service SHALL expose Spring Boot Actuator `health` (including liveness and readiness probes with health details) and `info` web endpoints over HTTP while keeping existing `/api/v1/products` success and RFC 9457 error behavior unchanged.

#### Scenario: Health endpoint reports UP with database component
- **WHEN** a client requests `GET /actuator/health` against a running `store-product` instance connected to PostgreSQL
- **THEN** the service returns `200 OK` with `status: "UP"` and `components.db.status: "UP"`

#### Scenario: Liveness and readiness probes report UP
- **WHEN** a client requests `GET /actuator/health/liveness` and `GET /actuator/health/readiness`
- **THEN** both endpoints return `200 OK` with `status: "UP"`

#### Scenario: Existing product error handling remains RFC 9457 compliant
- **WHEN** a client requests `GET /api/v1/products/{productId}` for an unknown ID after enabling Actuator and MapStruct
- **THEN** the service still returns `404 Not Found` with `Content-Type: application/problem+json` and a populated `ProblemDetail` body
