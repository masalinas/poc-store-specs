# Design

## Context

See `proposal.md` for motivation and scope. `store-product` is an existing Spring Boot 3.4.5 / Java 21 / Maven microservice using Lombok (`@Getter`, `@Setter`, `@Builder` on `ProductEntity`), Flyway + PostgreSQL 16, and contract-first OpenAPI DTOs. `ProductMapper` is currently a hand-written `@Component` class, `ProductService.updateProduct()` manually copies fields onto `ProductEntity`, and Actuator is not yet included.

## Goals / Non-Goals

**Goals:**
- Replace manual DTO <-> Entity mapping in `store-product` with compile-time generated MapStruct (`1.6.3`) mappers with strict unmapped-target checking (`ReportingPolicy.ERROR`).
- Expose Spring Boot Actuator health endpoints (`/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/info`) with PostgreSQL health visibility.
- Record MapStruct and Spring Boot Actuator as standard backend conventions in `store-specs/openspec/config.yaml`.

**Non-Goals:**
- Changing the PostgreSQL schema or adding Flyway migrations (the existing `V1__create_products_table.sql` schema, `UNIQUE` code constraint, and concurrency behavior remain unchanged).
- Changing RFC 9457 `ProblemDetail` error mapping (`GlobalExceptionHandler` for `400`, `404`, `409` remains unchanged).
- Refactoring `store-stock` in this change (can be done separately).

## Decisions

### 1. MapStruct + Lombok Annotation Processing in `pom.xml`
- **Decision**: Add `org.mapstruct:mapstruct:1.6.3` as a compile dependency, and configure `maven-compiler-plugin` `<annotationProcessorPaths>` in strict order:
  1. `org.projectlombok:lombok`
  2. `org.projectlombok:lombok-mapstruct-binding:0.2.0`
  3. `org.mapstruct:mapstruct-processor:1.6.3`
- **Rationale**: `ProductEntity` relies on Lombok for getters/setters/builders. Without `lombok-mapstruct-binding` placed between `lombok` and `mapstruct-processor`, MapStruct cannot see Lombok-generated accessors/builders and fails compilation or generates incomplete mappings.
- **Alternative considered**: Keeping manual mappers or removing `@Builder` from `ProductEntity`. Rejected because MapStruct + `lombok-mapstruct-binding` is standard and preserves Lombok conventions.

### 2. `ProductMapper` Interface & `@MappingTarget` Update
- **Decision**: Convert `ProductMapper` into `@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)`:
  - `Product toDto(ProductEntity entity)`
  - `@Mapping(target = "productId", ignore = true)` and `@Mapping(target = "active", defaultValue = "true")` on `ProductEntity toEntity(CreateProductRequest request)`
  - `@Mapping(target = "productId", ignore = true)` and `@Mapping(target = "active", expression = "java(Boolean.TRUE.equals(request.getActive()))")` on `void updateEntity(UpdateProductRequest request, @MappingTarget ProductEntity entity)`
  - `default ProductPage toPageDto(Page<ProductEntity> entityPage)` delegating item mapping to `toDto(...)` (or `List<Product> toDtoList(List<ProductEntity>)`).
- **Rationale**: Centralizes all DTO <-> Entity mapping in `ProductMapper`, removes manual field copying from `ProductService.updateProduct()`, and guarantees at compile time that future DTO/Entity fields are never silently dropped.

### 3. Spring Boot Actuator Configuration
- **Decision**: Add `org.springframework.boot:spring-boot-starter-actuator` to `store-product/pom.xml` and configure in `application.yml`:
  ```yaml
  management:
    endpoints:
      web:
        exposure:
          include: health,info
    endpoint:
      health:
        probes:
          enabled: true
        show-details: always
  ```
- **Rationale**: Exposes `/actuator/health` (including PostgreSQL `db` component status), `/actuator/health/liveness`, `/actuator/health/readiness`, and `/actuator/info` without exposing sensitive endpoints like `env` or `beans`.

### 4. Platform Conventions Update (`store-specs/openspec/config.yaml`)
- **Decision**: Append two bullet points under `Backend Java/Spring Boot conventions` in `store-specs/openspec/config.yaml`:
  - MapStruct (`1.6.x`) with `lombok-mapstruct-binding` and `unmappedTargetPolicy = ReportingPolicy.ERROR` for DTO <-> Entity mapping.
  - Spring Boot Actuator (`spring-boot-starter-actuator`) exposing `health` (with liveness/readiness probes) and `info`.

### 5. Persistence, Error Mapping & Testcontainers Verification Strategy
- **Flyway / DB constraints / RFC 9457**: Unchanged — existing `V1__create_products_table.sql`, unique `code` constraint (`409`), and `GlobalExceptionHandler` (`400`/`404`/`409` `ProblemDetail`) remain intact.
- **Unit tests**: Update `ProductServiceTest` to instantiate `Mappers.getMapper(ProductMapper.class)` and add `ProductMapperTest` covering `toDto`, `toEntity` (`active = null` -> `true`, `active = false`), `updateEntity` (preserving `productId`), and `toPageDto`.
- **Integration tests**: Extend `ProductControllerIntegrationTest` (`@SpringBootTest` + `MockMvc` + Testcontainers PostgreSQL 16) with assertions for `GET /actuator/health` (`200`, `status: "UP"`, `components.db.status: "UP"`), `GET /actuator/health/liveness` (`200`, `UP`), and `GET /actuator/health/readiness` (`200`, `UP`), alongside all existing CRUD & `ProblemDetail` tests.

## Risks / Trade-offs

- **[`show-details: always` exposes DB health metadata without auth]** -> Appropriate for this local/PoC platform without authentication. Mitigation: switch to `when-authorized` via environment override (`MANAGEMENT_ENDPOINT_HEALTH_SHOW_DETAILS=when-authorized`) if deployed behind an external network without auth.
