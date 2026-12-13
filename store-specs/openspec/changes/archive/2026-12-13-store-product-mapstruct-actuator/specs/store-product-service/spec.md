# Spec Delta

## ADDED Requirements

### Requirement: Operational health endpoints via Spring Boot Actuator
The `store-product` service SHALL expose Spring Boot Actuator `health` (including liveness and readiness probes with health details) and `info` web endpoints over HTTP while keeping existing `/api/v1/products` success and RFC 9457 error behavior unchanged.

#### Scenario: Health endpoint reports UP with database component
- **WHEN** a client requests `GET /actuator/health` against a running `store-product` instance connected to PostgreSQL
- **THEN** the service returns `200 OK` with `status: "UP"` and `components.db.status: "UP"`

#### Scenario: Liveness and readiness probes report UP
- **WHEN** a client requests `GET /actuator/health/liveness` and `GET /actuator/health/readiness`
- **THEN** both endpoints return `200 OK` with `status: "UP"`

#### Scenario: Existing product error handling remains RFC 9457 compliant
- **WHEN** a client requests `GET /api/v1/products/{productId}` for an unknown ID after enabling Actuator and MapStruct
- **THEN** the service still returns `404 Not Found` with `Content-Type: application/problem+json` and a populated `ProblemDetail` body
