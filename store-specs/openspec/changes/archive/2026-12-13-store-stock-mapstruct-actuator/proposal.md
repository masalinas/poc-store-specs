# Proposal

## Why

Following the updated backend conventions in `store-specs/openspec/config.yaml` and the refactoring completed in `store-product`, `store-stock` still maps DTOs and JPA entities manually in `StockMapper` and lacks Spring Boot Actuator health endpoints. Aligning `store-stock` with MapStruct and Spring Boot Actuator ensures compile-time mapping safety and consistent operational health checks across both backend microservices.

## What Changes

- Refactor `store-stock` to use MapStruct (`1.6.3`) with `lombok-mapstruct-binding` (`0.2.0`) and `mapstruct-processor` (`1.6.3`) configured in `maven-compiler-plugin` alongside Lombok.
- Convert `StockMapper` into a Spring-managed `@Mapper` interface (`componentModel = "spring"`, `unmappedTargetPolicy = ReportingPolicy.ERROR`) with `default` helper methods for `BigDecimal <-> Double` (`scale = 4`), `Instant -> OffsetDateTime` (UTC), and `toStockPage(...)`.
- Update unit tests (`StockMapperTest`, `StockMovementProcessorTest`, `StockQueryServiceTest`) to instantiate `Mappers.getMapper(StockMapper.class)`.
- Add `spring-boot-starter-actuator` to `store-stock` and configure `application.yml` to expose `/actuator/health` (with liveness/readiness probes and health details) and `/actuator/info` in web-enabled profiles (`api` / default `api,worker`), while keeping the `worker`-only profile non-web (`web-application-type: none`).
- Extend `StockServiceEndToEndIntegrationTest` to verify `GET /actuator/health`, `GET /actuator/health/liveness`, and `GET /actuator/health/readiness`.

## Capabilities

### New Capabilities
<!-- None. -->

### Modified Capabilities
- `store-stock-service`: Add operational health endpoint requirement (`GET /actuator/health`, liveness/readiness probes) exposed via Spring Boot Actuator in web-enabled profiles.

## Impact

- **Target repositories affected**:
  - `store-stock`: `pom.xml`, `application.yml`, `StockMapper`, unit tests, and `StockServiceEndToEndIntegrationTest`.
  - `store-product`: Not modified in this change.
  - `store-portal`: Not modified in this change.
- **API compatibility**: All `/api/v1/stock` endpoints, Kafka message schemas, and `worker`-only non-web startup remain 100% backward compatible; `/actuator/health` and `/actuator/info` are added.
