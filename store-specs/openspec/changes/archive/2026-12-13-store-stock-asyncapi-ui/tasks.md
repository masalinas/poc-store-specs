# Tasks

## 1. Contract Packaging and AsyncAPI UI

- [x] 1.1 [store-stock] Add overridable Maven property `<stock.asyncapi.spec>` (defaulting to `${project.basedir}/../store-specs/contracts/stock/asyncapi.yaml`) and configure Maven build-time copying to `${project.build.outputDirectory}/static/asyncapi/asyncapi.yaml`, verifying `mvn process-resources` outputs `target/classes/static/asyncapi/asyncapi.yaml`
- [x] 1.2 [store-stock] Create `src/main/resources/static/asyncapi-ui.html` mounting the CDN-hosted `@asyncapi/web-component` with `schemaUrl="/asyncapi/asyncapi.yaml"`, verifying the page is packaged into `target/classes/static/asyncapi-ui.html`

## 2. Automated Verification

- [x] 2.1 [store-stock] Add integration test coverage in `StockServiceEndToEndIntegrationTest` verifying `GET /asyncapi/asyncapi.yaml` (`200 OK`, contains `asyncapi: 2.6.0` and `stock.movements`), `GET /asyncapi-ui.html` (`200 OK`, references `/asyncapi/asyncapi.yaml`), and unchanged `404` RFC 9457 `ProblemDetail` behavior, then verify full `mvn test` passes (including `WorkerProfileStartupIntegrationTest`)
