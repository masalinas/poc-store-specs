# Store Platform — Spec-Driven & Agentic Development PoC (`poc-store-specs`)

Product catalog and inventory stock management platform built with a **Contract-First** and **Spec-Driven Development (SDD)** approach using **OpenSpec**, combining a centralized specification store (`store-specs`) with spec-free implementation repositories.

---

## 0. Project Scaffolding
```shell
# create parent folder
mkdir -p ~/git/poc-store-specs && cd ~/git/poc-store-specs

# create all microservices backend and frontend repos inside parent folder
mkdir store-product && mkdir store-stock && mkdir store-portal

# create store repo for specs inside parent folder
openspec store setup --no-init-git
? Store name: store-specs
? Where should this store live?: ~/git/poc-store-specs/store-specs

# initialize OpenSpec skills and commands inside repo store (unique agent working set)
cd store-specs
openspec init --tools antigravity

# create workset for all parent repos
openspec workset create poc-store-specs \
  --member ~/git/poc-store-specs/store-specs \
  --member product=~/git/poc-store-specs/store-product \
  --member stock=~/git/poc-store-specs/store-stock \
  --member portal=~/git/poc-store-specs/store-portal

# Configure project agent configurations
Inside `~/git/poc-store-specs/store-specs/openspec/config.yaml` define general context and rules for all microservices

schema: spec-driven
context: |
  Central specification store for the Store platform.
  Target repositories (spec-free):
  - store-product: Product catalog backend microservice (Spring Boot + PostgreSQL, local port 8080, PostgreSQL port 5432)
  - store-stock: Inventory and stock backend microservice (Spring Boot + PostgreSQL, local port 8081, PostgreSQL port 5433)
  - store-portal: Frontend web portal (local port 5173)

  Contracts & language:
  - API and event contracts live in `store-specs/contracts/<service>/` (`openapi.yaml`, `asyncapi.yaml`).
  - All source code, SQL migrations, configuration, comments, and tests must be written in English.

  Backend Java/Spring Boot conventions:
  - Stack: Java 21, Spring Boot 3.4.x, Maven, PostgreSQL 16, Flyway (`spring.jpa.hibernate.ddl-auto=validate`).
  - Package structure: `com.store.<service>` with layers `api`, `service`, `persistence`, and `mapper`.
  - Always use Lombok (`@RequiredArgsConstructor`, `@Getter`, `@Setter`, `@Builder`, etc.) wherever applicable to avoid boilerplate (avoid `@Data` on JPA `@Entity` classes; prefer `@Getter`, `@Setter`, `@NoArgsConstructor`, `@AllArgsConstructor`, `@Builder`).
  - DTO <-> Entity mapping: use MapStruct (`1.6.x`) with `componentModel = "spring"`, `unmappedTargetPolicy = ReportingPolicy.ERROR`, and `lombok-mapstruct-binding` configured in `maven-compiler-plugin` `<annotationProcessorPaths>` between `lombok` and `mapstruct-processor`.
  - Observability & health: include `spring-boot-starter-actuator` exposing `health` (with liveness/readiness probes) and `info` web endpoints.
  - Contract-first OpenAPI codegen: configure `openapi-generator-maven-plugin` (`useSpringBoot3=true`, `interfaceOnly=true`, `useTags=true`, `openApiNullable=false`, `skipDefaultInterface=true`) reading `${project.basedir}/../store-specs/contracts/<service>/openapi.yaml` via an overridable Maven property (`-D<service>.openapi.spec=...`).
  - Error handling: return RFC 9457 `ProblemDetail` (`application/problem+json`) via `@RestControllerAdvice` for `400`, `404`, and `409` responses.
  - Testing: unit tests with JUnit 5 + Mockito; integration tests with `@SpringBootTest` + `MockMvc` + Testcontainers PostgreSQL 16 (include `src/test/resources/docker-java.properties` with `api.version=1.44` for Docker Engine 29+ compatibility).

  Frontend (`store-portal`) conventions:
  - Consume backend APIs according to the OpenAPI contracts in `store-specs/contracts/`.
rules:
  proposal:
    - Explicitly identify which target repositories (store-product, store-stock, store-portal) each change affects.
  specs:
    - Include verifiable scenarios for both success responses (`200`/`201`/`204`) and RFC 9457 error responses (`400`/`404`/`409`).
  design:
    - Document Flyway schema migrations, database constraint/concurrency handling, RFC 9457 ProblemDetail error mapping, and Testcontainers verification strategy for backend changes.
  tasks:
    - Prefix tasks with the target repository name (e.g., [store-product], [store-stock], [store-portal]).

# execute agent antigravity inside store repo and start coding
agy

# start openspec ui inside store repo
npx openspecui@16
```

