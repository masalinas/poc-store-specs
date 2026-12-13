# Design

## Context

`store-specs` is the central specification repository for the Store platform. This is the first change in the repository and establishes both the shared contract directory layout and the `Product` CRUD OpenAPI contract (see `proposal.md` for motivation). Downstream repositories `store-product` (Spring Boot + PostgreSQL) and `store-portal` (frontend) will consume this contract in subsequent changes.

## Goals / Non-Goals

**Goals:**
- Establish a repeatable directory convention (`contracts/<domain>/openapi.yaml`) for central API contracts in `store-specs`.
- Produce a complete, self-contained OpenAPI 3.0.3 contract at `contracts/product/openapi.yaml` ready for server-side (Spring Boot) and client-side (TypeScript) code generation.
- Keep all schema definitions, operation IDs, descriptions, examples, and comments in English.

**Non-Goals:**
- Implementing Spring Boot controllers, JPA entities, or PostgreSQL migrations in `store-product`.
- Implementing UI components or API clients in `store-portal`.
- Adding sorting, full-text search, or audit timestamp fields (`createdAt`/`updatedAt`) to `Product` in this initial version.

## Decisions

### 1. Contract layout: `contracts/<domain>/openapi.yaml`
- **Choice**: Place the Product contract at `contracts/product/openapi.yaml`.
- **Rationale**: Isolates each microservice/domain contract in its own directory so future services (such as `contracts/stock/openapi.yaml`) follow the same predictable layout and can later hold domain-specific reusable fragments if needed.
- **Alternative considered**: Flat `openapi/product-api.yaml` directory; rejected because per-domain folders scale more cleanly as contracts grow.

### 2. Specification version: OpenAPI 3.0.3
- **Choice**: Author the contract in OpenAPI 3.0.3.
- **Rationale**: Broadest, most stable tooling compatibility across Spring Boot code generators (`openapi-generator`) and frontend TypeScript generators, avoiding 3.1.0 JSON Schema dialect quirks.
- **Alternative considered**: OpenAPI 3.1.0; deferred until generator ecosystems require 3.1-only features.

### 3. Separate request and response schemas
- **Choice**: Define distinct `Product`, `CreateProductRequest`, `UpdateProductRequest`, and `ProductPage` component schemas rather than reusing a single schema for all operations.
- **Rationale**: `productId` is server-generated (`int64`, PostgreSQL auto-increment) and must not be sent on creation or update; `active` is optional with default `true` on `POST` (`CreateProductRequest`) but required on `PUT` (`UpdateProductRequest`) to make full-replacement semantics and reactivation explicit.
- **Alternative considered**: Single `Product` schema with `readOnly: true` on `productId`; rejected because `active` optionality differs between `POST` and `PUT`.

### 4. Soft delete via `active` flag
- **Choice**: `DELETE /api/v1/products/{productId}` sets `active = false` and returns `204 No Content`; `GET /api/v1/products` accepts an optional `active` query filter and returns all products when omitted.
- **Rationale**: Preserves referential integrity for future `store-stock` inventory records while allowing `store-portal` backoffice views to inspect and reactivate inactive products via `PUT`.
- **Alternative considered**: Hard delete in PostgreSQL; rejected due to future foreign-key/reference conflicts with stock data.

### 5. Error representation: RFC 9457 `ProblemDetail`
- **Choice**: Use `application/problem+json` with standard `ProblemDetail` fields (`type`, `title`, `status`, `detail`, `instance`) for `400`, `404`, and `409` responses.
- **Rationale**: Native first-class support in Spring Boot 3 (`org.springframework.http.ProblemDetail`) and a clean, standard contract for frontend error handling in `store-portal`.

### 6. Pagination envelope: `ProductPage`
- **Choice**: `GET /api/v1/products` returns `{ items, page, size, totalElements, totalPages }` with `page` (default `0`) and `size` (default `20`).
- **Rationale**: Maps cleanly to Spring Data `Page` without leaking internal Spring serialization fields, and avoids a breaking change when the catalog grows.

## Risks / Trade-offs

- **[Unique `code` constraint on soft-deleted rows]** -> Because soft-deleted products remain in PostgreSQL, a unique constraint on `code` prevents reusing a deactivated product's code unless explicitly reactivated via `PUT`. Downstream `store-product` implementation should document this behavior clearly and return `409 Conflict` with a helpful `ProblemDetail.detail` message.
- **[No `PATCH` endpoint in v1]** -> Full replacement via `PUT` requires clients to send all editable fields. Acceptable for a 3-field editable entity; `PATCH` can be added backward-compatibly in a future change if needed.
