# Spec Delta

## ADDED Requirements

### Requirement: Operational health endpoints via Spring Boot Actuator
The `store-stock` service SHALL expose Spring Boot Actuator `health` (including liveness and readiness probes with health details) and `info` web endpoints over HTTP in web-enabled profiles (`api` and default `api,worker`) while preserving non-web startup for `worker`-only deployments and existing RFC 9457 error handling.

#### Scenario: Health endpoint reports UP with database component
- **WHEN** a client requests `GET /actuator/health` against a running `store-stock` instance in default or `api` profile connected to PostgreSQL
- **THEN** the service returns `200 OK` with `status: "UP"` and `components.db.status: "UP"`

#### Scenario: Liveness and readiness probes report UP
- **WHEN** a client requests `GET /actuator/health/liveness` and `GET /actuator/health/readiness`
- **THEN** both endpoints return `200 OK` with `status: "UP"`

#### Scenario: Existing stock error handling remains RFC 9457 compliant
- **WHEN** a client requests `GET /api/v1/stock/operations/{operationId}` for an unknown UUID after enabling Actuator and MapStruct
- **THEN** the service still returns `404 Not Found` with `Content-Type: application/problem+json` and a populated `ProblemDetail` body
