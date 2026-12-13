# Proposal

## Why

The `product-catalog-api` OpenAPI 3.0.3 contract is finalized at `contracts/product/openapi.yaml`, and the `store-product` repository is currently empty. Bootstrapping and implementing `store-product` using contract-first OpenAPI code generation against PostgreSQL delivers the live Product CRUD microservice required by both `store-stock` and `store-portal`.

## What Changes

- Bootstrap the greenfield `store-product` Maven project using Java 21 and Spring Boot 3.4.x (`com.store.product` base package) with all code, configuration, and comments in English.
- Configure `openapi-generator-maven-plugin` (`interfaceOnly=true`) reading `${project.basedir}/../store-specs/contracts/product/openapi.yaml` by default (overridable via `-Dproduct.openapi.spec=...`) to generate controller interfaces and DTOs.
- Implement PostgreSQL 16 persistence with Flyway migrations (`V1__create_products_table.sql`), Spring Data JPA entity/repository, and a local `docker-compose.yml`.
- Implement the full Product CRUD service, REST controller (`GET /api/v1/products` paginated with optional `active` filter, `GET /api/v1/products/{productId}`, `POST`, `PUT` including reactivation, `DELETE` soft delete), and RFC 9457 `ProblemDetail` exception handling (`400`, `404`, `409`).
- Add unit tests and MockMvc + Testcontainers PostgreSQL integration tests verifying every contract requirement.

## Capabilities

### New Capabilities
- `store-product-service`: Defines the runtime behavior, OpenAPI codegen build contract, PostgreSQL/Flyway persistence schema, and error-handling guarantees of the `store-product` microservice implementing `product-catalog-api`.

### Modified Capabilities

## Impact

- **Affected target repositories**:
  - `store-product`: Primary target repository — receives the complete Spring Boot 3 + Maven + PostgreSQL microservice implementation from scratch.
  - `store-stock`: Not modified by this change; will consume `store-product` once deployed/running.
  - `store-portal`: Not modified by this change; will consume `store-product` once deployed/running.
- **Central store (`store-specs`)**: Read-only contract source (`contracts/product/openapi.yaml`); no changes to existing contracts.
