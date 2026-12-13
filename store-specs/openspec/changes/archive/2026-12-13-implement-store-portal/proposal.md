# Proposal

## Why

Both backend microservices (`store-product` and `store-stock`) are implemented and verified against their OpenAPI contracts in `store-specs/contracts/`, but `store-portal` is currently empty. Building the web portal now gives operators a unified UI to manage catalog products synchronously and track asynchronous stock movements end-to-end.

## What Changes

- Bootstrap `store-portal` as a React + TypeScript + Vite web application (port `5173`) styled with Tailwind CSS and tested with Vitest + React Testing Library.
- Configure contract-first TypeScript type generation (`openapi-typescript`) via `npm run generate:api` reading `../store-specs/contracts/product/openapi.yaml` and `../store-specs/contracts/stock/openapi.yaml`.
- Configure Vite dev-server proxy rules (`/api/v1/products` -> `http://localhost:8080`, `/api/v1/stock` -> `http://localhost:8081`) so the portal communicates with both backends without requiring CORS changes in `store-product` or `store-stock`.
- Implement a typed HTTP client parsing RFC 9457 `ProblemDetail` (`application/problem+json`) error payloads into structured UI errors.
- Implement the **Products** management view: paginated listing with `All / Active / Inactive` filter, create/edit modal with inline validation and `400`/`409` duplicate-code error feedback, soft delete (`DELETE`), and reactivation (`PUT` with `active: true`).
- Implement the **Stock** management view: product-enriched paginated listing with `productId`, `lot`, and `expirationDate` filters, row-level quick `+ Add` / `- Remove` actions, movement modal with active-product selector, automatic polling of `GET /api/v1/stock/operations/{operationId}` (`PENDING` -> `COMPLETED` / `FAILED`), live recent-operations panel displaying business failure codes (`PRODUCT_NOT_FOUND`, `PRODUCT_INACTIVE`, `STOCK_NOT_FOUND`, `INSUFFICIENT_STOCK`), and `503` upstream-unavailable banner with retry.

## Capabilities

### New Capabilities
- `store-portal-web`: Contract-first React + TypeScript + Vite web portal for synchronous product catalog management and asynchronous stock movement tracking with RFC 9457 `ProblemDetail` handling and Vite backend proxying.

### Modified Capabilities
<!-- None. Existing backend contracts and services remain unchanged. -->

## Impact

- **Target repositories affected**:
  - `store-portal`: Full frontend application implementation (Vite/React/TypeScript scaffold, OpenAPI typegen, API clients, Products & Stock UI views, Vitest/Testing Library test suite).
  - `store-product`: Not modified (consumed via Vite proxy to `http://localhost:8080/api/v1/products`).
  - `store-stock`: Not modified (consumed via Vite proxy to `http://localhost:8081/api/v1/stock`).
- **Dependencies & Runtime**: Requires Node.js 22+ and npm; expects `store-product` (`:8080`) and `store-stock` (`:8081`) running during local end-to-end use.
