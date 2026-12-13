# Proposal

## Why

While `store-stock` already exposes interactive REST documentation via Swagger UI (`/swagger-ui.html`), developers and operators have no built-in web view to inspect its asynchronous Kafka messaging contract (`contracts/stock/asyncapi.yaml`) directly from the running microservice. Embedding a contract-first AsyncAPI UI served directly from `store-stock` gives immediate browser access to the `stock.movements` and `stock.movements.dlt` channels, message schemas, and Kafka bindings without duplicating contract metadata in Java annotations.

## What Changes

- Configure `store-stock/pom.xml` with an overridable Maven property (`-Dstock.asyncapi.spec`, defaulting to `${project.basedir}/../store-specs/contracts/stock/asyncapi.yaml`) that copies the authoritative AsyncAPI 2.6.0 contract into `target/classes/static/asyncapi/asyncapi.yaml` during the build.
- Add a lightweight static HTML page (`src/main/resources/static/asyncapi-ui.html`) that loads the official `@asyncapi/web-component` via CDN and renders `/asyncapi/asyncapi.yaml`.
- Expose `GET /asyncapi-ui.html` and `GET /asyncapi/asyncapi.yaml` in web-enabled Spring profiles (`api` and default `api,worker`), while preserving non-web startup for `worker`-only deployments (`spring.profiles.active=worker`).
- Add automated integration test coverage verifying both AsyncAPI endpoints alongside existing REST, Swagger UI, Actuator, and RFC 9457 error behavior.

## Capabilities

### New Capabilities

_(None — extends the existing `store-stock-service` capability.)_

### Modified Capabilities

- `store-stock-service`: Add contract-first AsyncAPI UI and raw AsyncAPI YAML serving over HTTP in web-enabled profiles, with Maven build-time contract packaging via `-Dstock.asyncapi.spec`.

## Impact

- **Affected repositories:**
  - **`store-stock`**: `pom.xml` (resource copy configuration + `stock.asyncapi.spec` property), `src/main/resources/static/asyncapi-ui.html`, and integration tests in `StockServiceEndToEndIntegrationTest`.
  - **`store-specs`**: Delta spec for `store-stock-service` (and optional follow-up regeneration of `docs/doc-tech.pdf` once implemented).
  - **`store-product`** and **`store-portal`**: Not affected.
- **Dependencies:** Zero new Maven or Node.js build dependencies; browser loads `@asyncapi/web-component` from CDN.
- **Compatibility:** Non-breaking; existing `/api/v1/stock/**`, `/swagger-ui.html`, `/actuator/**`, and `worker`-only non-web profile behavior remain unchanged.
