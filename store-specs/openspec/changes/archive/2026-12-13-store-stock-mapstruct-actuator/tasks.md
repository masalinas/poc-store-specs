# Tasks

## 1. MapStruct Refactoring in `store-stock`

- [x] 1.1 [store-stock] Add `org.mapstruct:mapstruct:1.6.3` dependency and configure `lombok`, `lombok-mapstruct-binding:0.2.0`, and `mapstruct-processor:1.6.3` in `maven-compiler-plugin` `<annotationProcessorPaths>` in `pom.xml`; convert `StockMapper` to a MapStruct `@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)` interface (`toOperationAccepted`, `toOperationStatus`, `toStockItem`, plus `default` helpers for `BigDecimal`/`Double`, `Instant`/`OffsetDateTime`, and `toStockPage`), and update `StockMapperTest`, `StockMovementProcessorTest`, and `StockQueryServiceTest` to use `Mappers.getMapper(StockMapper.class)`; verify `mvn test -Dtest=StockMapperTest,StockMovementProcessorTest,StockQueryServiceTest` passes.

## 2. Spring Boot Actuator Health Endpoints & Full Verification

- [x] 2.1 [store-stock] Add `spring-boot-starter-actuator` to `pom.xml`, configure `management.endpoints.web.exposure.include=health,info`, `management.endpoint.health.probes.enabled=true`, and `management.endpoint.health.show-details=always` in `src/main/resources/application.yml`, and extend `StockServiceEndToEndIntegrationTest` to assert `GET /actuator/health` (`200`, `status: UP`, `components.db.status: UP`), `GET /actuator/health/liveness` (`200`, `UP`), and `GET /actuator/health/readiness` (`200`, `UP`); verify full `mvn test` passes cleanly (including `WorkerProfileStartupIntegrationTest`).