## 1. Project Structure
```text
poc-store-microservice-specs/
├── store-specs/        # Central OpenSpec store (specs, changes, archive, config.yaml, and OpenAPI/AsyncAPI contracts)
├── store-product/      # Product catalog microservice (Spring Boot + PostgreSQL :5432, HTTP :8080)
├── store-stock/        # Asynchronous inventory microservice (Spring Boot + PostgreSQL :5433 + Kafka :9092, HTTP :8081)
└── store-portal/       # Operator web portal (React + TypeScript + Vite :5173)
```

---

## 2. System Architecture

```text
                       HTTP (:5173)
              +-----------------------------+
              |        store-portal         |
              |  React 19 + TS + Vite 6     |
              |  - Products (sync CRUD)     |
              |  - Stock (async polling)    |
              +------+---------------+------+
                     | Vite proxy    | Vite proxy
       /api/v1/products              | /api/v1/stock
                     v               v
      +--------------------+   +---------------------------+
      |   store-product    |   |      store-stock (api)    |
      |   HTTP :8080       |<--|   HTTP :8081              |
      |   Spring Boot 3.4  |   |   - POST /add, /remove    |
      +---------+----------+   |     -> 202 + operationId  |
                |              |   - GET /operations/{id}  |
                v              |   - GET /stock (enriched) |
      +--------------------+   +------+------------+-------+
      |  PostgreSQL 16     |          |            |
      |  (:5432)           |  PENDING |            | publish (key=productId)
      |  - products        |          v            v
      +--------------------+   +-------------+  +------------------------+
                               | PostgreSQL  |  |  Apache Kafka (:9092)  |
                               | 16 (:5433)  |  |  - stock.movements     |
                               | - stock_    |  |  - stock.movements.dlt |
                               |   lines     |  +-----------+------------+
                               | - stock_    |              | consume
                               |   operations|              | (store-stock-workers)
                               +------^------+              v
                                      |          +------------------------+
                                      +----------|  store-stock (worker)  |
                                      mutate +   |  - PENDING idempotency |
                                      COMPLETED/ |  - validates active in |
                                      FAILED     |    store-product       |
                                                 +------------------------+
```

### Key Architectural Principles

- **End-to-End Contract-First**:
  - `store-specs/contracts/product/openapi.yaml` (OpenAPI 3.0.3)
  - `store-specs/contracts/stock/openapi.yaml` (OpenAPI 3.0.3)
  - `store-specs/contracts/stock/asyncapi.yaml` (AsyncAPI 2.6.0)
  - Java microservices generate server interfaces and DTOs at build time via `openapi-generator-maven-plugin`.
  - The web portal generates strict TypeScript types directly from the same contracts via `openapi-typescript`.
- **Stock Consistency & Concurrency**:
  - `ADD` and `REMOVE` commands are partitioned in Kafka by `productId`, guaranteeing strict per-product ordering.
  - Exact composite tuple uniqueness on `(product_id, lot, expiration_date)` where `NULL == NULL` is enforced atomically in PostgreSQL 16 using `UNIQUE NULLS NOT DISTINCT`.
  - Quantities are persisted as `NUMERIC(18, 4)` and processed with `BigDecimal` in the domain layer to prevent floating-point drift when exact-match removals delete a stock line.
  - Worker idempotency under Kafka *at-least-once* delivery is enforced by checking `stock_operations.status == PENDING` inside the same database transaction.
  - Clear separation of error types: business failures (`PRODUCT_NOT_FOUND`, `PRODUCT_INACTIVE`, `STOCK_NOT_FOUND`, `INSUFFICIENT_STOCK`) are recorded in `stock_operations` as `FAILED` and never sent to the DLT; deserialization failures and exhausted technical retries are routed to `stock.movements.dlt`.
