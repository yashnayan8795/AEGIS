# Aegis architecture decisions

Current status (2026-11-29): M1.3-A/B/C accepted for progression. C is integrated through PR #4 merge52493ac and the new baseline passed311 tests. D synthetic charge/full-refund execution is implemented, verified (396 reactor tests), pending user acceptance. D-019 is the current record; E and later remain unauthorized.

**Approved** means accepted baseline, not necessarily implemented capability. **Proposed** means pending user review; **Deferred** means intentionally unresolved. Current authorization permits M1.3-D synthetic charge and full-refund execution only. Leave changes uncommitted. Historical restrictions, branch descriptions and verification records below describe their dated checkpoints.

## D-001 — Research testbed and scope

**Status: Approved.** Four services: Checkout, Inventory, Payment Simulator, Notification. One SKU per purchase, fixed catalog pricing, one currency, synthetic payments, no user cancellation initially. Notifications are outside the critical purchase path.

The checkout system supplies an interpretable distributed workload. It is not an e-commerce product. A modular monolith would be simpler operationally but would not provide the same independent network failure boundaries. Additional services and commerce features are deferred until justified by research needs.

## D-002 — Durable orchestration and uncertainty

**Status: Approved.** Checkout owns persisted workflow progress and stable operation identities. Each service owns local transactions; no transaction spans a remote call. Timeouts retain explicit unresolved outcomes. Compensation and reconciliation persist until obligations are settled.

Successful payment after reservation expiry requires refund and reconciliation, without silent replacement reservation. Notifications use future durable delivery intent outside confirmation. Broker-based choreography and distributed transactions are deferred alternatives. The small persisted workflow requires more recovery reasoning but avoids unnecessary infrastructure.

## D-003 — Database topology

**Status: Approved.** One PostgreSQL server, separate databases and restricted roles per service, no cross-service access. This provides logical data ownership, not physical resource isolation. Shared server/host contention is an experimental limitation and possible common failure source.

**Deferred:** separate database instances for isolation experiments; server patch/image pins and exact provisioning privileges. Runtime roles must not inherit administrative access.

## D-004 — Workload classes and safety

**Status: Approved distinction; proposed concrete advisory endpoints.** Separate critical synchronous, degradable synchronous, and non-critical background traffic. Optional stock previews/summary enrichment are proposed degradable operations; they never authorize stock or payment decisions.

Recovery, compensation, and expiry remain correctness-critical even when executed in background workers. New unaccepted work can later be explicitly rejected; accepted mutations and unresolved effects must never be silently discarded. Admission control, shedding, concurrency limiting, and mitigation policies are deferred to Phase 3 onward. No policy may weaken business invariants.

## D-005 — Framework and managed testing baseline

**Status: Approved selection under user authorization to use a current stable Spring Boot release and managed testing dependencies.** Select Java 21 and Spring Boot **4.1.1** as the documentation version baseline. Use its managed testing stack rather than overriding it solely to keep JUnit 5. Official managed coordinates list JUnit Jupiter **6.0.3** and Testcontainers **2.0.5**.

Verified from official documentation on 2026-10-16:

