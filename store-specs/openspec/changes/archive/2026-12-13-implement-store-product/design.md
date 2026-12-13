# Design

## Context

`store-product` is currently an empty repository. It must implement the `product-catalog-api` OpenAPI 3.0.3 contract published at `contracts/product/openapi.yaml` in `store-specs` (see `proposal.md` for motivation). This design establishes the greenfield Maven/Spring Boot architecture, OpenAPI codegen setup, PostgreSQL/Flyway persistence, and testing strategy.

## Goals / Non-Goals

**Goals:**
- Bootstrap a clean, idiomatic Java 21 + Spring Boot 3.4.x + Maven project in `store-product` (`com.store.product`).
- Enforce contract-first compliance by generating controller interfaces and DTOs via `openapi-generator-maven-plugin` (`interfaceOnly=true`).
- Persist `Product` records in PostgreSQL 16 with Flyway migrations and verify full API behavior via unit and Testcontainers integration tests.

**Non-Goals:**
- Authentication/authorization or API gateway integration (deferred to a cross-cutting security change).
- Kafka messaging or integration with `store-stock` (only `store-stock` calls `store-product`).
- Modifying `contracts/product/openapi.yaml` in `store-specs`.

## Decisions

### 1. OpenAPI Codegen via `openapi-generator-maven-plugin` (`interfaceOnly=true`)
- **Choice**: Generate `ProductsApi` interface and model DTOs into `target/generated-sources/openapi` during `generate-sources`, using `useSpringBoot3=true`, `interfaceOnly=true`, `useTags=true`, and `openApiNullable=false`.
- **Contract location**: Default Maven property `<product.openapi.spec>${project.basedir}/../store-specs/contracts/product/openapi.yaml</product.openapi.spec>`, overridable via `-Dproduct.openapi.spec=...`.
- **Rationale**: Eliminates contract drift between `store-specs` and `store-product` without checking generated code into Git or duplicating YAML files in a local PoC.
- **Alternative considered**: Copying `openapi.yaml` into `src/main/resources/` or using a Git submodule; deferred until CI requires standalone builds without a sibling `store-specs` checkout.

### 2. Layered package structure (`com.store.product`)
- **Choice**:
  - `com.store.product.api`: `ProductController` implementing generated `ProductsApi` + `GlobalExceptionHandler` (`@RestControllerAdvice`).
  - `com.store.product.service`: `ProductService` + domain exceptions (`ProductNotFoundException`, `DuplicateProductCodeException`).
  - `com.store.product.persistence`: `ProductEntity` (JPA) + `ProductRepository` (`JpaRepository<ProductEntity, Long>`).
  - `com.store.product.mapper`: `ProductMapper` converting between `ProductEntity` and generated OpenAPI DTOs.
- **Rationale**: Clean separation keeps generated DTOs out of the JPA layer and makes unit testing straightforward.

### 3. PostgreSQL schema via Flyway
- **Choice**: `V1__create_products_table.sql`:
  - `product_id BIGSERIAL PRIMARY KEY`
  - `code VARCHAR(50) NOT NULL UNIQUE`
  - `description VARCHAR(255) NOT NULL`
  - `active BOOLEAN NOT NULL DEFAULT TRUE`
  - `spring.jpa.hibernate.ddl-auto=validate` so Hibernate verifies entity mappings against Flyway at startup.
- **Rationale**: Guarantees schema reproducibility across local Docker PostgreSQL, Testcontainers, and production environments.

### 4. Error handling with Spring Boot 3 `ProblemDetail`
- **Choice**: Map `MethodArgumentNotValidException` / `ConstraintViolationException` / `MethodArgumentTypeMismatchException` to `400`, `ProductNotFoundException` to `404`, and `DuplicateProductCodeException` / `DataIntegrityViolationException` (unique `code`) to `409`, all returning `ProblemDetail` with `application/problem+json`.
- **Rationale**: Matches RFC 9457 in `contracts/product/openapi.yaml` using Spring Boot 3's built-in `ProblemDetail` support.

### 5. Testing strategy
- **Choice**:
  - Unit tests (`ProductServiceTest`) with Mockito for business rules (default `active=true`, soft delete, reactivation, duplicate `code`, not found).
  - Integration tests (`ProductControllerIntegrationTest`) using `@SpringBootTest`, `MockMvc`, and `@ServiceConnection` Testcontainers PostgreSQL 16 (running real Flyway migrations and PostgreSQL unique constraints).
- **Rationale**: Validates real PostgreSQL behavior (including `BIGSERIAL` and unique constraint violations) alongside full HTTP contract serialization.

## Risks / Trade-offs

- **[Sibling `store-specs` path dependency]** -> Builds expect `../store-specs/contracts/product/openapi.yaml` by default. Mitigation: The path is parameterized via `-Dproduct.openapi.spec=...` so CI pipelines can point to any checked-out path.
- **[Concurrent duplicate `code` inserts]** -> Checking `existsByCode` in the service before `save()` can race under concurrent requests. Mitigation: Both the PostgreSQL `UNIQUE` constraint and `GlobalExceptionHandler` catch `DataIntegrityViolationException` and return `409 Conflict` consistently.
