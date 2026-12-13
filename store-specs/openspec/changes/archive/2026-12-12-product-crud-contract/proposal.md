# Proposal

## Why

The Store platform needs an authoritative, contract-first API definition for the `Product` entity before backend and frontend implementation begins. Defining the OpenAPI contract centrally in `store-specs` establishes a single source of truth so `store-product` and `store-portal` can implement and consume the Product CRUD API independently and without drift.

## What Changes

- Introduce the central `contracts/` directory convention in `store-specs` with one folder per service/domain contract.
- Add the OpenAPI 3.0.3 contract at `contracts/product/openapi.yaml` defining the `Product` entity schema, CRUD endpoints under `/api/v1/products`, pagination, soft delete semantics, validation constraints, and RFC 9457 `ProblemDetail` error responses.
- Keep all contract descriptions, schemas, and comments in English.
- Scope this change strictly to the contract definition in `store-specs`; backend (`store-product`) and frontend (`store-portal`) implementations will follow in separate changes.

## Capabilities

### New Capabilities
- `product-catalog-api`: Defines the REST API contract for managing `Product` entities (paginated listing with optional `active` filter, single retrieval, creation, full update, soft deletion, unique `code` validation, and standardized `ProblemDetail` error responses).

### Modified Capabilities

## Impact

- **Affected target repositories**:
  - `store-product`: Downstream implementer of the `Product` CRUD OpenAPI contract (Spring Boot + PostgreSQL). No code changes in this contract-only change.
  - `store-portal`: Downstream consumer of the `Product` CRUD OpenAPI contract (frontend web portal). No code changes in this contract-only change.
  - `store-stock`: Not affected by this change (soft delete preserves referential stability for future stock integrations).
- **Central store (`store-specs`)**: Adds `contracts/product/openapi.yaml` as the first shared API contract.
