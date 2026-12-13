# store-portal-web Specification

## Purpose

Defines the contract-first build, backend API proxying, RFC 9457 error handling, product catalog CRUD UI, and asynchronous stock management UX of the `store-portal` frontend web application.

## Requirements

### Requirement: Contract-first OpenAPI TypeScript generation
The `store-portal` build SHALL generate TypeScript definitions from `../store-specs/contracts/product/openapi.yaml` and `../store-specs/contracts/stock/openapi.yaml` via an npm script (`generate:api`) using overridable contract paths.

#### Scenario: Generate API types from sibling store-specs
- **WHEN** `npm run generate:api` runs with `store-specs` checked out alongside `store-portal`
- **THEN** TypeScript definition files for both Product and Stock OpenAPI contracts are generated without errors and type-check cleanly

### Requirement: Backend dev-server proxy without backend CORS changes
The `store-portal` Vite server SHALL run on port `5173` and proxy `/api/v1/products` requests to `http://localhost:8080` and `/api/v1/stock` requests to `http://localhost:8081` using configurable target environment variables.

#### Scenario: Relative API paths route to the corresponding backend service
- **WHEN** the browser requests `/api/v1/products` or `/api/v1/stock` from `http://localhost:5173`
- **THEN** the dev server forwards product calls to `store-product` (`:8080`) and stock calls to `store-stock` (`:8081`) without browser CORS errors

### Requirement: RFC 9457 ProblemDetail error parsing and display
The `store-portal` HTTP client SHALL parse `application/problem+json` responses (`400`, `404`, `409`, `503`) into structured error objects and display their `title` and `detail` messages in the UI.

#### Scenario: Duplicate product code 409 error displayed in form
- **WHEN** `POST /api/v1/products` or `PUT /api/v1/products/{productId}` returns `409 Conflict` with `application/problem+json` `ProblemDetail`
- **THEN** the product form remains open and displays the server's `detail` message inline

#### Scenario: Upstream service unavailable 503 error displayed with retry
- **WHEN** `GET /api/v1/stock` returns `503 Service Unavailable` with `ProblemDetail`
- **THEN** the Stock view displays an error banner with the `detail` message and a retry action

### Requirement: Synchronous product catalog management UI
The `store-portal` Products view SHALL support paginated listing (`200 OK`) with `All / Active / Inactive` filtering, creating products (`201 Created`), editing products (`200 OK`), soft-deleting active products (`204 No Content`), and reactivating inactive products (`200 OK`).

#### Scenario: Filter and paginate product catalog
- **WHEN** an operator selects the `Active` filter or changes page in the Products view
- **THEN** the portal calls `GET /api/v1/products` with the corresponding `active`, `page`, and `size` parameters and renders the returned `ProductPage`

#### Scenario: Create, soft-delete, and reactivate a product
- **WHEN** an operator submits a valid new product, clicks Deactivate on an active row, and clicks Reactivate on an inactive row
- **THEN** the portal executes `POST` (`201`), `DELETE` (`204`), and `PUT` with `active: true` (`200`) and refreshes the product list after each operation

#### Scenario: Validation failure on invalid product input
- **WHEN** `POST /api/v1/products` returns `400 Bad Request` (`ProblemDetail`) or client validation fails for empty code/description
- **THEN** the portal blocks submission or displays the `400` `ProblemDetail` validation message without losing form input

### Requirement: Product-enriched stock listing and filtering
The `store-portal` Stock view SHALL display a paginated table of product-enriched stock lines from `GET /api/v1/stock` (`200 OK`) with optional filters for `productId`, `lot`, and `expirationDate`, plus row-level `+ Add` and `- Remove` quick actions.

#### Scenario: Filter stock lines by lot and expiration date
- **WHEN** an operator enters a `lot` and `expirationDate` filter and applies it
- **THEN** the portal queries `GET /api/v1/stock` with those query parameters and renders each matching `StockItem` with its nested `product.code`, `product.description`, `quantity`, `lot`, and `expirationDate`

### Requirement: Asynchronous stock movement submission and status polling
The `store-portal` Stock view SHALL submit `POST /api/v1/stock/add` and `POST /api/v1/stock/remove` (`202 Accepted`), record the operation in a Recent Operations panel as `PENDING`, poll `GET /api/v1/stock/operations/{operationId}` until `COMPLETED` or `FAILED`, and refresh stock lines upon completion.

#### Scenario: Stock movement completes asynchronously
- **WHEN** an operator submits a valid stock addition or removal and the backend returns `202 Accepted` followed by `COMPLETED` on polling
- **THEN** the Recent Operations panel transitions from `PENDING` to `COMPLETED`, notifies the user (noting row deletion when `REMOVE` returns `stockId: null`), and refreshes the stock table

#### Scenario: Stock movement fails with business error code
- **WHEN** polling `GET /api/v1/stock/operations/{operationId}` returns `200 OK` with `status: "FAILED"` and an `errorCode` (`PRODUCT_NOT_FOUND`, `PRODUCT_INACTIVE`, `STOCK_NOT_FOUND`, or `INSUFFICIENT_STOCK`)
- **THEN** the Recent Operations panel marks the operation `FAILED` and displays both `errorCode` and `errorDetail`

#### Scenario: Operation status lookup returns 404
- **WHEN** `GET /api/v1/stock/operations/{operationId}` returns `404 Not Found` (`ProblemDetail`)
- **THEN** polling stops and the portal surfaces the `404` `ProblemDetail` error message to the user

### Requirement: English-only codebase and automated frontend verification
All source files, configuration, UI copy, and tests in `store-portal` SHALL be written in English, and the Vitest + React Testing Library test suite SHALL pass covering HTTP error parsing, Products CRUD, Stock filtering, and asynchronous operation polling.

#### Scenario: Build and test suite pass
- **WHEN** `npm test` and `npm run build` run in `store-portal`
- **THEN** all unit and component tests pass and the production bundle builds without TypeScript or Vite errors
