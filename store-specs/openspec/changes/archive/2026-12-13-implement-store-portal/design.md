# Design

## Context

See `proposal.md` for motivation and scope. `store-portal` is a greenfield web application serving as the operator UI for the Store platform on local port `5173`. Neither `store-product` (`:8080`) nor `store-stock` (`:8081`) enables CORS headers, and both expose OpenAPI 3.0.3 contracts in `store-specs/contracts/`.

## Goals / Non-Goals

**Goals:**
- Deliver a responsive, clean English-language operator UI in React + TypeScript + Vite + Tailwind CSS for both Products (synchronous CRUD) and Stock (paginated product-enriched queries + asynchronous Kafka-backed `ADD`/`REMOVE` movements).
- Keep frontend types strictly aligned with `store-specs/contracts/{product,stock}/openapi.yaml` via `openapi-typescript`.
- Handle RFC 9457 `ProblemDetail` (`400`, `404`, `409`, `503`) consistently across all API calls.
- Provide deterministic unit and component verification using Vitest + React Testing Library without requiring live backend servers during `npm test`.

**Non-Goals:**
- Modifying `store-product` or `store-stock` (no backend CORS or endpoint changes).
- Adding authentication/authorization (not defined in the current platform contracts).
- Adding browser E2E frameworks (Playwright/Cypress) in this initial change.

## Decisions

### 1. Stack & Tooling
- **Decision**: React 19 + TypeScript + Vite 6 + Tailwind CSS v4 (via `@tailwindcss/vite`), tested with Vitest + `@testing-library/react` + `@testing-library/user-event` + `jsdom`.
- **Rationale**: Fast startup on port `5173`, native ESM/TypeScript support, minimal configuration overhead, and strong component testing ergonomics.
- **Alternative considered**: Vue 3 or Angular. Rejected in favor of React + TypeScript for lightweight setup and broad ecosystem alignment.

### 2. Contract-First Type Generation (`openapi-typescript`)
- **Decision**: Add `openapi-typescript` as a devDependency and configure `npm run generate:api` to generate:
  - `src/generated/product-api.d.ts` from `${PRODUCT_OPENAPI_SPEC:-../store-specs/contracts/product/openapi.yaml}`
  - `src/generated/stock-api.d.ts` from `${STOCK_OPENAPI_SPEC:-../store-specs/contracts/stock/openapi.yaml}`
- **Rationale**: Mirrors the backend contract-first codegen pattern; any schema change in `store-specs` surfaces immediately as a TypeScript compile error in `store-portal`.
- **Alternative considered**: Hand-written TypeScript interfaces. Rejected because they drift silently from the OpenAPI contracts.

### 3. Vite Dev Proxy vs. Backend CORS
- **Decision**: Configure `server.port = 5173` and `server.proxy` in `vite.config.ts`:
  - `/api/v1/products` -> `process.env.VITE_PRODUCT_API_TARGET || 'http://localhost:8080'`
  - `/api/v1/stock` -> `process.env.VITE_STOCK_API_TARGET || 'http://localhost:8081'`
  Frontend API modules call relative URLs (`/api/v1/products`, `/api/v1/stock`).
- **Rationale**: Eliminates CORS errors in local development with zero changes to `store-product` or `store-stock`, and matches production deployments behind a reverse proxy or API gateway.
- **Alternative considered**: Adding `@CrossOrigin` / `WebMvcConfigurer` CORS rules in both Spring Boot services. Rejected to keep scope strictly within `store-portal`.

### 4. Typed Fetch Client & RFC 9457 `ProblemDetail` Error Handling
- **Decision**: Build a thin `src/api/httpClient.ts` wrapper over `fetch` that:
  - Handles `204 No Content` without calling `response.json()`.
  - On non-2xx responses, attempts to parse `ProblemDetail` (`type`, `title`, `status`, `detail`, `instance`) and throws a typed `ApiProblemError(status, title, detail, instance)`.
  - Preserves response headers (e.g., `Location` on `202 Accepted`) when needed.
- **Rationale**: Gives every view uniform access to structured server error messages (`400`, `404`, `409`, `503`) without pulling in heavy HTTP client dependencies.

### 5. Asynchronous Stock Operation Polling & UI State
- **Decision**:
  - Submitting `POST /api/v1/stock/add` or `POST /api/v1/stock/remove` (`202 Accepted`) immediately adds an entry to `RecentOperationsPanel` with status `PENDING` and starts polling `GET /api/v1/stock/operations/{operationId}` every `500ms` (up to `30` attempts / `15s` timeout, cancellable on component unmount via `AbortController`).
  - When status transitions to `COMPLETED`, the Stock view automatically re-fetches the current stock page and displays a success banner (explicitly noting when `operationType === 'REMOVE' && stockId === null` that the stock line was removed completely).
  - When status transitions to `FAILED`, polling stops and the panel highlights `errorCode` (`PRODUCT_NOT_FOUND`, `PRODUCT_INACTIVE`, `STOCK_NOT_FOUND`, `INSUFFICIENT_STOCK`) and `errorDetail`.
  - The movement modal loads active products via `GET /api/v1/products?active=true&size=100` for a searchable/selectable product dropdown, while row-level `+ Add` and `- Remove` buttons pre-fill `(productId, lot, expirationDate)`.

### 6. Verification Strategy
- Unit tests (`src/api/__tests__/httpClient.test.ts`, `src/api/__tests__/stockApi.test.ts`): verify `200`/`201`/`202`/`204`, RFC 9457 `ProblemDetail` parsing (`400`/`404`/`409`/`503`), and polling termination on `COMPLETED`, `FAILED`, `404`, and timeout.
- Component tests (`src/features/products/__tests__/ProductsPage.test.tsx`, `src/features/stock/__tests__/StockPage.test.tsx`): verify product filtering, pagination, create/edit/409 error/soft-delete/reactivate flows, stock filtering, row quick-actions, async `202 -> PENDING -> COMPLETED/FAILED` UI updates, and `503` retry banner.
- Build check: `npm run generate:api && npm test && npm run build`.

## Risks / Trade-offs

- **[Active-product dropdown capped at first 100 active products]** -> `GET /api/v1/products?active=true&size=100` covers typical PoC catalogs cleanly. Mitigation: also allow entering a numeric `productId` directly or switching to paginated search if catalog size grows beyond 100.
- **[Polling timeout if Kafka worker is stopped locally]** -> Operations remain `PENDING` if `store-stock` worker is down. Mitigation: stop polling after 15s, keep the entry visible as `PENDING (timed out)`, and offer a manual **Refresh status** button on the operation item.
