# Design

## Context

See `proposal.md` for motivation and scope. `store-stock` is an existing Spring Boot 3.4.5 / Java 21 / Maven microservice using Lombok, Flyway + PostgreSQL 16, Spring Kafka, and OpenAPI-generated DTOs. `StockMapper` is currently a hand-written `@Component` class converting between `BigDecimal`/`Instant`/domain enums and OpenAPI DTOs, and Actuator is not yet included.

## Goals / Non-Goals

**Goals:**
- Replace the manual `StockMapper` class with a compile-time generated MapStruct (`1.6.3`) `@Mapper` interface enforcing `ReportingPolicy.ERROR` and preserving exact `BigDecimal(scale = 4)` and UTC `OffsetDateTime` conversions.
- Expose Spring Boot Actuator health endpoints (`/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/info`) in web-enabled profiles (`api` and default `api,worker`) while preserving `worker`-only non-web startup.

**Non-Goals:**
- Changing Flyway schema migrations (`V1__create_stock_tables.sql`), database constraints (`UNIQUE NULLS NOT DISTINCT`, `CHECK (quantity > 0)`), or Kafka concurrency/DLT semantics.
- Changing RFC 9457 `ProblemDetail` error mapping (`GlobalExceptionHandler` for `400`, `404`, `503`).
- Switching `store-stock` to Project Reactor / WebFlux.

## Decisions

### 1. MapStruct + Lombok Annotation Processing in `pom.xml`
- **Decision**: Add `org.mapstruct:mapstruct:1.6.3` and configure `maven-compiler-plugin` `<annotationProcessorPaths>` in strict order:
  1. `org.projectlombok:lombok`
  2. `org.projectlombok:lombok-mapstruct-binding:0.2.0`
  3. `org.mapstruct:mapstruct-processor:1.6.3`
- **Rationale**: Matches `store-product` and platform conventions in `store-specs/openspec/config.yaml`, ensuring MapStruct sees Lombok-generated getters/setters/builders on `StockLineEntity` and `StockOperationEntity`.

### 2. `StockMapper` Interface Design
- **Decision**: Convert `StockMapper` into `@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)`:
  - `@Mapping(target = "status", constant = "ACCEPTED")` and `@Mapping(target = "acceptedAt", source = "createdAt")` on `StockOperationAccepted toOperationAccepted(StockOperationEntity entity)`.
  - `StockOperationStatus toOperationStatus(StockOperationEntity entity)` (MapStruct automatically maps matching enum names `StockOperationType -> OperationTypeEnum`, `StockOperationState -> StatusEnum`, `StockErrorCode -> ErrorCodeEnum`, `BigDecimal -> Double` via `toQuantityDouble`, and `Instant -> OffsetDateTime` via `toUtcOffsetDateTime`).
  - `@Mapping(target = "product", source = "product")` on `StockItem toStockItem(StockLineEntity entity, ProductSummary product)`.
  - Keep `default` helper methods: `toQuantityDecimal(Double)`, `toQuantityDouble(BigDecimal)`, `toUtcOffsetDateTime(Instant)`, and `toStockPage(Page<StockLineEntity>, Map<Long, ProductSummary>)`.
- **Rationale**: Preserves exact `BigDecimal` scale (`4`, `HALF_UP`) and UTC conversion while delegating all DTO field wiring to compile-time generated MapStruct code.

### 3. Spring Boot Actuator Configuration & Profile Interaction
- **Decision**: Add `org.springframework.boot:spring-boot-starter-actuator` to `store-stock/pom.xml` and configure in `application.yml`:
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
- **Rationale**: Exposes `/actuator/health` (including PostgreSQL `db` component status), `/actuator/health/liveness`, `/actuator/health/readiness`, and `/actuator/info` in `api` and default `api,worker` profiles. Because `application-worker.yml` activates `spring.main.web-application-type: none` when `worker & !api`, worker-only deployments continue running without an HTTP server.

### 4. Persistence, Error Mapping & Testcontainers Verification Strategy
- **Flyway / DB constraints / RFC 9457**: Unchanged — existing `V1__create_stock_tables.sql`, `UNIQUE NULLS NOT DISTINCT`, and `GlobalExceptionHandler` (`400`/`404`/`503` `ProblemDetail`) remain intact.
- **Unit tests**: Update `StockMapperTest`, `StockMovementProcessorTest`, and `StockQueryServiceTest` to use `Mappers.getMapper(StockMapper.class)`.
- **Integration tests**: Extend `StockServiceEndToEndIntegrationTest` (Testcontainers PostgreSQL 16 + Kafka + WireMock) to assert `GET /actuator/health` (`200`, `status: UP`, `components.db.status: UP`), `GET /actuator/health/liveness` (`200`, `UP`), and `GET /actuator/health/readiness` (`200`, `UP`), and verify `WorkerProfileStartupIntegrationTest` continues passing without a web context.

## Risks / Trade-offs

- **[`show-details: always` exposes DB health metadata without auth]** -> Matches `store-product` for local/PoC visibility. Mitigation: override via `MANAGEMENT_ENDPOINT_HEALTH_SHOW_DETAILS=when-authorized` in external environments.