- [Spring Boot system requirements](https://docs.spring.io/spring-boot/system-requirements.html) identifies 4.1.1 as stable, requires Java 17 or later through Java 26, and supports Maven 3.6.3 or later. Java 21 falls within that documented range.
- [Spring Boot managed dependency coordinates](https://docs.spring.io/spring-boot/appendix/dependency-versions/coordinates.html) lists the managed JUnit and Testcontainers versions above.

This supersedes the initial suggestion to retain JUnit 5 or use an older Boot line merely for that purpose. This is a documented compatibility decision, not a tested build: no Maven configuration exists and no dependencies have been resolved. These official URLs are moving references; retain the checked versions/date here and reverify stable availability, support, and coordinates before pinning implementation versions in M1.2. A changed baseline must be recorded explicitly.

**Approved direction:** Java/Spring backend, Maven multi-module build, PostgreSQL, eventual Docker Compose. **Proposed implementation strategy:** Boot parent/BOM management, centralized plugin versions, compiler release 21, Maven wrapper, pinned images, and no unjustified dependency overrides. Exact Maven/JDK distribution patches and PostgreSQL server version are deferred. Framework transitive requirements should be managed by Boot rather than pinned independently without cause.

## D-006 — Persistence and contract details

**Status: Approved.** Spring MVC, Spring JDBC for visible SQL/concurrency semantics, Flyway for service-owned migrations, and PostgreSQL integration testing with managed Testcontainers. Synchronous REST clients remain future M1.3 adapters. Essential dependencies should cover web, validation, JDBC, driver, migrations, and testing only when their milestone is authorized.

JPA is an alternative with useful mapping convenience but additional ORM behavior to learn. Begin with wire specifications/examples rather than a shared Java DTO library. Never share persistence entities or service implementations. Inventory catalog/price authority, INR integer minor units, UUID resource identities, `/api/v1`, OpenAPI 3.x, RFC 9457-style errors and no shared Java implementation library are approved. Contracts now define the wire details; remaining M1.3 operational algorithms require later review. See [ARCHITECTURE.md](ARCHITECTURE.md).

## D-007 — Scope and authorization gates

**Status: Approved.** Preserve all six phases and 25 milestone names in [ROADMAP.md](ROADMAP.md). M1.2 covers scaffolding/contracts/local persistence/validation/service tests; M1.3 covers orchestration/idempotency/compensation/reconciliation/concurrency/recovery; M1.4 covers Compose/end-to-end/restart/reproducibility.

Historical A authorization permitted the four OpenAPI contracts and updates to six existing documentation artifacts only, with no implementation. The user subsequently authorized B then C; see D-012. Each later checkpoint still requires explicit authorization.

## D-008 — Infrastructure restraint and future separation

**Status: Approved constraints.** Local operation without required cloud services; prefer free open-source tools. AWS requires separate explicit approval and verified free usage eligibility. Do not introduce paid APIs, managed cloud databases, or commercial monitoring dependencies.

**Deferred:** OpenTelemetry/Prometheus/Grafana (Phase 2), resilience libraries (Phase 3), policy/safety/action modules (Phase 4), offline Python/modeling and possible ONNX Runtime Java (Phase 5), React dashboard (M6.1). Kafka, Redis, Kubernetes, service meshes, native images, and virtual threads have no demonstrated initial requirement. Telemetry, policies, and inference must remain separate from business correctness.

## D-009 — Verification and research integrity

**Status: Approved.** Enforce stock conservation, concurrent reservation correctness, durable idempotency, duplicate charge prevention, explicit uncertainty, single reservation terminal outcome, compensation, and notification isolation. Future tests use real PostgreSQL for transaction behavior, controlled race synchronization, response suppression, crash points, and process restart at the appropriate milestone.

Predictive benefit is a hypothesis. No results or novelty are claimed. Compare baselines with identical safety rules, workloads, resources, and reported tuning opportunities. Future experimental protocols must address class-specific outcomes, rejected work, overhead, leakage, held-out scenarios, and uncertainty.

## Open decisions by review point

| Review point | Unresolved questions |
|---|---|
| M1.2-A user review | Review prepared contracts and documentation; authorize M1.2-B separately. |
| Before M1.2 implementation | Verify actual build and dependency resolution; pin exact toolchain/database image versions; choose catalog fixture values. JDBC, Inventory authority, INR, versioned paths and error format are accepted. Advisory endpoint remains deferred. |
| Before M1.3 implementation | Client key scope/retention; reservation duration; exact fresh-database-time/locking linearization implementation; workflow deadlines; retry budgets; worker claims; terminal failure/fencing semantics; manual attention policy. |
| Before isolation experiments | Separate PostgreSQL instances, resource budgets, shared-host limitations. |
| Before research evaluation | Workload mix, failure distributions, tuning protocol, metrics/denominators, statistical analysis, and generalization limits. |

No unresolved issue blocks preparation of the authorized documentation. Future feature approval must resolve its applicable questions before coding.

## D-010 - M1.2-A wire contracts and notification replay

**Status: Accepted M1.2-A design; historical preparation details below.** Four independently packaged applications; OpenAPI 3.1.0 wire documents in JSON under `contracts/`, without shared Java implementations. JSON is permitted by [OpenAPI 3.1.0](https://spec.openapis.org/oas/v3.1.0.html). Errors follow [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457.html) with Aegis `code`/`violations` extensions. Each operation labels its future implementation milestone and current not-implemented status.

M1.2 endpoint scope: catalog GET, purchase GET, payment GET, notification POST/GET. Checkout/Payment reads use test fixtures, not fictional production outcomes. Purchase submission, reservations, charge/refund execution, and recovery remain M1.3. Optional research advisory endpoints remain deferred.

Notification replay is explicitly brought into M1.2: 201 for new ID; 200 and original receipt for identical semantic payload; 409 without mutation for conflict. Enforce database uniqueness and compare committed semantic fields under concurrency. This supersedes the earlier review proposal to return 409 for every duplicate until M1.3. No separate deduplication/recovery table is necessary.

**Minimal persistence approved:** catalog, purchase query representation, payment query representation, notification receipt only. Future reservation/refund/recovery/outbox structures are documented separately, not implemented or migrated in M1.2. Database/role provisioning for manual development remains a prerequisite; tests use Testcontainers. Complete reproducible deployment is M1.4.

The Java 21/Boot 4.1.1 documentation baseline is accepted subject to actual build verification. Prior suggested Maven/PostgreSQL patch pins are candidates, not an installed or build-tested lock. No new version verification or build is claimed by this contract-only checkpoint.

## Historical M1.2-A verification record (2026-10-17)

No dedicated OpenAPI validator or Python JSON Schema/OpenAPI validation package is installed in the inspected environment. No dependency was installed. Standard-library structural checks are used for JSON parsing, local references, required properties, parameter coverage, response codes/media types, milestone labels, and contract examples, plus semantic review of replay and failure rules. These checks are partial and do not establish full OpenAPI/JSON Schema conformance. Run a dedicated OpenAPI 3.1 validator when tooling is available under a separately authorized checkpoint; report any limitations honestly. No application tests or builds have run.

Preparation checks executed on 2026-10-17: all four JSON documents parsed; 83 local references resolved; required-property declarations, unique operation IDs, path-parameter coverage, response codes/media types and Location headers checked; 65 embedded examples passed the limited checker; six invalid notification payload variants were rejected. Five operations are M1.2 scope and eight are M1.3 reserved, all marked not implemented. Notification 201/200 examples preserve the same original receipt. This is contract consistency evidence only, not runtime or concurrency verification.

Repository checks found exactly the ten authorized documentation/contract files. All local Markdown links resolved, fences/encoding checks passed, and six phase headings plus 25 milestone lines matched the supplied original roadmap in order. A full OpenAPI validator remains unavailable; build/runtime checks await later authorization.


## D-011 - Focused contract state and error refinement

Status: M1.2-A clarifications accepted for subsequent B/C progression; the following records the earlier contract-only refinement. It did not itself authorize implementation; D-012 records the later explicit authorization.

The Checkout contract now constrains valid state/step/knowledge/compensation/price combinations with oneOf/allOf and supplies valid fixtures. Payment decline is definitive, never a synonym for transport/processing failure. Refund FAILED is a definitive immutable no-refund outcome, not a retryable/unknown attempt; compensation remains outstanding. Reservation eligibility is strictly before expiry at fresh database time after contention waits, with terminal replay rules and no renewal. Detailed execution mechanisms remain M1.3.

All four contracts now define operation-specific business error codes and response-specific allowed status/code combinations. Positive int64 amounts, checked multiplication, and 400 MONETARY_OVERFLOW before mutation are explicit. Cross-resource evidence, historical transitions, monetary product equality and ordering between timestamps remain runtime invariants beyond schema-only validation.

The preceding verification counts describe the original preparation pass, not this refinement. Updated validation evidence is recorded below after execution. At that refinement checkpoint A was awaiting review and B approval was not inferred. Later explicit B/C authorization is recorded in D-012.

### Refinement verification results (2026-10-17)

- Dedicated OpenAPI 3.1 validator: unavailable; name/version/result not applicable. Python `openapi_spec_validator`, `jsonschema`, and `yaml` are absent. Local Node resolution found no Redocly CLI, Swagger Parser/CLI, Ajv or format package; the global npm package inventory is empty. No package was installed or downloaded.
- Actual checker: ad hoc Python standard-library structural/schema-subset checks running on Python 3.14.4, not a certified or complete OpenAPI validator. All four documents passed JSON parsing, 83 local reference resolutions, required-property checks, path parameter coverage, operation identity/milestone checks, response media/status/code constraints, and schema-subset example checks.
- 113 schema/media examples passed, 75 invalid-property/UUID/money/decline variants were rejected, and all 400 enumerated Checkout state/step/flag/price snapshots agreed with the documented matrix, including unpriced reservation cleanup. The checker exercises the used oneOf/allOf/if/then/const subset but does not establish full OpenAPI/JSON Schema conformance.
- Notification 201/200 examples preserve the same receipt. Representative monetary product and overflow boundary calculations passed; Inventory examples satisfy product equality and expiry ordering. These checks do not execute Java arithmetic or PostgreSQL behavior.
- Five M1.2 operations and eight M1.3-reserved operations remain not implemented. Local documentation links/fences and the six-phase/25-milestone roadmap checks passed. The repository still contains only ten documentation/contract files; this refinement changed only the four contracts, ARCHITECTURE.md, and DECISIONS.md.
- Full OpenAPI validation remains an explicit tooling limitation. Runtime evidence, actual database expiry serialization, concurrent replay, historical transitions, cross-service outcome proof, and checked arithmetic implementation require later authorized tests. No application source, POM/wrapper, migration, application test, dependency installation, service or database startup was performed.


## D-012 - Authorized B foundation and C Inventory implementation

The user explicitly authorized starting M1.2-B and then moving to M1.2-C on 2026-10-18, superseding the documentation-only restriction for these checkpoints. A is accepted for progression. The initial B reactor passed all four independent random-port HTTP startup tests and produced four executable JARs before C began. This is verification evidence, not fabricated retrospective user acceptance. C is now implemented and verified, pending user review; no D work has started.

### Build and dependencies

Java 21.0.10, Boot 4.1.1 and Maven 3.9.15 were actually used. The official Maven Wrapper 3.3.4 only-script launchers pin 3.9.15. Its distribution SHA-512 was compared with Maven Central, then the computed SHA-256 was pinned in wrapper properties; wrapper -version succeeded. Java release is 21; executable JAR classes have major version 65. Four service POMs inherit dependency/plugin management and have no implementation dependencies on each other. Inventory alone adds JDBC, Flyway/PostgreSQL, and PostgreSQL/Testcontainers/MVC test support; there is no JPA/Hibernate/shared business library.

Official compatibility was rechecked against [Boot requirements](https://docs.spring.io/spring-boot/system-requirements.html); wrapper generation/checksum behavior follows [Apache Maven Wrapper](https://maven.apache.org/tools/wrapper/). Flyway PostgreSQL integration follows [Boot database initialization guidance](https://docs.spring.io/spring-boot/how-to/data-initialization.html). Actual build resolution and tests now supplement the earlier documentation-only compatibility claim.

### Inventory behavior and storage

Only GET /api/v1/items/{sku} is implemented. SKU validation runs before parameterized JDBC lookup. The response has exactly sku, unitPriceMinor, currency, availableQuantity, observedAt. Missing/invalid SKU returns contract-compatible 404/400; storage-unavailable and unexpected errors are sanitized Problem Details with SERVICE_UNAVAILABLE/INTERNAL_ERROR. No reservation handlers exist. Contracts were preserved without changes; their implementation metadata is the historical review snapshot. README is the current capability inventory.

V1 creates one local catalog table: unique valid SKU, positive bigint price, INR currency, and nonnegative bigint available stock. Store available stock directly because no allocation/accounting behavior exists yet; introduce conservation/accounting and atomic conditional mutations in M1.3. A stock read and nonnegative constraint alone cannot prevent overselling. A separate opt-in local-profile repeatable migration inserts two deterministic synthetic catalog items without overwriting existing rows. Default schema migrations insert no fixture. Other service databases/schemas and completed-commerce records are untouched.

The controller handles HTTP representation, the application service validates input and resolves missing items, and the repository owns explicit parameterized SQL. Spring JDBC keeps SQL/transaction behavior visible; JPA's entity/context machinery is unnecessary here. Flyway versions schema changes and validates applied checksums; evolve with new migrations rather than editing applied ones. Database checks remain effective for every writer, not just this controller. M1.3 must add atomic allocation, terminal transition serialization, idempotency and race/recovery tests before stock mutations exist.

### Executed commands and results

Commands ran from D:\agies. Network/Docker access required execution outside the restricted sandbox. Necessary dependency resolution and Docker Desktop startup were performed under the authorized task; no paid service or Compose deployment was introduced.

1. `java -version`: PASS, Java 21.0.10. `docker version`: initially no engine; after starting installed Docker Desktop, PASS (Linux engine 29.3.1).
2. `mvn.cmd '-Dmaven.repo.local=D:/agies/.m2' -B verify`: initial foundation PASS, four startup tests and four JARs. Earlier unquoted PowerShell property invocation failed and was corrected; an initial sandbox download denial was resolved through approved network execution.
3. `mvn.cmd '-Dmaven.repo.local=D:/agies/.m2' -B org.apache.maven.plugins:maven-wrapper-plugin:3.3.4:wrapper '-Dmaven=3.9.15' '-Dtype=only-script'`: PASS. SHA verification and wrapper `-version`: PASS.
4. `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B verify`: first C run failed because PostgreSQL rejected JDBC's legacy host timezone Asia/Calcutta. Test JVMs now explicitly use UTC. Manual Inventory launch requires `java '-Duser.timezone=UTC' -jar ...` for portability with this image.
5. `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B -pl services/inventory-service -am test`: rerun had one assertion failure (incorrectly expected six response fields; contract specifies five). Corrected to assert the exact five names; other database/constraint/role tests passed.
6. `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B verify`: final PASS, all five reactor projects successful. 34 tests, zero failures/errors/skips: Inventory 31 (10 service, 6 MVC, 15 real-PostgreSQL/startup/API/migration/role cases), other applications 3 startup tests. Reports: `services/*/target/surefire-reports`; final log: `logs/final-build.log` (ignored build artifact).
7. Packaging inspection: PASS, four executable Boot JARs, correct Start-Class entries and Java 21 bytecode; Inventory migration packaged. Contract surface inspection: response component names match the contract, catalog mapping only, no inter-service implementation dependencies. Full OpenAPI validator remains unavailable; API assertions/static contract comparison are not full schema conformance certification.

PostgreSQL tests use 17.11 Testcontainers and separate owner/read-only runtime credentials. Flyway migrate/validate succeeds; invalid price/quantity/currency/SKU/null/duplicate rows are rejected. Runtime DDL and stock writes are denied; connection to a separate test service database is denied with SQLSTATE 42501. No H2 substitution or disabled-on-missing-Docker skip is used.

### Acceptance and limitations

B foundation and C endpoint/schema/fixture/tests/packaging are verified and ready for user review. Docker must be running for the database tests; first execution downloads dependencies/images. Manual local database/role provisioning remains a prerequisite, not a provided full deployment. UTC JVM configuration avoids the observed legacy timezone alias failure. Mockito emits a non-failing future-JDK dynamic-agent warning. No performance measurements or research conclusions are asserted.

Reserved for M1.3: reservation create/commit/release/expiry, stock allocation, workflow/payment idempotency, compensation, reconciliation, orchestration and service calls. No adaptive policy, fault injection, monitoring stack, AWS, or M1.2-D functionality was implemented.

### Source file inventory for B/C

Created root/build and service files (generated caches, logs and target artifacts excluded):

```text
pom.xml
.gitignore
mvnw
mvnw.cmd
.mvn/wrapper/maven-wrapper.properties
services/checkout-service/pom.xml
services/checkout-service/src/main/java/io/aegis/checkout/CheckoutApplication.java
services/checkout-service/src/main/resources/application.properties
services/checkout-service/src/test/java/io/aegis/checkout/CheckoutApplicationTest.java
services/inventory-service/pom.xml
services/inventory-service/src/main/java/io/aegis/inventory/api/CatalogController.java
services/inventory-service/src/main/java/io/aegis/inventory/api/CatalogErrors.java
services/inventory-service/src/main/java/io/aegis/inventory/api/CatalogResponse.java
services/inventory-service/src/main/java/io/aegis/inventory/application/CatalogService.java
services/inventory-service/src/main/java/io/aegis/inventory/application/InvalidSkuException.java
services/inventory-service/src/main/java/io/aegis/inventory/application/ItemNotFoundException.java
services/inventory-service/src/main/java/io/aegis/inventory/config/TimeConfiguration.java
services/inventory-service/src/main/java/io/aegis/inventory/domain/CatalogItem.java
services/inventory-service/src/main/java/io/aegis/inventory/infrastructure/persistence/CatalogRepository.java
services/inventory-service/src/main/java/io/aegis/inventory/InventoryApplication.java
services/inventory-service/src/main/resources/application-local.properties
services/inventory-service/src/main/resources/application.properties
services/inventory-service/src/main/resources/db/local/R__synthetic_catalog.sql
services/inventory-service/src/main/resources/db/migration/V1__create_catalog_item.sql
services/inventory-service/src/test/java/io/aegis/inventory/api/CatalogControllerTest.java
services/inventory-service/src/test/java/io/aegis/inventory/application/CatalogServiceTest.java
services/inventory-service/src/test/java/io/aegis/inventory/InventoryApplicationTest.java
services/notification-service/pom.xml
services/notification-service/src/main/java/io/aegis/notification/NotificationApplication.java
services/notification-service/src/main/resources/application.properties
services/notification-service/src/test/java/io/aegis/notification/NotificationApplicationTest.java
services/payment-simulator/pom.xml
services/payment-simulator/src/main/java/io/aegis/payment/PaymentApplication.java
services/payment-simulator/src/main/resources/application.properties
services/payment-simulator/src/test/java/io/aegis/payment/PaymentApplicationTest.java
```

Modified existing documentation: README.md, AGENTS.md, docs/PROJECT_SPEC.md, docs/ARCHITECTURE.md, docs/ROADMAP.md, docs/DECISIONS.md. No contract files were changed.


## D-013 - M1.2-D Payment queries and durable Notification receipts

**Status: accepted for progression by subsequent E authorization.** The following is the historical D implementation report. The user explicitly accepted C and authorized D only at that time. Initial working tree on main was clean; the existing full reactor baseline passed 34 tests before implementation. Created feature/m1.2-d-payment-notification. No source changes to Inventory/Checkout, parent POM, wrapper or contracts; no merge, commit, force-push or push was performed. The previous commit/push authorization concerned the prior main snapshot, not new D work.

### Accepted scope and schemas

Payment implements GET /api/v1/payments/{paymentId} only, using strict UUID lexical validation and service-local JDBC. Required null declineCode remains present. PENDING means no definitive outcome; DECLINED is definitive with SIMULATED_DECLINE. Missing record and unavailable storage never become a decline or invented success. V1 creates payment with UUID PK, unique purchase UUID, reservation UUID value, positive bigint amount, INR, three valid states, explicit decline consistency, and ordered timestamps. No outcome rows are inserted by migrations or application startup; test records live in src/test/resources/fixtures/payments.sql and are reset before each integration case. No refund schema or charge executor exists.

Notification implements POST /api/v1/notifications and GET /api/v1/notifications/{notificationId}. V1 creates notification_receipt with UUID PK, purchase UUID, fixed kind/state and database-generated creation timestamp. STORED means only synthetic local receipt. Input is strict JSON with three required string fields, UUID validation and enum validation. No outbox, delivery worker or messaging API exists.

Both modules follow constructor-injected controller/application/domain/JDBC boundaries. They inherit existing managed dependencies and add only Inventory-established JDBC/Flyway/PostgreSQL/Testcontainers/MVC test artifacts. No shared implementation module, JPA, cloud or new infrastructure framework is introduced. Defaults identify distinct service databases; DB_URL/DB_USER/DB_PASSWORD and MIGRATION_USER/MIGRATION_PASSWORD are environment-driven per process. Read-only Payment runtime role and append/read-only Notification runtime role remain separate from migration owner credentials. Notification INSERT grants should cover request columns only; UPDATE/DELETE/DDL and cross-database connection privileges are denied.

### Concurrency decision and learning notes

A primary key, rather than JVM locks or an in-memory map, coordinates identities across application instances and restarts. Notification uses a short Spring READ COMMITTED transaction. INSERT ON CONFLICT DO NOTHING RETURNING either supplies a new row or waits for a competing identity to resolve. A separate SELECT then gets a fresh committed snapshot to compare the winning purchase UUID/kind. This avoids the SELECT-before-INSERT race and the single-statement insert/select snapshot gap. No raw unique exception is caught and followed by queries in an aborted transaction. Mismatches roll back without updating the accepted receipt. Spring's transaction proxy commits before the controller emits 201/200. Commit/storage failure can have an unknown outcome and is not reported as success. Retrying the same identity resolves ambiguity; a timeout does not prove rollback.

Normal PostgreSQL durability settings are assumed; these tests verify commit visibility and application restart retention, not power-loss resilience. Runtime permissions and no deletion route make receipts immutable to the protocol; privileged administrative changes are outside it. Official semantics: [PostgreSQL READ COMMITTED](https://www.postgresql.org/docs/17/transaction-iso.html), [INSERT/ON CONFLICT](https://www.postgresql.org/docs/17/sql-insert.html).

Payment stays read-only because executing charges before M1.3 would introduce workflow/idempotency/uncertain-side-effect behavior prematurely. Its migration validates stored read models only. Flyway scripts and credentials remain service-owned, with no cross-service foreign keys or SQL. Testcontainers exercises actual PostgreSQL uniqueness, isolation, rollback and role checks; mocks are used only for unit/API error translation, never concurrency acceptance.

### Executed verification (2026-10-18)

All commands ran from D:\agies with MAVEN_USER_HOME=D:\agies\.m2. Logs remain under ignored logs/. The sandbox process helper initially failed to initialize; execution outside it allowed repository review/builds and Docker access. No application/test blocker was found.

| Command | Actual result |
|---|---|
| `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B verify` before changes | PASS, 34 baseline tests; logs/m1.2-d-baseline.log |
| `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B -pl services/payment-simulator,services/notification-service -am '-DskipTests' compile` | PASS, compilation only; not a test run; logs/m1.2-d-compile.log |
| `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B -pl services/payment-simulator,services/notification-service -am test` | PASS, initial 71 service tests before two additional outage tests; logs/m1.2-d-services.log |
| `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B verify` after all source/test changes | PASS, 105 tests, zero failures/errors/skips; logs/m1.2-d-reactor.log |

Final report counts from Surefire XML:

| Service | Tests | Coverage |
|---|---:|---|
| Checkout | 1 | Unchanged independent HTTP startup regression |
| Inventory | 31 | Unchanged unit/MVC/PostgreSQL/Flyway/role regressions |
| Payment | 34 | 8 unit, 6 MVC, 19 PostgreSQL/application, 1 real outage |
| Notification | 39 | 8 unit, 16 MVC, 14 PostgreSQL/multi-instance/restart, 1 real outage |

Payment tests cover exact response fields read from the contract, required nulls, all stored states, amount/currency including Long.MAX_VALUE, unknown/invalid IDs, constraints (including NULL decline rejection), identity uniqueness, migrations and restricted roles. Separate isolated database-loss test verifies real 503 behavior. Test data is disposable and reset for independent repeatability.

Notification uses two separately started Spring application contexts, HTTP servers and pools sharing real PostgreSQL. Eight-client start gates verify one 201 plus seven 200 identical replays, or one 201 plus seven 409 conflicting replays. A held uncommitted insertion and observed PostgreSQL lock wait verify both commit (200 replay) and rollback (201 new) outcomes without guessed sleeps. Separate connections verify one committed winner before success consumption; matching replays retain the exact original receipt/createdAt after conflict. Closing/recreating one application context preserves receipt and replay behavior. Restricted roles cannot mutate/delete or connect to a sibling database. Isolated database loss produces 503 for GET and POST; a mocked commit error also cannot yield 201/200.

Final packaging inspection passed for all four executable Boot JARs: correct Start-Class and Java 21 bytecode (major 65). Each new service includes exactly one V1 migration; payment fixtures are not packaged in production. Source route checks and MVC tests verify no charge/refund/reserved mutation handlers. Response-field tests read authoritative OpenAPI required fields; statuses, nullable decline values, enums, errors and JSON validation are asserted. Full OpenAPI validator remains unavailable, so this is not a certification of full schema conformance. All contracts remain byte-for-byte unchanged in Git.

Documentation links/fences, exact six-phase/25-milestone roadmap, scope and whitespace checks passed. Existing Inventory/Checkout source and parent build configuration are unchanged. Working tree intentionally has uncommitted D code/docs on the feature branch, ready for review. No tests failed or were skipped in the executed D runs.

### Limitations and acceptance gate

No blocking issue remains. Docker and first-run image/dependency access are required. Existing non-failing Mockito dynamic-agent warnings and Jackson convenience-method deprecation warnings remain visible; versions are not overridden to hide them. Manual database/role provisioning is still required outside tests, with UTC JVM launch for the known host timezone alias issue. Tests use independent application contexts in one JVM; they do not claim independent OS-process crash or deployment recovery evidence. Full deployment/reproducibility remains M1.4.

D is ready for user acceptance review, not accepted automatically. E Checkout queries, M1.3 charge/refund execution, workflows/reconciliation, retries, actual notification delivery, and all later mechanisms remain deferred and unauthorized.

### D changed-file inventory

```text
AGENTS.md
README.md
docs/ARCHITECTURE.md
docs/DECISIONS.md
docs/PROJECT_SPEC.md
docs/ROADMAP.md
services/notification-service/pom.xml
services/notification-service/src/main/java/io/aegis/notification/api/ApiErrors.java
services/notification-service/src/main/java/io/aegis/notification/api/NotificationController.java
services/notification-service/src/main/java/io/aegis/notification/api/NotificationRequest.java
services/notification-service/src/main/java/io/aegis/notification/application/InvalidRequestException.java
services/notification-service/src/main/java/io/aegis/notification/application/NotificationConflictException.java
services/notification-service/src/main/java/io/aegis/notification/application/NotificationNotFoundException.java
services/notification-service/src/main/java/io/aegis/notification/application/NotificationService.java
services/notification-service/src/main/java/io/aegis/notification/application/RequestIds.java
services/notification-service/src/main/java/io/aegis/notification/domain/NotificationReceipt.java
services/notification-service/src/main/java/io/aegis/notification/infrastructure/persistence/NotificationRepository.java
services/notification-service/src/main/resources/application.properties
services/notification-service/src/main/resources/db/migration/V1__create_notification_receipt.sql
services/notification-service/src/test/java/io/aegis/notification/NotificationApplicationTest.java
services/notification-service/src/test/java/io/aegis/notification/StorageUnavailableTest.java
services/notification-service/src/test/java/io/aegis/notification/api/NotificationControllerTest.java
services/notification-service/src/test/java/io/aegis/notification/application/NotificationServiceTest.java
services/payment-simulator/pom.xml
services/payment-simulator/src/main/java/io/aegis/payment/api/ApiErrors.java
services/payment-simulator/src/main/java/io/aegis/payment/api/PaymentController.java
services/payment-simulator/src/main/java/io/aegis/payment/application/InvalidRequestException.java
services/payment-simulator/src/main/java/io/aegis/payment/application/PaymentNotFoundException.java
services/payment-simulator/src/main/java/io/aegis/payment/application/PaymentService.java
services/payment-simulator/src/main/java/io/aegis/payment/application/RequestIds.java
services/payment-simulator/src/main/java/io/aegis/payment/domain/Payment.java
services/payment-simulator/src/main/java/io/aegis/payment/infrastructure/persistence/PaymentRepository.java
services/payment-simulator/src/main/resources/application.properties
services/payment-simulator/src/main/resources/db/migration/V1__create_payment.sql
services/payment-simulator/src/test/java/io/aegis/payment/PaymentApplicationTest.java
services/payment-simulator/src/test/java/io/aegis/payment/StorageUnavailableTest.java
services/payment-simulator/src/test/java/io/aegis/payment/api/PaymentControllerTest.java
services/payment-simulator/src/test/java/io/aegis/payment/application/PaymentServiceTest.java
services/payment-simulator/src/test/resources/fixtures/payments.sql
```

## D-014 - M1.2-E Checkout purchase query implementation

**Status: implemented and verified; awaiting explicit user acceptance.** Previous checkpoints through D were accepted for progression by the user's E authorization. Clean local main at 1435181 contained the accepted D implementation. Created feature/m1.2-e-checkout from that local main only after successful baseline verification. E changes remain uncommitted; no merge, commit, push or history rewrite was performed. F, M1.3 and later are not authorized.

### Design and learning decisions

Checkout now implements GET /api/v1/purchases/{purchaseId} only. Controller -> PurchaseService -> PurchaseRepository -> Checkout PostgreSQL is the complete request path. Strict lexical UUID validation accepts canonical case variants and rejects shortened UUID syntax before SQL. The service returns stored state; missing data returns PURCHASE_NOT_FOUND, never an inferred failed workflow. RFC 9457-style errors distinguish 400 INVALID_REQUEST, 404 PURCHASE_NOT_FOUND, 503 SERVICE_UNAVAILABLE (resource failure/query timeout), and sanitized 500 INTERNAL_ERROR (including SQL programming errors). All eleven properties are returned, with explicit nullable Long amountMinor and nullable currency.

Checkout owns purchase snapshots because future orchestration needs one durable authority for progress. Inventory remains price authority. Amount/currency stay absent together before reservation establishes a price; zero is not an unknown sentinel. Spring JDBC exposes the single parameterized SELECT directly without JPA mapping/context machinery. No transaction or remote call is necessary for this one-statement read. There are no mutation methods, HTTP clients, workers, compensation handlers or submission routes.

V1 creates one purchase table with UUID primary key (the only index), SKU format/length, positive int32 quantity, paired null or positive bigint/INR price, non-null state/step/knowledge/compensation flags, and finite ordered timestamptz values. The ten OpenAPI state/step branches allow sixteen complete flag/price shapes. Explicit IS NULL/IS NOT NULL conditions prevent CHECK/UNKNOWN from admitting partially missing prices. Known payment requires price; CONFIRMED requires known payment and no pending compensation; FAILED requires SETTLED and no pending compensation. The full contract matrix constrains the other combinations.

These CHECK constraints protect static representations from every writer. They cannot prove actual charge success, inventory commitment, settled remote effects, or legal historical transitions. Test-only snapshots are hypothetical, not evidence of executed workflows. Those facts must be established by separately authorized M1.3 algorithms before such state can be written by the application. Future migrations can add durable operation identities, obligation records, transition guards and recovery metadata while retaining purchase identity. E adds no speculative fields/tables.

Flyway owns only Checkout's versioned migration/history. No production seeds exist. Separate environment-driven migration owner and runtime credentials follow existing service configuration. Runtime needs CONNECT, schema USAGE and SELECT on purchase only; no mutation, DDL, migration-history read or cross-database access. Tests provision exact grants externally; the packaged-JAR smoke uses a non-superuser migration role owning its disposable database and a separate reader. Manual development provisioning remains required; Compose belongs to M1.4. No dependency versions, shared libraries or infrastructure were changed; Checkout adds only the JDBC/Flyway/PostgreSQL and MVC/Testcontainers test artifacts already established in the other services.

### Executed verification (2026-10-20 through 2026-10-21)

PowerShell commands ran from D:\agies with MAVEN_USER_HOME=D:\agies\.m2. Logs are ignored local artifacts. Docker Desktop 4.67.0 / Linux Engine 29.3.1 and real PostgreSQL 17.11 were available after prerequisite recovery.

| Exact command | Actual result |
|---|---|
| `docker version` | PASS; Client and Linux Server available |
| `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B verify` before E changes | PASS: 105 tests, 0 failures/errors/skips; logs/m1.2-e-baseline-retry.log |
| `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B -pl services/checkout-service -am test` first run | FAIL: 60 tests, 2 failures, 0 errors/skips. Tests exposed copied paymentId route parameter naming and incorrect matrix cardinality expectation; corrected both |
| Same targeted command after corrections | PASS: 62 tests, 0 failures/errors/skips; logs/m1.2-e-checkout.log |
| `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B verify` after final code/fixture changes | PASS: 166 tests, 0 failures/errors/skips; logs/m1.2-e-reactor.log |
| `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B -pl services/checkout-service -am '-DskipTests' package` | PASS: independent executable JAR packaging; tests intentionally not rerun by this packaging command; logs/m1.2-e-package.log |
| `java -Duser.timezone=UTC -jar D:\agies\services\checkout-service\target\checkout-service-0.1.0-SNAPSHOT.jar --server.port=0 --logging.level.root=INFO --spring.main.banner-mode=off` | PASS: actual packaged process with environment-driven reader/migrator credentials and disposable local PostgreSQL; GET unknown returned 404 PURCHASE_NOT_FOUND; purchase count 0, Flyway V1 success; logs/m1.2-e-jar-stdout.log and stderr.log |

The original prerequisite attempt failed because Docker was unavailable; no application change preceded that stop. The first optional JAR smoke's provisioning raced the image's temporary Unix-socket initialization server. Corrected its readiness probe to `docker exec <verification-container> pg_isready -h 127.0.0.1 -U postgres`, then the complete smoke passed. Both disposable smoke containers and the one launched Java process were cleaned up; process environment values were restored. No persistent deployment or Compose files were created.

An automatic permission review timed out while retrieving results; a permitted read-only retry succeeded. The full reactor log reports an unusually long 32:56 elapsed duration including an Inventory stage of 32:03 during that wall-clock interruption. All tests passed; this run is verification evidence, not a performance measurement, and no cause beyond observed environmental delay is asserted.

| Service / group | Tests | Failures / errors / skips |
|---|---:|---|
| Checkout application-service unit | 8 | 0 / 0 / 0 |
| Checkout MVC/API | 8 | 0 / 0 / 0 |
| Checkout PostgreSQL/application/migrations/constraints/roles | 45 | 0 / 0 / 0 |
| Checkout real database-loss | 1 | 0 / 0 / 0 |
| Inventory unchanged regression | 31 | 0 / 0 / 0 |
| Payment unchanged regression | 34 | 0 / 0 / 0 |
| Notification unchanged regression | 39 | 0 / 0 / 0 |
| **Full reactor** | **166** | **0 / 0 / 0** |

The PostgreSQL matrix is one test containing 400 checks, not 400 separately counted tests: 16 valid combinations inserted and 384 invalid combinations rejected. It independently varies state, step, known flag, compensation flag, amount presence and currency presence against the actual contract's oneOf/allOf/if/then constraints. Every valid representation is exercised through HTTP with exact full-body/required-null/state/flag/timestamp equality and a before/after owner-side comparison proving GET left all stored fields unchanged. Fixtures include Long.MAX_VALUE (quantity 1), int32 quantity maximum before pricing, and a 64-character SKU. Invalid constraints include nulls, partial/negative/zero prices, quantity, SKU, invalid states, unordered/non-finite timestamps, uniqueness and range overflow. Separate tests cover UTC offset normalization, missing/invalid/case-varied identities, denied writes/DDL/history access/cross-database connections, and real storage disappearance returning sanitized 503. Mocked failures cover unexpected errors and query timeout classification only.

Flyway migrate/validate, zero pending/one applied migration, an initially empty database, and no reseeding on repeat migrate passed. Actual Spring handler inspection finds exactly the purchase GET business route; API tests reject purchase POST (404 collection / 405 existing item route). Source inspection finds no remote clients, schedulers, transitions or transaction handlers. JAR inspection confirms correct Start-Class, Java 21 major version 65, exactly V1__create_purchase.sql and no test fixtures.

Dedicated OpenAPI 3.1 validation was not executed: Python openapi_spec_validator and jsonschema are not installed. The test-only PurchaseContract helper checks the keywords used by the Purchase schema and response Problem shape, while explicit tests check statuses and error codes; it is not a general OpenAPI validator. Cross-service evidence and historical state semantics are not certifiable through JSON Schema. All approved contract files remain byte-for-byte unchanged.

Final documentation audit checks exact six phase headings and 25 milestone lines against main, local Markdown links/fences, authorization/status terminology and whitespace. Contracts, parent/wrapper, Inventory, Payment and Notification source/configuration remain unchanged. Logs/caches/target outputs remain ignored. E is ready for user acceptance; no unresolved application blocker remains. Existing Mockito dynamic-agent and Jackson convenience-method deprecation warnings are non-failing; no versions were changed to hide them. Manual provisioning, UTC JVM portability, full-validator tooling and absence of actual workflows remain explicit limitations.

### E changed-file inventory

```text
AGENTS.md
README.md
docs/ARCHITECTURE.md
docs/DECISIONS.md
docs/PROJECT_SPEC.md
docs/ROADMAP.md
services/checkout-service/pom.xml
services/checkout-service/src/main/java/io/aegis/checkout/api/ApiErrors.java
services/checkout-service/src/main/java/io/aegis/checkout/api/PurchaseController.java
services/checkout-service/src/main/java/io/aegis/checkout/application/InvalidRequestException.java
services/checkout-service/src/main/java/io/aegis/checkout/application/PurchaseNotFoundException.java
services/checkout-service/src/main/java/io/aegis/checkout/application/PurchaseService.java
services/checkout-service/src/main/java/io/aegis/checkout/application/RequestIds.java
services/checkout-service/src/main/java/io/aegis/checkout/domain/Purchase.java
services/checkout-service/src/main/java/io/aegis/checkout/infrastructure/persistence/PurchaseRepository.java
services/checkout-service/src/main/resources/application.properties
services/checkout-service/src/main/resources/db/migration/V1__create_purchase.sql
services/checkout-service/src/test/java/io/aegis/checkout/CheckoutApplicationTest.java
services/checkout-service/src/test/java/io/aegis/checkout/PurchaseContract.java
services/checkout-service/src/test/java/io/aegis/checkout/StorageUnavailableTest.java
services/checkout-service/src/test/java/io/aegis/checkout/api/PurchaseControllerTest.java
services/checkout-service/src/test/java/io/aegis/checkout/application/PurchaseServiceTest.java
services/checkout-service/src/test/resources/fixtures/purchases.json
```

## D-015 - M1.2 audit and acceptance for progression

**Status: accepted for progression by explicit user statement on 2026-10-24.** E was integrated through PR #2 as main 7fe74c1. The 2026-10-21 F audit reran the reactor: 166 tests, zero failures/errors/skips (Checkout 62, Inventory 31, Payment 34, Notification 39), plus four independent JAR starts using separate databases and restricted roles. The initial F packaging failure was an agent-owned stale E smoke process locking the JAR; verified cleanup and reactor retry passed. This corrects D-014's incomplete process-cleanup claim. No fresh build/test is claimed for today's documentation change.

Administrative status is now synchronized; implementation remains the five M1.2 endpoints. Payment V1 still permits non-finite timestamps: new migration/tests before writers remain open. Dedicated OpenAPI validation remains unavailable; partial checks are not certification. Acceptance for progression does not mean these follow-ups were fixed or that Phase 1/M1.3 is complete.

## D-016 - M1.3-A Saga correctness proposal

**Status: refined design accepted for B progression on 2026-10-24; CD-2 deferred.** Historical proposal preparation follows; D-017 records the subsequent authorization/implementation. Detailed design: [M1_3_TRANSACTION_DESIGN.md](M1_3_TRANSACTION_DESIGN.md). Approved M1.1/M1.2 constraints remain intact; A creates no implementation.

- P-1: durable Checkout acceptance -> reserve -> charge -> commit -> atomic confirmation/notification intent; notification outside the critical path; no opposing release/refund while a published commit may win.
- P-2: fixed persisted UUIDs, scoped semantic key replay, retained identities/negative results without automatic deletion.
- P-3: Inventory request-outcome ledger including definitive rejection; locked lifecycle and fresh DB time after all contention waits; conserved stock counters.
- P-4: once charge intent exists, reconcile same ID even after expiry; absent charge may require original PUT and then refund. No decline inferred from timeout/404. This cost needs explicit approval or a separately designed remote cancellation fence.
- P-5: durable intents/evidence, short local transactions, revision/generation claims and retained compensation obligations. Fencing protects local writes; downstream idempotency/terminal guards handle already-sent HTTP.

Contract deltas CD-1 through CD-7 are identified for review (negative reservation replay, refund reason, pending processing, timestamps, metadata, key scope and expiry-cleanup acknowledgement). No approved JSON changed. Existing purchase states and snapshot matrix are preserved. Budgets, checkpoint sequence and attention/remediation policy are proposed, not accepted defaults. Detailed tables include formal invariants/test falsifiers and all eighteen requested failure scenarios.

Documentation choice: one new detailed design file, with links/status corrections in the six existing documents, avoids copying algorithms across files. M1.3-B and later require separate explicit acceptance/authorization. No Java, migration, route, worker, dependency, infrastructure or application test changes are permitted in A.

### M1.3-A documentation verification (2026-10-24)

Executed checks: all seven changed Markdown documents have resolving local links and balanced code fences; exact six phase headings and 25 milestone lines match HEAD; only README, AGENTS, four baseline docs and the new design document changed. All four unchanged JSON contracts parsed and 83 local references resolved. Design coverage checks found eighteen failure cases, eighteen invariant/test entries and seven contract-delta proposals. git diff --check passed. Formal payment invariants use PAY-* to distinguish them from P-* proposal IDs.

Dedicated validation remains unavailable: Python openapi_spec_validator/jsonschema and local Node Redocly CLI/Swagger Parser/Ajv were not installed. No validator name/version/result is applicable; no dependency was installed and structural checks are not full OpenAPI conformance. No Maven build, application test, Java/SQL implementation, migration, infrastructure, deployment, commit or push occurred in this design-only checkpoint. The earlier 166-test result remains dated 2026-10-21. User review of the design and separate next-checkpoint authorization remain pending.

## D-017 - Accepted M1.3-A and authorized M1.3-B foundations

**Status: A accepted for progression; B implemented and verified, awaiting user acceptance.** The user confirmed proceeding with A then B after being asked whether refined P-1..P-5 and CD-1/CD-3..CD-7 were accepted with CD-2 deferred. This authorizes B only, not C or full Saga execution. Starting baseline main was 7fe74c1; seven existing A documentation changes were preserved and updated consistently. Work remains uncommitted on main, with no branch switch, merge, commit, push or history rewrite.

### Implemented schemas and storage behavior

| Service | New migration | Actual contents |
|---|---|---|
| Checkout | V2__transaction_foundations.sql | Canonical purchase_key binding; purchase_workflow IDs/revision/generation/lease/pause/scheduling and independent obligations; immutable workflow_intent; guarded workflow_observation; stable notification_intent requiring a confirmed snapshot. Existing Purchase wire shape unchanged. |
| Inventory | V2__transaction_foundations.sql | Immutable reservation_request with CREATED/REJECTED and canonical payload/retained error; reservation snapshots with local catalog/request FKs, positive checked product, price/currency/deadline and terminal guards; partial expiry index; deferred request/reservation consistency. No allocation/counter mutation/expiry executor. |
| Payment | V2__transaction_foundations.sql | Finite supported-range time checks on payment; immutable charge_policy; one full refund identity per successful charge with retained policy, reason, time/terminal guards; no executor. |

All four applied V1 migration contents are unchanged. Windows checkout CRLF differs from Git LF; a raw-byte HEAD comparison initially flagged that normalization, not an edit. Git diff and normalized-content verification confirm no V1 changes. Default databases gain no business outcome seeds. Only test fixtures represent hypothetical pending/terminal records. Existing test cleanup now uses disposable TRUNCATE ... CASCADE for service-local FKs; migration-count assertions reflect V2.

Checkout WorkflowRepository.initialize atomically arbitrates the scoped client key, compares canonical SKU/quantity after a uniqueness conflict, stores the initial unpriced PROCESSING snapshot, fixed IDs and reserve intent. It does not register POST or dispatch anything. A matching replay returns the existing workflow/IDs; a conflicting semantic payload rolls back. Claim locks the workflow, reads fresh DB time, rejects paused/terminal/live claims and increments revision/generation; observe requires owner/generation/revision/live lease and rejects terminal purchases. Observation CHECK/trigger guards prevent regressive/contradictory terminal values. No public Purchase advancement, retry worker, resumption mechanism or downstream evidence validation exists.

Inventory ReservationRepository retains a caller-decided rejection transactionally and returns the committed identity winner without recalculating error based on current stock. Changed payload/purchase conflicts; same-purchase/different-ID uniqueness is enforced. Read mapping covers complete Reservation fields. Actual request decision, stock movement, conservation counters, expiry time after lifecycle waits and mutation handlers remain C. Test snapshots with ACTIVE rows are hypothetical representation fixtures, not evidence of stock allocation.

PaymentFoundationRepository atomically stores a PENDING admission plus retained policy; replay preserves chosen inputs and rejects changed charge payload. Existing legacy PENDING without policy cannot acquire invented inputs. Refund admission stores PENDING only, requires a matching SUCCEEDED parent, enforces full amount/reason/identity uniqueness and retains policy. SyntheticPolicy.normal describes AEGIS_SUCCESS_V1/NORMAL_SUCCESS/SUCCEEDED but executes no effect. A later D executor must resolve admission within its enclosing local transaction for normal immediate terminal behavior. Legacy pending GET remains compatible. No charge/refund state executor or public mutation API is implemented.

These Spring JDBC repositories use constructor injection, parameterized SQL and short Spring-proxied local transactions. No remote HTTP or JVM lock participates. Storage exceptions are not yet new HTTP business-code mappings; future C/D/E application layers must implement those contracts. Canonical fields, not collision-prone hash equality alone, define replay. Separate test runtime writer credentials have SELECT/INSERT/UPDATE on owned business tables only, no DELETE/DDL/history access/cross-database connection; production read roles need no expanded grants for current GETs. Grant only required local actions when writer primitives are deliberately used. No service depends on another implementation module; no Maven dependency/version changed.

Correctness review removed an overly restrictive draft CHECK coupling refund_required to cleanup_required: refund may remain outstanding after Inventory cleanup settles. Tests now cover independence. Review also added terminal claim/observation exclusion and immutable workflow-bound purchase/notification identity guards before final verification.

### Contract changes and dedicated validation

Accepted CD-1/3/4/5/6/7 clarifications are in all four JSON contracts: retained negative reservation replay; current-resource pending resolution semantics with fixed policy inputs; finite supported-range timestamps; accurate implemented M1.2 metadata; key scope/retention; and committed expiry cleanup before conflict acknowledgement. Five M1.2 operation labels are implemented; eight M1.3 labels stay not-implemented. No reserved controller was registered. CD-2 remains deferred: RefundRequest still accepts only RESERVATION_EXPIRED. No public request/response properties, enums or existing M1.2 statuses were removed or changed.

Free OpenAPI validation tooling is isolated in ignored .tools/openapi-validator, not an application dependency or global install. An initial 0.7.2 install was upgraded before validation to openapi-spec-validator 0.9.0, whose [official package metadata](https://pypi.org/project/openapi-spec-validator/) supports Python 3.14 and OpenAPI3.1. Validator classes and jsonschema 4.26.0 ran successfully on all four specifications plus 25 component-schema examples. This checks the specifications/examples, not conformance or safety of unimplemented HTTP operations. It closes the missing-tool follow-up for specification validation, not the future runtime-contract gate.

### Verification evidence

All commands ran in D:\agies with MAVEN_USER_HOME=D:\agies\.m2 and MAVEN_OPTS=-Dmaven.repo.local=D:/agies/.m2; caches/logs/tools/target outputs are ignored. Installed Docker Desktop was initially stopped; launched hidden and waited for Linux Engine 29.3.1 before baseline. No cloud/Compose deployment. Existing Java21.0.10/Boot4.1.1/Maven3.9.15/PostgreSQL17.11 baseline unchanged.

| Command/run | Actual outcome |
|---|---|
| `.\mvnw.cmd -B verify` before changes | PASS166, zero failures/errors/skips; logs/m1.3-b-baseline.log |
| `.\mvnw.cmd -B '-DskipTests' package` | PASS all four JARs; test compilation only, execution intentionally skipped; logs/m1.3-b-compile.log |
| `.\mvnw.cmd -B verify` initial foundation run | PASS221, zero failures/errors/skips; logs/m1.3-b-first.log |
| Same command after schema/contention hardening | PASS225, zero failures/errors/skips; logs/m1.3-b-final.log |
| Same command after new upgrade tests | FAIL: Checkout83, one assertion failure, zero errors/skips; later modules not run. Upgrade assertion counted Flyway's schema-creation marker as a third migration. Corrected to count SQL migrations, no schema repair needed; logs/m1.3-b-verified.log |
| Same command after count correction | PASS229, zero failures/errors/skips; logs/m1.3-b-accepted-verification.log |
| Final `.\mvnw.cmd -B verify` after independent-obligation/terminal-eligibility correction | PASS231, zero failures/errors/skips; logs/m1.3-b-release-check.log |
| `.\.tools\openapi-validator\Scripts\python.exe` using OpenAPIV31SpecValidator and Draft202012Validator/FormatChecker | PASS4 specifications and25 examples; version0.9.0/jsonschema4.26.0; logs/m1.3-b-contract-validation.log |

Tests added: PostgreSQL mappings, six-client matching/conflicting key races, retained rejection races, charge admission/policy replay and refund parent-uniqueness contention, transaction rollback, immutable identity/payload/policy, monotone observations, lease generation stale rejection, independent obligations, terminal eligibility, role isolation and migration upgrades preserving V1 data. Payment invalid-legacy infinity makes the V2 upgrade fail and leaves V1 data untouched; no silent repair. An isolated schema adds a Flyway schema marker, so SQL migration versions are counted separately. Each service's foundation cases reset disposable data independently; no sleep-based ordering or H2.

### Limits and acceptance gate

Established only storage-level guarantees. No proof yet of stock conservation/non-overselling, expiry-after-lock eligibility, real service-to-service timeout/replay behavior, actual charge/refund effects, cross-service evidence validation, safe public terminal transitions, full lease renewal/worker scheduling, crash recovery or notification dispatch. These remain C/D/E/F/G gates. Schema-supported states and synthetic chosen outcome metadata are not executed business effects. No performance/research conclusion is claimed.

Existing Mockito dynamic-agent/Jackson deprecation warnings remain non-failing. Manual databases/roles and UTC JVM launch remain prerequisites outside Testcontainers. No blocking application issue is currently identified; B acceptance belongs to the user. Recommended next checkpoint is C: Inventory counters/allocation and reservation lifecycle with authoritative expiry/terminal races, after explicit authorization. M1.3 as a whole is not complete.

### Working-tree file inventory (includes preserved A documentation)

```text
AGENTS.md
README.md
contracts/checkout-v1.json
contracts/inventory-v1.json
contracts/notification-v1.json
contracts/payment-v1.json
docs/ARCHITECTURE.md
docs/DECISIONS.md
docs/M1_3_TRANSACTION_DESIGN.md
docs/PROJECT_SPEC.md
docs/ROADMAP.md
services/checkout-service/src/main/java/io/aegis/checkout/domain/Workflow.java
services/checkout-service/src/main/java/io/aegis/checkout/infrastructure/persistence/WorkflowRepository.java
services/checkout-service/src/main/resources/db/migration/V2__transaction_foundations.sql
services/checkout-service/src/test/java/io/aegis/checkout/CheckoutApplicationTest.java
services/checkout-service/src/test/java/io/aegis/checkout/FoundationDatabase.java
services/checkout-service/src/test/java/io/aegis/checkout/FoundationPersistenceTest.java
services/inventory-service/src/main/java/io/aegis/inventory/domain/Reservation.java
services/inventory-service/src/main/java/io/aegis/inventory/infrastructure/persistence/ReservationRepository.java
services/inventory-service/src/main/resources/db/migration/V2__transaction_foundations.sql
services/inventory-service/src/test/java/io/aegis/inventory/FoundationDatabase.java
services/inventory-service/src/test/java/io/aegis/inventory/FoundationPersistenceTest.java
services/inventory-service/src/test/java/io/aegis/inventory/InventoryApplicationTest.java
services/payment-simulator/src/main/java/io/aegis/payment/domain/RefundRecord.java
services/payment-simulator/src/main/java/io/aegis/payment/domain/SyntheticPolicy.java
services/payment-simulator/src/main/java/io/aegis/payment/infrastructure/persistence/PaymentFoundationRepository.java
services/payment-simulator/src/main/resources/db/migration/V2__transaction_foundations.sql
services/payment-simulator/src/test/java/io/aegis/payment/FoundationDatabase.java
services/payment-simulator/src/test/java/io/aegis/payment/FoundationPersistenceTest.java
services/payment-simulator/src/test/java/io/aegis/payment/PaymentApplicationTest.java
services/payment-simulator/src/test/resources/fixtures/payments.sql
```

### Final B result and acceptance checklist

Final source declares READ COMMITTED explicitly on every new transaction primitive; enclosing caller transactions must use that same isolation. A final `.\mvnw.cmd -B verify` after this declaration passed **231 tests, 0 failures, 0 errors, 0 skips**, all five reactor projects successful (logs/m1.3-b-final-verified.log). It produced all four executable Java21 Boot JARs with current migrations and no test fixtures. Independent packaging `.\mvnw.cmd -B -pl services/checkout-service,services/inventory-service,services/payment-simulator -am '-DskipTests' package` also passed; tests were intentionally not executed by that packaging-only command (logs/m1.3-b-independent-package.log). Subsequent contract-description clarification passed dedicated validation again (logs/m1.3-b-final-contracts.log); schema shapes and required fields are unchanged.

| Service | Retained baseline tests | New PostgreSQL foundation tests | Total | Failures/errors/skips |
|---|---:|---:|---:|---|
| Checkout | 62 | 23 | 85 | 0/0/0 |
| Inventory | 31 | 18 | 49 | 0/0/0 |
| Payment | 34 | 24 | 58 | 0/0/0 |
| Notification | 39 | 0 | 39 | 0/0/0 |
| Total | 166 | 65 | 231 | 0/0/0 |

Final checks: exact six phase headings/25 milestone lines, local Markdown links/fences and git diff --check; all V1 contents unchanged; parent POM/wrapper/ignore and Notification implementation unchanged; exactly five implemented M1.2 handlers, eight reserved M1.3 operations, no clients/workers/Compose/cloud additions. No public DTO schema shape/status/enum changed; CD-2 remains deferred. Isolated validation-tool/cache/logs/target artifacts stay ignored. Application runtime role grants remain external and service-local, not administrator credentials. These checks do not establish distributed orchestration or stock/payment business execution.

- [x] Accepted A baseline and B-only authorization recorded; existing local documentation preserved.
- [x] Three additive V2 migrations and service-local repository/domain primitives implemented.
- [x] Canonical replay/conflict, identity/policy guards, rollback, migration upgrades and role tests pass.
- [x] All166 baseline regressions plus65 new tests pass; final reactor/packaging and dedicated specification validation pass.
- [x] No unimplemented mutation routes, remote calls, workers, outcome seeds or later execution behavior added.
- [x] Known limits and future correctness gates recorded; no experiment result fabricated.
- [ ] User acceptance of M1.3-B.
- [ ] Explicit authorization for C; M1.3 overall remains incomplete.

## D-018 - M1.3-C Inventory reservation lifecycle

**Status: implementation authorized by the user's M1.3-C request; pending user acceptance.** A/B are accepted for progression by that request. No D/later implementation or Git integration is authorized. Baseline inspection found a clean feature/transaction-design at cbb5179 containing the accepted A/B foundations. The baseline full reactor passed 231 tests (Checkout85, Inventory49, Payment58, Notification39), zero failures/errors/skips (logs/m1.3-c-baseline.log). Latest instruction supersedes the earlier B-only authorization; historical records are preserved.

### Implementation and API boundary

Inventory alone now implements the approved four reservation routes. Controller validates the wire shape and maps committed outcomes; application validates UUID/SKU/positive quantity and delegates; the transactional JDBC adapter owns local SQL/locks and returns domain decisions. Expected business failures are values until the proxied transaction commits, then become Problem Details. This prevents retained rejection metadata or expiry reclamation from being rolled back by an HTTP conflict. All failures are sanitized; 503 means storage unavailable and a mutation may have an unknown outcome, never proof of rollback.

| Operation | Established behavior |
|---|---|
| PUT /api/v1/reservations/{reservationId} | 201 + relative Location for a newly allocated reservation; 200 identical existing allocation, including current terminal state and original price/deadline |
| GET /api/v1/reservations/{reservationId} | 200 persisted snapshot, no expiry mutation; 404 RESERVATION_NOT_FOUND for unknown/rejected identities |
| PUT /api/v1/reservations/{reservationId}/commit | 200 eligible ACTIVE -> COMMITTED, or unchanged COMMITTED replay even after deadline; 409 RESERVATION_EXPIRED/RESERVATION_RELEASED otherwise |
| PUT /api/v1/reservations/{reservationId}/release | 200 ACTIVE -> RELEASED before deadline, ACTIVE -> EXPIRED at/after deadline, or unchanged RELEASED/EXPIRED replay; 409 RESERVATION_COMMITTED |

Creation uses distinct 409 RESERVATION_ID_REUSED / PURCHASE_RESERVATION_EXISTS / INSUFFICIENT_STOCK; unknown SKU is 404 ITEM_NOT_FOUND; checked positive signed-long multiplication overflow is 400 MONETARY_OVERFLOW. Valid negative requests retain their original outcome. Invalid UUID/SKU/quantity/JSON is 400 INVALID_REQUEST without binding; unsupported creation media type is 415 UNSUPPORTED_MEDIA_TYPE. Missing lifecycle identity is 404; storage loss is 503 SERVICE_UNAVAILABLE; unexpected failures are 500 INTERNAL_ERROR. No response shape, public state, business error code or method changed. Only Inventory implementation-status/descriptive metadata changed in its OpenAPI document. Other contracts and other-service code are unchanged.

### Migration inventory and accounting

- Existing Inventory V1 catalog and V2 foundations remain unchanged. Other services' migrations remain unchanged.
- New V3__reservation_accounting.sql adds private reservation_identity admission arbitration; a final immutable CREATED/REJECTED ledger result must exist before its transaction can commit. Existing retained V2 negative outcomes backfill their canonical identity. No public intermediate state is introduced.
- V3 adds initial_quantity, reserved_quantity and sold_quantity, leaving available_quantity explicit. Initial stock is initialized from existing catalog availability. All counters are nonnegative; numeric CHECK arithmetic avoids overflow while enforcing A+R+S=T. Initial quantity and SKU are immutable; no restock protocol is implemented.
- Deferred constraint triggers check R=sum(ACTIVE quantity), S=sum(COMMITTED quantity), taking the catalog row lock before the aggregate. Overdue ACTIVE still counts as reserved. A partial (sku,state) INCLUDE(quantity) index supports these accounting checks; V2 identity/deadline indexes remain.
- V3 refuses any pre-existing V2 reservation snapshot: B stored hypothetical representations without stock allocation, so automatic conversion would fabricate history. The migration rolls back with its original data intact. A real deployment with such rows needs an explicitly reviewed accounting migration. Empty reservation tables, catalog balances and retained rejections upgrade normally.
- No production seed, new dependency, shared implementation library, cross-service SQL/foreign key, worker or infrastructure was added.

Why explicit available stock: row locking allows an immediate checked allocation and conserved transfer in a short transaction. Deriving availability by scanning reservations would still require serialization and complicate the authoritative allocation point. Redundant counters are protected against row and ledger drift by database constraints/triggers, not by assuming every caller updates them correctly. The aggregate checks add work proportional to relevant history; no throughput claim has been measured.

### SQL concurrency and transaction boundaries

**Creation:** READ COMMITTED; INSERT reservation_identity ON CONFLICT DO NOTHING RETURNING reservation_id arbitrates both reservation and purchase uniqueness before any catalog lock. If a competing transaction commits, the next statement reads its committed binding and immutable outcome; rollback permits a new contender. Same identity/different canonical payload conflicts; a purchase bound elsewhere conflicts. For a new identity, lock catalog FOR UPDATE; choose authoritative price, checked total and stock result. Negative outcomes and identity commit together. For success, sample clock_timestamp(), establish immutable expiry, transfer A -> R and insert CREATED ledger plus ACTIVE reservation in the same transaction. No acknowledgement precedes database commit.

**Commit/release/guarded expiry:** READ COMMITTED; lock reservation first, then catalog if ACTIVE, then sample fresh clock_timestamp() after both waits. ACTIVE is commit-eligible iff decisionTime < expiresAt; equality expires. Update counters and state together. Commitment transfers R -> S; release/expiry transfers R -> A. Existing terminal rows never move stock or change identity/price/deadline. An expiry conflict returns only after the EXPIRED transition and cleanup commit. Commit/release contention serializes on the reservation row. Creation never needs an existing reservation lock while holding catalog, avoiding an opposing application lock order. No transaction spans HTTP.

**Reads/replays:** GET is a local persisted read without allocation or expiry; creation replay does not require catalog access, reprice or renew TTL. All identity/outcome rows are retained without automatic deletion. The internal expireIfDue primitive follows the same locks/time rules; C registers no expiry endpoint/scheduler. Autonomous cleanup remains F. Thus safety holds despite a delayed worker, but idle stock reclamation is not yet an eventual-progress capability.

**Rollback/uncertainty:** SQL failures abort the transaction and propagate out; the implementation does not catch a PostgreSQL constraint error and continue querying an aborted transaction. Expected business decisions use non-exception outcomes. Lost acknowledgements are handled with the same operation identity. No distributed exactly-once or atomicity claim is made.

**Role boundary:** runtime needs CONNECT/USAGE; SELECT on catalog_item/reservation_identity/reservation_request/reservation; INSERT on the three reservation tables; UPDATE only available/reserved/sold columns on catalog_item and state on reservation. No DDL, DELETE, TRUNCATE, initial-stock/payload/price/deadline mutation or cross-database connection. Separate external migrator credentials own Flyway/history. Existing SELECT-only catalog clients remain valid for reads; C commands need the documented narrow grants. Local trusted callers are an assumption, not authentication/authorization.

### Verification map and learning notes

| Required race | Executable evidence |
|---|---|
| R1 last unit | lastUnitContentionAcrossIndependentInstances: two observed blocked contenders, one allocation and one retained rejection |
| R2 duplicate | duplicateAndConflictingIdentityRaces(false): one201/one200, one reservation/identity/allocation; identityContenderWaitsForCommitOrRollback tests committed and rolled-back uncommitted identity |
| R3 conflict | duplicateAndConflictingIdentityRaces(true): immutable winner and distinct409; purchaseCannotBindTwoReservationIdentities tests purchase uniqueness |
| R4 commit/release | commitVersusReleaseHasOneTerminalWinner: observed competing locks, one terminal transition and conserved counters |
| R5 commit/expiry | commitAndExpiryCompeteAfterDeadline plus commitWaitsForStockLockThenUsesFreshDatabaseTime: explicit reservation/catalog waits cross observed DB deadline, expiry wins |
| R6 release/expiry | releaseAndExpiryCompeteWithoutDoubleRestoration: competing independent transactions wait on reservation; one reclamation |
| R7 lost reply | lostCommitAcknowledgementReplaysAfterDeadlineWithoutSecondSale: test forwarding server drops HTTP response after durable commit; original-ID replay after deadline returns COMMITTED without another sale |
| R8 rejection replay | durableRejectionCannotAllocateAfterStockReturns: holder releases, rejected identity remains rejected; unknownSkuAndOverflowAreRetained also covers later catalog changes |
| R9 rollback | rollbackAfterAllocationErasesIdentityAndStockMovement and rollbackAfterCounterTransitionPreservesActiveReservation: test-only failing triggers force genuine SQL rollback after intermediate writes |
| R10 multiple instances | The race suite uses two independent Boot contexts/HTTP servers/pools, restricted runtime credentials and independent observer connections sharing real PostgreSQL |

The 49 Inventory baseline cases are retained; B fixtures are updated to move counters atomically with their hypothetical rows, not to bypass constraints. The V1->V2 upgrade test still explicitly targets V2. New V2->V3 tests verify negative/catalog preservation and refusal/rollback of ambiguous snapshots. Actual database termination tests all four routes' sanitized503 behavior. Route inspection checks exactly the catalog route plus four approved reservation handlers. Full JSON Schema/format validation of actual response samples supplements MVC assertions; neither specification validation nor six samples proves exhaustive wire conformance.

Spring JDBC keeps locks and SQL visible without JPA's persistence-context behavior. Flyway applies ordered service-owned SQL once and verifies checksums; subsequent schema changes require another version. Database checks protect every writer and catch partial/drifting accounting that application-only checks miss. Controller -> service -> transactional adapter/repository separates transport from local correctness. Stock GET alone cannot prevent overselling; C's serialized transactional allocation is what prevents competing consumers from claiming the same units. This establishes Inventory-local safety only: no Payment/Saga/recovery behavior follows from these tests.

### Limits, findings and next checkpoint

Final verification below passed; no observed blocking implementation defect remains. Non-blocking operational limitations: V2 snapshots need reviewed accounting conversion; manual database/role provisioning; trusted callers; TTL30s is configurable/unmeasured; database clock correctness is assumed; CHECK/aggregate cost and sustained-load behavior are unmeasured; tiny TTLs below PostgreSQL timestamp precision are unsuitable. Exact deadline equality is unit-tested; real PostgreSQL tests cross observed deadlines after lock waits rather than claiming a controllable frozen production clock. Tests demonstrate selected schedules, not all executions or formal linearizability proof. The test forwarding proxy demonstrates HTTP acknowledgement loss, not a severed PostgreSQL COMMIT acknowledgement; database commit-loss semantics remain reconciled by stable identity and need later crash/failure evidence.

Deferred: autonomous expiry, process-kill recovery, Payment charge/refund outcomes, Checkout submit/orchestration/evidence/fencing/reconciliation, all cross-service compensation, notifications dispatch, full deployment and sustained-load research. M1.3-D should implement only deterministic synthetic Payment charge/refund execution and its idempotency/uncertainty/transaction tests after explicit authorization. No D work has started. M1.3 remains incomplete.

### Executed verification (2026-10-25)

PowerShell root commands used the existing ignored cache via `$env:MAVEN_USER_HOME='D:\agies\.m2'` and `$env:MAVEN_OPTS='-Dmaven.repo.local=D:/agies/.m2'`. No testing dependencies were overridden. Java21.0.10, Boot4.1.1, Maven3.9.15, PostgreSQL17.11 and Testcontainers2.0.5 are unchanged. Docker Linux Engine29.3.1 was available. Surefire uses UTC; manual JAR uses -Duser.timezone=UTC because the host's Asia/Calcutta alias is rejected by this PostgreSQL/JDBC setup.

| Command/check | Actual result / evidence |
|---|---|
| `.\mvnw.cmd -B verify` before modifications | PASS231, 0 failures/errors/skips; logs/m1.3-c-baseline.log |
| `.\mvnw.cmd -B -pl services/inventory-service -am verify` | PASS125, 0/0/0 before the final four boundary cases/stronger contention gates; logs/m1.3-c-inventory.log |
| `.\mvnw.cmd -B verify` initial complete implementation run | PASS307, 0/0/0; logs/m1.3-c-reactor.log |
| `.\mvnw.cmd -B verify` final source/test run | PASS311, 0/0/0, all five reactor projects successful; logs/m1.3-c-final-reactor.log |
| `.\mvnw.cmd -B -pl services/inventory-service -am '-DskipTests' package` | PASS executable Boot JAR; tests intentionally not executed by this packaging-only command; logs/m1.3-c-package.log |
| `python logs/verify_inventory_jar.py` | PASS independent executable JAR startup, migrations1/2/3, distinct owner/runtime, reserve/commit/replay/read; counters1/0/1; verification-only process/container cleaned; logs/m1.3-c-jar-verification.log and logs/m1.3-c-jar-startup.log |
| `.\.tools\openapi-validator\Scripts\python.exe logs/verify_inventory_contracts.py` with openapi_spec_validator.validate on all4 files | PASS OpenAPI3.1, validator0.9.0; jsonschema4.26.0 Draft2020-12 + FormatChecker validates all6 exported actual responses against full referenced Reservation/Problem schema; logs/m1.3-c-contracts.log |

Early development runs found and fixed a genuine multi-unique-index conflict in the retained-rejection helper: ON CONFLICT targeting reservation_id alone could still fail on concurrent purchase_id uniqueness. Arbitration now handles either unique conflict before comparing the committed identity. Two migration-count assertions were corrected to exclude Flyway's schema marker; one Mockito restub was corrected to avoid invoking an existing throwing stub. These initial failures are not represented as passing runs. Final counts below are from current Surefire XML, not estimates.

| Service | Previous cases retained | New C cases | Final tests | Failures | Errors | Skips |
|---|---:|---:|---:|---:|---:|---:|
| Checkout | 85 | 0 | 85 | 0 | 0 | 0 |
| Inventory | 49 | 80 | 129 | 0 | 0 | 0 |
| Payment | 58 | 0 | 58 | 0 | 0 | 0 |
| Notification | 39 | 0 | 39 | 0 | 0 | 0 |
| Total | 231 | 80 | 311 | 0 | 0 | 0 |

Inventory class totals: CatalogController6, CatalogService10, existing InventoryApplication15, FoundationPersistence18; new ReservationController18, ReservationService10, ReservationLifecycle16, ReservationApplication33, ReservationMigration2 and ReservationUnavailable1. Sixteen unit cases cover strict equality/terminal decision rules. Real PostgreSQL cases enforce conservation, replay, conflicts, actual lock overlap, authoritative time, SQL rollback, migration checks and restricted role behavior. Selected response samples and assertions are strong evidence for those cases, not an exhaustive conformance certification.

### Exact changed files

```text
AGENTS.md
README.md
contracts/inventory-v1.json
docs/ARCHITECTURE.md
docs/DECISIONS.md
docs/M1_3_TRANSACTION_DESIGN.md
docs/PROJECT_SPEC.md
docs/ROADMAP.md
services/inventory-service/src/main/java/io/aegis/inventory/InventoryApplication.java
services/inventory-service/src/main/java/io/aegis/inventory/api/CatalogErrors.java
services/inventory-service/src/main/java/io/aegis/inventory/api/ReservationController.java
services/inventory-service/src/main/java/io/aegis/inventory/api/ReservationErrors.java
services/inventory-service/src/main/java/io/aegis/inventory/api/ReservationRequest.java
services/inventory-service/src/main/java/io/aegis/inventory/application/InvalidReservationRequest.java
services/inventory-service/src/main/java/io/aegis/inventory/application/ReservationBusinessException.java
services/inventory-service/src/main/java/io/aegis/inventory/application/ReservationService.java
services/inventory-service/src/main/java/io/aegis/inventory/config/ReservationSettings.java
services/inventory-service/src/main/java/io/aegis/inventory/domain/ReservationDecision.java
services/inventory-service/src/main/java/io/aegis/inventory/domain/ReservationFailure.java
services/inventory-service/src/main/java/io/aegis/inventory/domain/ReservationLifecycle.java
services/inventory-service/src/main/java/io/aegis/inventory/infrastructure/persistence/ReservationRepository.java
services/inventory-service/src/main/java/io/aegis/inventory/infrastructure/persistence/ReservationTransactions.java
services/inventory-service/src/main/resources/application.properties
services/inventory-service/src/main/resources/db/migration/V3__reservation_accounting.sql
services/inventory-service/src/test/java/io/aegis/inventory/FoundationDatabase.java
services/inventory-service/src/test/java/io/aegis/inventory/FoundationPersistenceTest.java
services/inventory-service/src/test/java/io/aegis/inventory/InventoryApplicationTest.java
services/inventory-service/src/test/java/io/aegis/inventory/ReservationApplicationTest.java
services/inventory-service/src/test/java/io/aegis/inventory/ReservationMigrationTest.java
services/inventory-service/src/test/java/io/aegis/inventory/ReservationUnavailableTest.java
services/inventory-service/src/test/java/io/aegis/inventory/api/ReservationControllerTest.java
services/inventory-service/src/test/java/io/aegis/inventory/application/ReservationServiceTest.java
services/inventory-service/src/test/java/io/aegis/inventory/domain/ReservationLifecycleTest.java
```

### M1.3-C acceptance checklist

- [x] Accepted A/B preserved; C-only authorization and clean starting baseline inspected.
- [x] Four exact Inventory routes; no public state/schema/error-code changes.
- [x] Durable positive/negative identity outcomes and purchase uniqueness across instances.
- [x] Conserved nonnegative counters, authoritative price/checked money and immutable snapshots.
- [x] Atomic commit/release/lazy expiry with fresh DB time after all waits and terminal replay.
- [x] Required R1 through R10 scenarios have executed real PostgreSQL evidence, with limitations stated.
- [x] Rollback, restart, database unavailability, role isolation and migration compatibility verified.
- [x] All231 baseline cases retained; final311 pass with zero failures/errors/skips.
- [x] Inventory packaging/independent JAR startup and dedicated contract validation passed.
- [x] Other-service implementation/V1/V2/build files preserved; no D/later work, Git commit/push/merge or paid infrastructure.
- [x] Six-phase/25-milestone roadmap retained; docs reflect actual scope and uncertainty.
- [ ] User acceptance of M1.3-C.
- [ ] Explicit authorization for M1.3-D; M1.3 remains incomplete.

Final documentation/scope checks passed: all local Markdown links and code fences, trailing whitespace and git diff --check; exactly six phases and25 milestone lines; all Inventory V1/V2 Git-normalized contents and other-service/build/ignore files unchanged; no remote client/scheduler/JVM-lock implementation. The final tree has15 modified tracked files and18 new files, all within documented scope. Logs, verification-only scripts, validators/caches and build artifacts remain ignored. Branch remains feature/transaction-design at cbb5179 with changes uncommitted; no commit, push or merge was performed.

## D-019 - M1.3-D synthetic charge and full-refund execution

**Status: implementation explicitly authorized; user acceptance pending.** The attached D request accepts C for progression subject to baseline verification. Local/remote main both resolve to expected PR #4 merge52493ac7d28fbfd3a1bec9c98caafe7dde1ce12e after fetch; ff-only synchronization reported already up to date. Starting tree was clean. Full baseline verification passed311 (Checkout85/Inventory129/Payment58/Notification39), 0 failures/errors/skips. C is therefore accepted for progression. Dedicated feature/m1.3-d-payment-execution branches from that main. No commit, push, force operation or merge to main is authorized/performed. Historical D-018 uncommitted/pending-C statements describe its earlier checkpoint and are superseded by PR #4/current acceptance.

### Actual implementation and migration inventory

D adds PUT /api/v1/payments/{paymentId}, PUT /api/v1/payments/{paymentId}/refunds/{refundId}, and GET of that refund resource. Existing payment GET remains read-only and compatible with M1.2 fixtures. Controller parses exact JSON, application validates canonical UUID/money/currency/reason, transactional JDBC execution extends PaymentFoundationRepository/PaymentRepository and delegates pure policy interpretation to SyntheticExecutor. RefundResponse intentionally omits internal reason/policy fields from RefundRecord. No second persistence model, dependency, table, seed data or shared library was added.

New service-owned V3__terminal_metadata.sql adds BEFORE UPDATE guards on payment/refund: after a terminal state, any changed row metadata is rejected, including updatedAt. V1/V2 remain unchanged. Existing V2 checks/guards still enforce identity/payload/createdAt immutability, non-regressing finite supported-range timestamps, terminal state immutability, retained policy immutability, one charge per purchase, one full refund per successful charge, matching currency/amount and outcome consistency. V3 changes no existing rows; upgrade testing preserves legacy policy-less PENDING, terminal charge/refund and policy JSON snapshots. Database owners retain administrative powers; application runtime privileges are the stated enforcement boundary against deletion/DDL, not an adversarial administrator guarantee.

### Charge algorithm and local transaction

A single enclosing READ COMMITTED transaction calls the extended foundation admission and resolution logic:

1. Lexical request validation occurs before SQL. Use stable payment/purchase/reservation UUIDs, exact positive signed-int64 amount and INR only.
2. INSERT payment PENDING with ON CONFLICT DO NOTHING RETURNING arbitrates both PK/paymentId and UNIQUE/purchaseId. Targeting only the PK could raise the other unique violation under contention. No uniqueness exception is caught and followed by more queries in an aborted transaction.
3. In a separate READ COMMITTED statement, lock the requested existing payment row FOR UPDATE. If absent after conflict arbitration, the purchase is bound elsewhere: PURCHASE_PAYMENT_EXISTS. Compare canonical purchase/reservation/amount/currency; mismatch is PAYMENT_ID_REUSED. No overwrite or new identity.
4. Only a newly inserted identity selects and persists its internal policy. Selection is a pure local callback, not HTTP or configuration-dependent processing. Policy insertion shares the transaction and V2 charge_policy_guard reacquires the same parent lock safely.
5. Return existing terminal rows unchanged, bypassing the interpreter and all UPDATEs. For PENDING, require a complete supported retained policy and apply a guarded WHERE state='PENDING' update under the row lock. Set declineCode only for definitive DECLINED and updatedAt=GREATEST(previous updatedAt,createdAt,clock_timestamp()). This preserves order even if current DB wall time is behind an already persisted timestamp.
6. Commit before returning the admission result to the controller. New resource is201+Location; matching replay is200. New normal PENDING is uncommitted and invisible; admission/policy/resolution either all commit or all roll back. Commit acknowledgement loss remains unknown, resolved with the original identity.

Existing B admitCharge remains a storage-only primitive for retained/internal fixtures and delegates to the same admission implementation. D's public route always supplies the enclosing resolution transaction. This preserves baseline semantics without registering an alternative pending-only public admission path.

### Refund algorithm, identity arbitration and precedence

A single enclosing READ COMMITTED transaction locks the requested parent payment first. Missing parent is PAYMENT_NOT_FOUND. Canonical validation precedes SQL and rejects unsupported currency/reason even when another business conflict could apply. Under the parent lock:

1. Look up global refundId. If it exists, compare immutable parent/amount/currency/reason first; mismatch is REFUND_ID_REUSED. Never lock another parent's refund on this conflicting path. Matching parent/refund takes its refund row lock for pending resolution.
2. If no matching identity exists, another refund associated with this parent gives PAYMENT_REFUND_EXISTS. Then require definitive SUCCEEDED and matching full amount/currency; failures are PAYMENT_NOT_SUCCEEDED or REFUND_AMOUNT_MISMATCH.
3. Build the pure candidate policy after parent/payload eligibility and INSERT refund PENDING using ON CONFLICT DO NOTHING RETURNING across both unique keys. The candidate becomes the retained choice only if that INSERT wins; a different-parent same-ID contender discards its candidate and compares the committed winner. There is no external execution before arbitration. Existing policy is never replaced.
4. V2 refund_guard locks/checks the same parent, matching the application's parent-before-refund order. A global-ID loser compares immutable fields without acquiring an opposing parent's lock. Same-parent requests serialize on their parent; different parents sharing one refundId serialize through PostgreSQL uniqueness.
5. Matching terminal refunds return unchanged. Supported PENDING resolves through the retained policy and guarded state update with non-regressing timestamps. Commit admission, policy and resolution together. The original successful payment row is never updated by refund execution.

**Precedence decision where the contract is silent:** lexical validation first, parent existence next, already-visible refund identity/payload conflict, already-bound parent refund identity, then new-operation state/full-amount eligibility. If a competing identity is not yet visible when an ineligible new request is checked, its observed eligibility conflict may be returned; a later replay with an established identity gets the identity conflict. No generic integrity exception is guessed to mean a specific business error. AdmissionConflict is an explicit repository classification from observed rows (retaining the B DataIntegrityViolationException compatibility); arbitrary SQL constraint errors remain sanitized500.

Refund GET validates both UUIDs, checks parent existence, then returns only a refund whose immutable paymentId matches that parent. Wrong existing parent gets REFUND_NOT_FOUND; absent parent gets PAYMENT_NOT_FOUND. GET performs no admission or resolution. No Inventory lookup is made: the trusted Checkout caller must later establish expiry evidence. RESERVATION_EXPIRED is the only allowed reason; CD-2 remains deferred.

### Deterministic policy and uncertainty

Production SyntheticExecutor has no configurable selector: AEGIS_SUCCESS_V1/NORMAL_SUCCESS/SUCCEEDED for both valid charge and full refund. No random/UUID/time-based outcome, client header/body switch, profile or environment-based failure scenario exists. Policy interpretation is version/scenario/chosen-outcome validation, not a real provider request.

Terminal replay does not call the interpreter. Supported PENDING uses retained inputs; GET stays PENDING/read-only. Raw nonempty policy strings are mapped without requiring a known version (including whitespace allowed by V2); support validation belongs to the interpreter, preserving read compatibility. Missing/unknown/inconsistent retained policy logs an internal CHARGE_POLICY_UNRESOLVED or REFUND_POLICY_UNRESOLVED diagnostic with operation identity, returns sanitized INTERNAL_ERROR and preserves the original pending row/metadata. It does not invent a new policy, decline or failed refund. Legacy terminal rows without policy remain replayable unchanged; legacy PENDING without policy is readable but unresolved.

TestConfiguration/TestPolicy exists solely in test sources and is explicitly loaded by the integration harness. It exercises DECLINE_V1, REFUND_FAIL_V1 and committed pending fixtures; altered test defaults plus application-context restarts demonstrate retained-policy authority. These are not selectable application configuration features. A terminal FAILED refund cannot restart or be replaced by another refund identity; future Checkout must keep its compensation obligation visible. D implements no Checkout state change.

### API/status inventory

| Operation | Success | Business/request errors |
|---|---|---|
| PUT payment | 201 new + relative Location; 200 matching existing | 400 INVALID_REQUEST; 409 PAYMENT_ID_REUSED/PURCHASE_PAYMENT_EXISTS; 415 UNSUPPORTED_MEDIA_TYPE |
| GET payment | 200 stored snapshot | 400 INVALID_REQUEST; 404 PAYMENT_NOT_FOUND |
| PUT refund | 201 new + relative Location; 200 matching existing | 400 INVALID_REQUEST; 404 PAYMENT_NOT_FOUND; 409 REFUND_ID_REUSED/PAYMENT_REFUND_EXISTS/PAYMENT_NOT_SUCCEEDED/REFUND_AMOUNT_MISMATCH; 415 UNSUPPORTED_MEDIA_TYPE |
| GET refund | 200 stored refund under correct parent | 400 INVALID_REQUEST; 404 PAYMENT_NOT_FOUND/REFUND_NOT_FOUND |

All paths use sanitized500 INTERNAL_ERROR for unexpected failures and503 SERVICE_UNAVAILABLE for genuine storage unavailability/potentially unknown mutation outcomes. Business DECLINED and refund FAILED are response states with201/200, never substitutes for transport/storage errors. JSON parsing rejects unknown/missing fields, duplicate properties, trailing documents, wrong types, fractional or overflowing int64 values without coercion/rounding. Mathematically integral JSON numbers such as200.0 are accepted as exact integers, consistent with JSON Schema integer semantics. Positive/currency/reason checks run before persistence. UUID case is semantically normalized through UUID parsing.

Only the three newly verified Payment operations' implementation-status metadata and Payment descriptive metadata changed; all wire paths/shapes/enums/codes/statuses remain unchanged. Other three contracts and service implementations remain regression baselines.

### Minimum runtime role and enforcement layers

Provision separate service-local migrator and runtime credentials externally. Runtime needs CONNECT on aegis_payment, USAGE on its schema, SELECT/INSERT on payment/charge_policy/refund, UPDATE(state,decline_code,updated_at) on payment and UPDATE(state,updated_at) on refund. Grant no policy/payload/identity/createdAt updates, DELETE/TRUNCATE/DDL, Flyway-history access or sibling-database connection. Migrations create no roles/databases; ownership stays with the migrator. HTTP caller authentication remains outside this trusted local checkpoint.

Database guarantees: PK/UNIQUE/FK, positive INR money, finite ordered timestamps, immutable identities/policies, full-refund parent consistency, terminal state/metadata guards. Application/transaction guarantees: validated canonical conflict selection, only supported policy execution, every normal new operation includes policy+terminal resolution atomically, terminal replay skips execution, correct-parent query and commit-before-response. Legacy compatibility intentionally means the DB does not require every historical charge to have policy metadata. No claim is made that database row constraints prove Inventory evidence, Checkout authorization or distributed exactly-once execution.

### Test evidence map and practical learning

Independent Boot contexts/HTTP servers/pools share real PostgreSQL17.11 under narrow runtime credentials. Contenders start through barriers, then a deliberately held table/parent row lock is released only after pg_stat_activity shows both blocked operations. Pending resolutions count one interpreter invocation across instances. Tests cover same/conflicting IDs, distinct IDs for one purchase/charge, cross-parent refund identity, immutable payloads and policy, DECLINED/FAILED, supported/unsupported/missing/inconsistent PENDING, timestamps behind a future persisted updatedAt, int64 maximum/invalid boundaries, strict request controls, proper parent query, restart and role restrictions.

Test-only SQL triggers fail after charge identity/policy admission, charge terminal update, refund insertion and refund terminal update; independent observations verify complete rollback and subsequent original-ID admission. A separate test-only advisory gate pauses normal execution after policy/refund insertion: another connection's GET sees404, not a committed intermediate PENDING; the eventual response is terminal201. Advisory locks are test coordination only, absent from production code. Test-only forwarding servers drop HTTP responses after committed charge/refund; matching replay returns identical result and one logical row. Actual PostgreSQL termination produces sanitized503 for payment GET/PUT and refund GET/PUT. V2->V3 upgrade preserves row snapshots and newly forbids terminal metadata updates.

AEGIS learning implications: paymentId binds a replay, while unique purchaseId blocks a new charge identity from duplicating the same purchase. Repeated handler calls can still occur; one retained logical effect is not distributed exactly-once delivery. Missing HTTP acknowledgement cannot undo a committed SUCCEEDED row. Retained policy prevents a restarted/new process from choosing a different outcome. PostgreSQL constraints/locks arbitrate across processes rather than JVM locks. Refund is a separately committed compensation, so charge remains SUCCEEDED and a FAILED refund leaves an obligation. Downstream idempotency protects repeated effects; future Checkout generation fencing separately prevents stale workers from advancing local workflow state.

### Limitations and next checkpoint

No OS-process kill/crash experiment, PostgreSQL COMMIT-acknowledgement severing, cross-service payment/expiry/refund trace, worker fencing/recovery, real payment integration, authentication/adversarial testing, sustained-load benchmark or research measurement is established. Application-context restart and dropped HTTP response tests are labeled accordingly. Shared PostgreSQL resources, manual provisioning and UTC JVM portability remain operational constraints. Timing budgets are unmeasured; no bounded business-completion guarantee. Supported pending synthetic operations can resolve on PUT; unsupported legacy rows need reviewed investigation, not automatic repair. Final verification below passed; no observed blocking defect remains.

Recommended E, only after explicit authorization: Checkout POST acceptance with scoped client key/fixed IDs, durable intents/evidence and guarded forward/compensation progression using the completed downstream contracts. F remains autonomous recovery/dispatch/Inventory expiry. No E/F implementation has started and M1.3 is not accepted complete.
### Development/environment findings before final verification

Initial targeted verification passed133 tests; the expanded run passed140 and the first full reactor passed393, each with0 failures/errors/skips. Final review added whitespace-only retained-policy compatibility cases: V2 permits nonempty whitespace, so SyntheticPolicy now represents that raw retained metadata and the interpreter rejects it as unsupported. Reads remain possible, pending PUT returns diagnostic-backed500 unchanged; no replacement policy or public semantic change. Three additional cases bring Payment to143.

The metadata hardening run executed143 tests with0 failures/errors/skips but its verify command failed in Boot repackage: the first standalone smoke helper launched Oracle's javapath shim and terminated only that shim, leaving child JVM7944 holding the JAR. The earlier cleanup message was incomplete. CIM command line and the smoke startup log positively identified that verification-owned child; it was stopped. The helper now resolves java.home and launches the actual JDK java.exe, verifies its PID matches Spring's PID and awaits its exit. No unrelated Java process was stopped. Final reactor, targeted verification, packaging and corrected standalone smoke evidence follow below; no failed command is described as a successful verify.

### Final verification evidence (2026-11-29)

All commands ran from D:\agies with the existing ignored MAVEN_USER_HOME=D:\agies\.m2 cache. Java21.0.10, Boot4.1.1, Maven3.9.15, PostgreSQL17.11, Testcontainers2.0.5 and framework-managed tests remain unchanged. Docker Desktop Linux Engine29.3.1 initially was stopped; docker desktop start recovered it before baseline. No dependency installation/version override, cloud or Compose was introduced. UTC JVM remains required for this host's JDBC timezone-alias portability.

| Service | Baseline retained | New D cases | Final tests | Failures | Errors | Skips |
|---|---:|---:|---:|---:|---:|---:|
| Checkout | 85 | 0 | 85 | 0 | 0 | 0 |
| Inventory | 129 | 0 | 129 | 0 | 0 | 0 |
| Payment | 58 | 85 | 143 | 0 | 0 | 0 |
| Notification | 39 | 0 | 39 | 0 | 0 | 0 |
| Total | 311 | 85 | 396 | 0 | 0 | 0 |

Final `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B verify` passed all five reactor projects and396 tests, 0 failures/errors/skips (logs/m1.3-d-final-reactor.log), after the positively identified stale smoke JVM was removed. Earlier baseline passed311 (logs/m1.3-d-baseline.log), first targeted run133 (logs/m1.3-d-payment.log), intermediate target140 and first full393 (logs/m1.3-d-reactor.log). The143-test run in logs/m1.3-d-payment-final.log had no test failures/errors/skips but failed repackage, as explained above; it is not a successful verify command. Final targeted/package/corrected smoke evidence is recorded separately below.

Payment class totals: retained PaymentController6, PaymentService8, FoundationPersistence24, PaymentApplication19, StorageUnavailable1 (now expanded assertions for all4 routes); new PaymentExecutionController23, PaymentExecutionService11, SyntheticExecutor6, PaymentExecution44 and PaymentMigration1. Migration count/upgrade assertions were adjusted without deleting baseline cases; historical V1->V2 explicitly targets2, and the new upgrade covers V2->V3 preservation. The metadata-edge tests model a DB clock behind an already persisted future timestamp; no host-clock mutation is claimed.

### Exact changed-file inventory

```text
AGENTS.md
README.md
contracts/payment-v1.json
docs/ARCHITECTURE.md
docs/DECISIONS.md
docs/M1_3_TRANSACTION_DESIGN.md
docs/PROJECT_SPEC.md
docs/ROADMAP.md
services/payment-simulator/src/main/java/io/aegis/payment/api/ApiErrors.java
services/payment-simulator/src/main/java/io/aegis/payment/api/ExecutionRequests.java
services/payment-simulator/src/main/java/io/aegis/payment/api/PaymentExecutionController.java
services/payment-simulator/src/main/java/io/aegis/payment/api/RefundResponse.java
services/payment-simulator/src/main/java/io/aegis/payment/application/PaymentExecutionService.java
services/payment-simulator/src/main/java/io/aegis/payment/application/RefundNotFoundException.java
services/payment-simulator/src/main/java/io/aegis/payment/application/SyntheticExecutor.java
services/payment-simulator/src/main/java/io/aegis/payment/domain/Payment.java
services/payment-simulator/src/main/java/io/aegis/payment/domain/SyntheticPolicy.java
services/payment-simulator/src/main/java/io/aegis/payment/infrastructure/persistence/PaymentExecutionTransactions.java
services/payment-simulator/src/main/java/io/aegis/payment/infrastructure/persistence/PaymentFoundationRepository.java
services/payment-simulator/src/main/resources/db/migration/V3__terminal_metadata.sql
services/payment-simulator/src/test/java/io/aegis/payment/FoundationPersistenceTest.java
services/payment-simulator/src/test/java/io/aegis/payment/PaymentApplicationTest.java
services/payment-simulator/src/test/java/io/aegis/payment/PaymentExecutionTest.java
services/payment-simulator/src/test/java/io/aegis/payment/PaymentMigrationTest.java
services/payment-simulator/src/test/java/io/aegis/payment/StorageUnavailableTest.java
services/payment-simulator/src/test/java/io/aegis/payment/api/PaymentExecutionControllerTest.java
services/payment-simulator/src/test/java/io/aegis/payment/application/PaymentExecutionServiceTest.java
services/payment-simulator/src/test/java/io/aegis/payment/application/SyntheticExecutorTest.java
```

### Final targeted, packaging, contract and cleanup results

| Exact command | Actual final outcome |
|---|---|
| `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B -pl services/payment-simulator -am verify` | PASS143, 0 failures/errors/skips and successful packaging after cleanup; logs/m1.3-d-payment-verified.log |
| `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B verify` | PASS396, 0 failures/errors/skips; logs/m1.3-d-final-reactor.log |
| `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B -pl services/payment-simulator -am '-DskipTests' package` | PASS independent executable packaging; tests deliberately not executed by this command; logs/m1.3-d-package.log |
| `python logs/verify_payment_jar.py` | PASS corrected actual-JDK launch/PID match, empty default transaction DB, Flyway versions1/2/3, separate migrator/restricted runtime, charge/refund creation/replay/GET and unchanged original charge; actual JVM exited/container removed; logs/m1.3-d-jar-verification.log and logs/m1.3-d-jar-startup.log |
| `.\.tools\openapi-validator\Scripts\python.exe logs/verify_payment_contracts.py` | PASS all4 OpenAPI3.1 specs using openapi-spec-validator0.9.0; all9 actual Payment/Refund/Problem response samples using jsonschema4.26.0 Draft2020-12, referenced schemas and FormatChecker; logs/m1.3-d-contracts.log |

Specification/schema validation and these representative responses do not certify exhaustive runtime conformance or distributed safety. All six charge/refund state variants are represented in the response samples. Application-context restart, simulated HTTP response loss, test cleanup process termination and PostgreSQL commit-acknowledgement loss are distinct; only the stated cases ran. No OS-process interruption/recovery experiment or real payment was performed.

### M1.3-D acceptance checklist

- [x] PR #4/main ancestry and clean baseline verified; C accepted for progression after311-test baseline.
- [x] Dedicated feature/m1.3-d-payment-execution from52493ac; accepted A/B/C preserved.
- [x] Three authorized new operations; existing GET behavior preserved; no E/F implementation.
- [x] Stable identities, canonical conflicts, parent/purchase uniqueness and full-refund constraints.
- [x] Retained deterministic policy, supported pending resolution and immutable terminal replay.
- [x] Unsupported/missing/inconsistent/whitespace metadata stays unresolved; no replacement outcomes.
- [x] Local READ COMMITTED admission/resolution, PostgreSQL locks/guards and complete rollback.
- [x] Terminal metadata V3, finite/non-regressing timestamps and unchanged applied V1/V2.
- [x] Real PostgreSQL duplicate/conflict/pending/failure/restart/role/upgrade tests.
- [x] All311 baseline cases retained;85 new D cases; final396 pass with0 failures/errors/skips.
- [x] Targeted143 verify, packaging, actual-JDK startup and verified process/container cleanup pass.
- [x] All4 specifications and9 actual responses validate; scope/links/roadmap checks pass.
- [x] Exact runtime grants and layer-specific guarantees/limits documented; no default transaction fixtures.
- [x] No commit, push, merge to main, new dependency, infrastructure or later-checkpoint work.
- [ ] User acceptance of M1.3-D.
- [ ] Explicit authorization for M1.3-E. Complete M1.3 remains unaccepted/incomplete.

Final tree:15 modified tracked files and13 new files (28 total, listed above), all Payment/related documentation/metadata. Other service implementations/contracts, Payment V1/V2, Maven/wrapper/ignore are unchanged. Six phases and25 milestone names are unchanged. Logs, verification-only scripts, isolated validator/cache and targets stay ignored. Current HEAD remains52493ac on feature/m1.3-d-payment-execution; all D changes are uncommitted. No blocking defect remains observed after final verification; unverified properties and operational limits above remain explicit.
