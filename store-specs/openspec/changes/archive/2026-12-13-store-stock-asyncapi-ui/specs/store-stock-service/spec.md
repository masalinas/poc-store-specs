# Spec Delta

## ADDED Requirements

### Requirement: Contract-first AsyncAPI UI and specification endpoints
The `store-stock` service SHALL package the authoritative `contracts/stock/asyncapi.yaml` specification at build time using an overridable Maven property (`-Dstock.asyncapi.spec`, defaulting to `${project.basedir}/../store-specs/contracts/stock/asyncapi.yaml`) and expose both `GET /asyncapi/asyncapi.yaml` and `GET /asyncapi-ui.html` over HTTP in web-enabled profiles (`api` and default `api,worker`), while preserving `worker`-only non-web startup and existing RFC 9457 error handling.

#### Scenario: Raw AsyncAPI contract is served over HTTP
- **WHEN** a client requests `GET /asyncapi/asyncapi.yaml` against a running `store-stock` instance in default or `api` profile
- **THEN** the service returns `200 OK` containing the `asyncapi: 2.6.0` contract defining the `stock.movements` and `stock.movements.dlt` channels

#### Scenario: AsyncAPI UI HTML page is served over HTTP
- **WHEN** a client requests `GET /asyncapi-ui.html` against a running `store-stock` instance in default or `api` profile
- **THEN** the service returns `200 OK` with HTML referencing `/asyncapi/asyncapi.yaml` and the AsyncAPI web component renderer

#### Scenario: Existing RFC 9457 error handling remains unchanged
- **WHEN** a client requests `GET /api/v1/stock/operations/{operationId}` for a non-existent UUID after enabling the AsyncAPI UI static resources
- **THEN** the service still returns `404 Not Found` with `Content-Type: application/problem+json` and a populated `ProblemDetail` body
