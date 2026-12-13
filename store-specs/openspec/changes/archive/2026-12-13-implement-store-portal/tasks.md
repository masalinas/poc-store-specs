# Tasks

## 1. Project Scaffolding, OpenAPI Typegen & Vite Proxy

- [x] 1.1 [store-portal] Initialize React 19 + TypeScript + Vite 6 + Tailwind CSS v4 + Vitest/Testing Library project (`package.json`, `tsconfig.json`, `vite.config.ts` with port `5173` and proxy rules `/api/v1/products -> :8080` and `/api/v1/stock -> :8081`, `index.html`, `.gitignore`, `src/index.css`, `src/test/setup.ts`); configure `npm run generate:api` using `openapi-typescript` against `../store-specs/contracts/{product,stock}/openapi.yaml` and verify `npm install && npm run generate:api` generates `src/generated/product-api.d.ts` and `src/generated/stock-api.d.ts` cleanly.

## 2. Typed API Clients & RFC 9457 Error Handling

- [x] 2.1 [store-portal] Implement `src/api/httpClient.ts` (`ApiProblemError`, JSON and `204 No Content` handling, RFC 9457 `ProblemDetail` parsing for `400`/`404`/`409`/`503`), `src/api/productsApi.ts` (`listProducts`, `getProductById`, `createProduct`, `updateProduct`, `deleteProduct`), and `src/api/stockApi.ts` (`listStock`, `addStock`, `removeStock`, `getOperationStatus`, and cancellable `pollOperationStatus` helper); verify all status codes, `ProblemDetail` parsing, and polling termination (`COMPLETED`, `FAILED`, `404`, timeout) with Vitest unit tests (`httpClient.test.ts`, `stockApi.test.ts`).

## 3. Shared UI Components & Products Management View

- [x] 3.1 [store-portal] Implement shared UI components (`Pagination.tsx`, `StatusBadge.tsx`, `AlertBanner.tsx`) and the Products feature (`ProductsPage.tsx`, `ProductFormModal.tsx`) supporting `All / Active / Inactive` filter, pagination, product creation (`201`), editing (`200`), inline `400`/`409` `ProblemDetail` error feedback, soft-delete (`204`), and reactivation (`PUT` with `active: true`); verify filtering, pagination, CRUD, `409` duplicate-code handling, and soft-delete/reactivation with React Testing Library tests (`ProductsPage.test.tsx`).

## 4. Stock Management View & Asynchronous Operation Polling

- [x] 4.1 [store-portal] Implement the Stock feature (`StockPage.tsx`, `StockMovementModal.tsx`, `RecentOperationsPanel.tsx`) supporting product-enriched paginated stock listing, `productId`/`lot`/`expirationDate` filters, row-level quick `+ Add` / `- Remove` actions, active-product selector, `202 Accepted` submission + automatic status polling (`PENDING -> COMPLETED / FAILED`), exact-removal deletion notice, business error code display (`PRODUCT_NOT_FOUND`, `PRODUCT_INACTIVE`, `STOCK_NOT_FOUND`, `INSUFFICIENT_STOCK`), manual status refresh on timeout, and `503` retry banner; verify with React Testing Library tests (`StockPage.test.tsx`).

## 5. App Shell Integration & Full Build Verification

- [x] 5.1 [store-portal] Wire `App.tsx` and `main.tsx` with top-level navigation between `Products` and `Stock` views and verify `npm run generate:api && npm test && npm run build` passes with zero errors.
