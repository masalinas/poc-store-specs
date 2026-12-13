# Tasks

## 1. Project Scaffolding & OpenAPI Codegen

- [x] 1.1 [store-product] Initialize the Maven project (`pom.xml`, `.gitignore`, `StoreProductApplication`, `application.yml`, and local `docker-compose.yml` for PostgreSQL 16) using Java 21 and Spring Boot 3.4.x (`com.store.product`), and verify `mvn validate` succeeds
- [x] 1.2 [store-product] Configure `openapi-generator-maven-plugin` (`useSpringBoot3=true`, `interfaceOnly=true`, `useTags=true`, `openApiNullable=false`) reading `${project.basedir}/../store-specs/contracts/product/openapi.yaml` via `<product.openapi.spec>`, and verify `mvn generate-sources` generates `ProductsApi` and all DTOs (`Product`, `CreateProductRequest`, `UpdateProductRequest`, `ProductPage`, `ProblemDetail`)

## 2. PostgreSQL Persistence & Flyway Migrations

- [x] 2.1 [store-product] Create Flyway migration `src/main/resources/db/migration/V1__create_products_table.sql` (`product_id BIGSERIAL PRIMARY KEY`, `code VARCHAR(50) NOT NULL UNIQUE`, `description VARCHAR(255) NOT NULL`, `active BOOLEAN NOT NULL DEFAULT TRUE`), `ProductEntity`, and `ProductRepository` (including `findByActive` and `existsByCode` queries), and verify Hibernate schema validation (`ddl-auto=validate`) passes against PostgreSQL

## 3. Product CRUD Service, Controller & Error Handling

- [x] 3.1 [store-product] Implement `ProductMapper`, domain exceptions (`ProductNotFoundException`, `DuplicateProductCodeException`), and `ProductService` (paginated list with optional `active` filter, get by ID, create with `active` default `true`, full update supporting reactivation, and soft delete setting `active = false`), and verify `ProductServiceTest` unit tests pass
- [x] 3.2 [store-product] Implement `ProductController` (implementing generated `ProductsApi`) and `GlobalExceptionHandler` (`@RestControllerAdvice` returning RFC 9457 `ProblemDetail` with `application/problem+json` for `400`, `404`, and `409`), and verify `mvn compile` succeeds with zero warnings or errors

## 4. End-to-End API Integration Verification

- [x] 4.1 [store-product] Add `ProductControllerIntegrationTest` (`@SpringBootTest` + `MockMvc` + Testcontainers PostgreSQL 16) verifying CRUD, pagination, optional `active` filter, soft delete + reactivation, and `400`/`404`/`409` `ProblemDetail` responses, and confirm `mvn test` passes cleanly
