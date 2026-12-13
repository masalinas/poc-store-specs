# Tasks

## 1. Platform Conventions Update

- [x] 1.1 [store-specs] Update `openspec/config.yaml` under `Backend Java/Spring Boot conventions` to document MapStruct (with `lombok-mapstruct-binding` and `unmappedTargetPolicy = ReportingPolicy.ERROR`) for DTO <-> Entity mapping and Spring Boot Actuator (`health` with liveness/readiness probes and `info`); verify `openspec context --json --store store-specs` and YAML parsing succeed cleanly.

## 2. MapStruct Refactoring in `store-product`

- [x] 2.1 [store-product] Add `org.mapstruct:mapstruct:1.6.3` dependency and configure `lombok`, `lombok-mapstruct-binding:0.2.0`, and `mapstruct-processor:1.6.3` in `maven-compiler-plugin` `<annotationProcessorPaths>` in `pom.xml`; convert `ProductMapper` to a MapStruct `@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)` interface (`toDto`, `toEntity`, `updateEntity(@MappingTarget)`, `toPageDto`), update `ProductService.updateProduct()` to delegate to `productMapper.updateEntity(...)`, update `ProductServiceTest` to use `Mappers.getMapper(ProductMapper.class)`, and add `ProductMapperTest`; verify `mvn test -Dtest=ProductMapperTest,ProductServiceTest` passes.

## 3. Spring Boot Actuator Health Endpoints & Full Verification

- [x] 3.1 [store-product] Add `spring-boot-starter-actuator` to `pom.xml`, configure `management.endpoints.web.exposure.include=health,info`, `management.endpoint.health.probes.enabled=true`, and `management.endpoint.health.show-details=always` in `src/main/resources/application.yml`, and extend `ProductControllerIntegrationTest` to assert `GET /actuator/health` (`200`, `status: UP`, `components.db.status: UP`), `GET /actuator/health/liveness` (`200`, `UP`), and `GET /actuator/health/readiness` (`200`, `UP`); verify full `mvn test` passes cleanly against Testcontainers PostgreSQL 16.
