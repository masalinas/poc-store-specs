# Proposal

## Why

`store-product` currently maps DTOs and JPA entities manually in `ProductMapper` and `ProductService.updateProduct()`, and lacks Spring Boot Actuator health endpoints for operational readiness/liveness monitoring. Standardizing on MapStruct (with Lombok binding) and Spring Boot Actuator in `store-product`—and recording both as platform conventions in `store-specs/openspec/config.yaml`—eliminates mapping boilerplate, catches unmapped fields at compile time, and exposes standardized health checks.

## What Changes

- Refactor `store-product` to use MapStruct (`1.6.3`) with `lombok-mapstruct-binding` (`0.2.0`) and `mapstruct-processor` (`1.6.3`) configured in `maven-compiler-plugin` alongside Lombok.
- Convert `ProductMapper` into a Spring-managed `@Mapper` interface (`componentModel = "spring"`, `unmappedTargetPolicy = ReportingPolicy.ERROR`) covering `toDto`, `toEntity` (defaulting `active` to `true` when null), `updateEntity(@MappingTarget)` (replacing manual setters in `ProductService.updateProduct()`), and `toPageDto`.
- Add `spring-boot-starter-actuator` to `store-product` and configure `application.yml` to expose `/actuator/health` (including liveness/readiness probes and health details) and `/actuator/info`.
- Update `ProductServiceTest` to use `Mappers.getMapper(ProductMapper.class)`, add `ProductMapperTest`, and add Actuator health verification to `ProductControllerIntegrationTest`.
- Update `store-specs/openspec/config.yaml` backend conventions to require MapStruct (with `lombok-mapstruct-binding`) for DTO <-> Entity mapping and Spring Boot Actuator for health endpoints.

## Capabilities

### New Capabilities
<!-- None. -->

### Modified Capabilities
- `store-product-service`: Add operational health endpoint requirement (`GET /actuator/health`, liveness/readiness probes) exposed via Spring Boot Actuator.

## Impact

- **Target repositories affected**:
  - `store-product`: `pom.xml`, `application.yml`, `ProductMapper`, `ProductService`, unit and integration tests.
  - `store-specs`: `openspec/config.yaml` (backend Java/Spring Boot conventions) and `store-product-service` capability spec.
  - `store-stock`: Not modified in this change.
  - `store-portal`: Not modified in this change.
- **API compatibility**: All `/api/v1/products` endpoints and payloads remain 100% backward compatible; `/actuator/health` and `/actuator/info` are added.
