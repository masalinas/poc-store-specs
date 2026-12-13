# Tasks

## 1. Product OpenAPI Contract Definition

- [x] 1.1 [store-specs] Create `contracts/product/openapi.yaml` with OpenAPI 3.0.3 metadata (`info`, `servers`, `tags`) and English-only comments/descriptions, and verify the file exists and parses as valid YAML
- [x] 1.2 [store-specs] Define component schemas (`Product`, `CreateProductRequest`, `UpdateProductRequest`, `ProductPage`, `ProblemDetail`) with field types, lengths (`code` 1..50, `description` 1..255), `active` default `true`, and examples, and verify all schema references resolve cleanly
- [x] 1.3 [store-specs] Define `/api/v1/products` (`GET` paginated with `page`, `size`, optional `active`; `POST` returning `201`, `400`, `409`) and `/api/v1/products/{productId}` (`GET` returning `200`, `404`; `PUT` returning `200`, `400`, `404`, `409`; `DELETE` soft delete returning `204`, `404`) with `application/problem+json` error responses, and verify every endpoint matches `specs/product-catalog-api/spec.md`

## 2. Contract Validation

- [x] 2.1 [store-specs] Validate `contracts/product/openapi.yaml` against the OpenAPI 3.0.3 specification (YAML syntax, `$ref` integrity, required fields, status codes, and English-only text) and confirm zero validation errors
