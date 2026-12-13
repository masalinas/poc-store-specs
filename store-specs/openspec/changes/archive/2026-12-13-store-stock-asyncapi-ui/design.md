# Design

## Context

See `proposal.md` for motivation. `store-stock` already consumes `contracts/stock/openapi.yaml` at build time via the overridable Maven property `stock.openapi.spec` and serves Swagger UI via `springdoc-openapi-starter-webmvc-ui`. It also supports independent profile scaling (`api,worker` by default; `worker`-only sets `spring.main.web-application-type: none` via `application-worker.yml`).

## Goals / Non-Goals

**Goals:**
- Serve the exact authoritative `store-specs/contracts/stock/asyncapi.yaml` from `store-stock` at `GET /asyncapi/asyncapi.yaml`.
- Serve a lightweight interactive AsyncAPI documentation page at `GET /asyncapi-ui.html` without adding Node.js to the Maven build or duplicating Kafka contract metadata in Java annotations.
- Keep build-time contract path overridable via `-Dstock.asyncapi.spec=...`, mirroring `-Dstock.openapi.spec=...`.
- Preserve `worker`-only non-web startup and existing REST / Swagger UI / Actuator / RFC 9457 behavior.

**Non-Goals:**
- Publishing live test messages to Kafka from the browser (that would require a runtime code-first tool like Springwolf).
- Hosting the full AsyncAPI Studio split-screen editor inside the Spring Boot JAR.
- Bundling offline JS/CSS renderer assets inside the git repository.

## Decisions

1. **Contract-First build-time packaging via `maven-resources-plugin` (`copy-resources`)**
   - *Choice:* Add `<stock.asyncapi.spec>${project.basedir}/../store-specs/contracts/stock/asyncapi.yaml</stock.asyncapi.spec>` in `store-stock/pom.xml` and configure a `maven-resources-plugin` execution in `generate-resources` (or `process-resources`) to copy the parent directory's `asyncapi.yaml` (or use `maven-antrun-plugin` / `copy-resources` filtering for `${stock.asyncapi.spec}`) into `${project.build.outputDirectory}/static/asyncapi/asyncapi.yaml`.
   - *Note on `copy-resources` with a single file path property:* Because `maven-resources-plugin` expects a `<directory>` + `<includes>`, we can define `<stock.asyncapi.dir>${project.basedir}/../store-specs/contracts/stock</stock.asyncapi.dir>` and `<stock.asyncapi.file>asyncapi.yaml</stock.asyncapi.file>`, or use `maven-antrun-plugin` `<copy file="${stock.asyncapi.spec}" tofile="${project.build.outputDirectory}/static/asyncapi/asyncapi.yaml"/>` so `-Dstock.asyncapi.spec=/custom/path/asyncapi.yaml` works with a single file-path property identical to `-Dstock.openapi.spec`. Using `maven-antrun-plugin` (or `copy-resources` with exact file) guarantees exact single-property override parity with `-Dstock.openapi.spec`.
   - *Alternative considered:* Springwolf (`springwolf-kafka` + `springwolf-ui`) — rejected because it derives AsyncAPI from Java annotations rather than rendering the authoritative `store-specs/contracts/stock/asyncapi.yaml` contract.

2. **Lightweight CDN-hosted `@asyncapi/web-component` in `static/asyncapi-ui.html`**
   - *Choice:* Place `src/main/resources/static/asyncapi-ui.html` loading `@asyncapi/web-component` (web component JS + default CSS from jsDelivr/unpkg) and pointing `<asyncapi-component schemaUrl="/asyncapi/asyncapi.yaml">` at the locally served contract.
   - *Rationale:* Zero extra Maven or Node.js dependencies, fast builds, clean repository without megabytes of vendored JS bundles.

3. **Database, Concurrency, and RFC 9457 Error Handling**
   - *Flyway schema migrations:* None required — this change adds only static web documentation resources and does not alter `stock_lines` or `stock_operations`.
   - *Database constraints & concurrency:* Unchanged (`UNIQUE NULLS NOT DISTINCT`, `BigDecimal`, Kafka partitioning by `productId`, and `PENDING` idempotency remain untouched).
   - *RFC 9457 `ProblemDetail` error mapping:* Unchanged; `GlobalExceptionHandler` continues returning `application/problem+json` for `400`, `404`, and `503` API errors. Static resources are served directly by Spring Boot's default `ResourceHttpRequestHandler` under `/asyncapi-ui.html` and `/asyncapi/asyncapi.yaml` without colliding with `/api/v1/**`, `/swagger-ui/**`, or `/actuator/**`.

4. **Verification Strategy (Testcontainers)**
   - Extend `StockServiceEndToEndIntegrationTest` (running with `@SpringBootTest`, `MockMvc`, and Testcontainers PostgreSQL 16 + Kafka) to assert:
     - `GET /asyncapi/asyncapi.yaml` returns `200 OK` and contains `asyncapi: 2.6.0` and `stock.movements`.
     - `GET /asyncapi-ui.html` returns `200 OK` and references `/asyncapi/asyncapi.yaml`.
   - Re-run `WorkerProfileStartupIntegrationTest` to confirm `spring.profiles.active=worker` still starts cleanly with `web-application-type: none`.

## Risks / Trade-offs

- **[Browser requires internet access for CDN assets]** → Mitigation: `GET /asyncapi/asyncapi.yaml` still works 100% offline, and if air-gapped browser viewing is ever needed later, the JS/CSS assets can be vendored into `static/asyncapi/` without changing URLs or specs.
- **[Missing sibling `store-specs` checkout during build]** → Mitigation: Same build-time contract as `-Dstock.openapi.spec`; CI or standalone builds can pass `-Dstock.asyncapi.spec=/path/to/asyncapi.yaml`.