- **Independent Profile Scaling (`store-stock`)**:
  - By default (`spring.profiles.default: api,worker`), both roles run together for seamless local development and testing.
  - Deployments can scale roles independently with `--spring.profiles.active=api` (HTTP + Kafka producer only) or `--spring.profiles.active=worker` (Kafka consumer only, with `spring.main.web-application-type: none` activated via `on-profile: "worker & !api"`).
- **Standardized HTTP Error Handling**:
  - All `4xx`/`5xx` HTTP errors return **RFC 9457 `ProblemDetail`** (`application/problem+json`), uniformly parsed and rendered by `store-portal`.
- **Observability, Swagger UI & AsyncAPI UI**:
  - Both backend services expose Spring Boot Actuator (`/actuator/health` with PostgreSQL status, `/actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/info`) and interactive **Swagger UI** (`/swagger-ui.html`, `/v3/api-docs`) via `springdoc-openapi-starter-webmvc-ui`.
  - `store-stock` also packages `contracts/stock/asyncapi.yaml` at build time (`-Dstock.asyncapi.spec=...`) and exposes a Contract-First **AsyncAPI UI** at `/asyncapi-ui.html` (and raw YAML at `/asyncapi/asyncapi.yaml`) via `@asyncapi/web-component`.
- **Technical Architecture Manual**:
  - A full A4 technical PDF with clickable internal TOC and sidebar PDF outlines is maintained in `store-specs/docs/doc-tech.pdf` (regenerable via `uv run --with pypdf python3 store-specs/docs/generate_tech_pdf.py`).

---

## 3. Tech Stack

| Layer | Repository | Core Technologies |
|---|---|---|
| **Specs & Contracts** | `store-specs` | OpenSpec (`spec-driven`), OpenAPI 3.0.3, AsyncAPI 2.6.0 |
| **Products Backend** | `store-product` | Java 21, Spring Boot 3.4.5, Maven, Spring Data JPA, PostgreSQL 16, Flyway (`ddl-auto=validate`), OpenAPI Generator 7.12, Springdoc Swagger UI 2.8.6, MapStruct 1.6.3 + Lombok, Spring Boot Actuator, JUnit 5, Mockito, Testcontainers |
| **Stock Backend** | `store-stock` | Java 21, Spring Boot 3.4.5, Maven, Spring Data JPA, Spring Kafka, Spring `RestClient`, PostgreSQL 16, Apache Kafka KRaft, Flyway, OpenAPI Generator 7.12, Springdoc Swagger UI 2.8.6, AsyncAPI Web Component UI, MapStruct 1.6.3 + Lombok, Spring Boot Actuator, JUnit 5, Mockito, Testcontainers (PostgreSQL + Kafka), WireMock, Awaitility |
| **Web Portal** | `store-portal` | React 19, TypeScript 5.7, Vite 6 (dev proxy), Tailwind CSS v4, `openapi-typescript`, Vitest 3, React Testing Library, jsdom |

---

## 4. Agentic Development Architecture (OpenSpec)

This project was designed and built using a **spec-driven agentic workflow** powered by **OpenSpec**, deliberately separating durable system specifications from implementation repositories:

### 4.1 Centralized Store + Spec-Free Target Repositories

- **`store-specs`** acts as the registered standalone store (`--store store-specs`) and single source of truth:
  - `openspec/config.yaml`: global architectural context and per-artifact rules (`proposal`, `specs`, `design`, `tasks`) automatically loaded by the agent before planning or implementing.
  - `openspec/specs/`: durable system capability specifications (`product-catalog-api`, `stock-inventory-api`, `store-product-service`, `store-stock-service`, `store-portal-web`).
  - `openspec/changes/`: active changes in flight.
  - `openspec/changes/archive/`: complete historical record of proposals, designs, and tasks already delivered.
- **`store-product`**, **`store-stock`**, and **`store-portal`** remain spec-free, avoiding duplicated documentation and enabling cross-repository changes orchestrated from a single store.

### 4.2 Agentic Lifecycle per Change

Every feature or refactoring follows four explicit phases with strict responsibility boundaries:

```text
  1. /openspec-explore          2. /openspec-propose
  (Think, inspect codebase,     (Generate planning artifacts;
   evaluate trade-offs;          editing project code is
   zero code changes)            strictly forbidden)
           |                              |
           v                              v
  +------------------+          +-------------------+
  | Confirmed        | -------> | proposal.md       |
  | decisions        |          | specs/.../spec.md |
  +------------------+          | design.md         |
                                | tasks.md          |
                                +---------+---------+
                                          |
                                          v
  4. /openspec-archive-change   3. /openspec-apply-change
  (Sync delta specs into        (Execute tasks.md step by
   main specs + validate         step with real verification
   --strict + archive)           and check off [x] tasks)
           ^                              |
           |                              v
  +------------------+          +-------------------+
  | Updated main     | <------- | Code + Passing    |
  | specifications   |          | Test Suites       |
  +------------------+          +-------------------+
```

### 4.3 Core Properties of the Agentic Workflow

1. **Planning vs. Execution Boundary**: `explore` and `propose` enforce a strict planning-only boundary, ensuring architectural decisions (such as `UNIQUE NULLS NOT DISTINCT`, `BigDecimal` precision, Vite proxy vs. CORS, or Lombok + MapStruct processor ordering) are agreed upon before any code is written.
2. **Per-Task Traceability & Verification**: every task in `tasks.md` is prefixed with its target repository (`[store-product]`, `[store-stock]`, `[store-portal]`, `[store-specs]`) and carries an explicit verification check (unit tests, Testcontainers, `vitest`, `tsc`/`vite build`).
3. **Continuous Evolution of Conventions**: when a new platform standard is adopted (e.g., MapStruct + Spring Boot Actuator), updating `store-specs/openspec/config.yaml` and the service specs ensures all subsequent changes automatically inherit those conventions.
4. **Delta Spec Sync on Archive**: each change authors only its behavioral delta (`ADDED`/`MODIFIED`/`REMOVED`) and, upon archiving, merges and validates it with `openspec validate --strict` against the durable main specifications.

---

## 5. Local Quickstart

### 1. Start Infrastructure (PostgreSQL + Kafka)

```bash
# Database for store-product (port 5432)
docker compose -f store-product/docker-compose.yml up -d

# Database (port 5433) + Kafka KRaft (port 9092) for store-stock
docker compose -f store-stock/docker-compose.yml up -d
```

### 2. Run Backend Microservices

```bash
# store-product (http://localhost:8080, Swagger UI: /swagger-ui.html, health: /actuator/health)
mvn -f store-product/pom.xml spring-boot:run

# store-stock (http://localhost:8081, Swagger UI: /swagger-ui.html, AsyncAPI UI: /asyncapi-ui.html)
mvn -f store-stock/pom.xml spring-boot:run
```

### 3. Run the Web Portal

```bash
cd store-portal
npm install
npm run generate:api
npm run dev
# Available at http://localhost:5173
```

### 4. Run Test Suites

```bash
mvn -f store-product/pom.xml test
mvn -f store-stock/pom.xml test
npm --prefix store-portal test && npm --prefix store-portal run build
```

## 5 Some captures
Product Swagger UI API Documentation
![Product API Documentation](./store-specs/docs/images/product-api-documentation.png)

Stock Swagger UI API Documentation
![Stock API Documentation](./store-specs/docs/images/stock-api-documentation.png)

Stock Swagger UI Async API Documentation
![Stock Async API Documentation](./store-specs/docs/images/stock-async-api-documentation.png)

Specs Management UI
![Specs Management UI](./store-specs/docs/images/specs-management-ui.png)

Store Portal
![Store Portal](./store-specs/docs/images/store-portal.png)