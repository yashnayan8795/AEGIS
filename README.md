# Aegis

A Predictive, Safety-Constrained Resilience Control Framework for Distributed Microservices.

Aegis is a research/learning project. The synthetic checkout environment is a testbed for cascading failures and constrained resilience control, not a production commerce product. Predictive benefit remains a hypothesis; no performance or novelty result is claimed.

## Current state

M1.1 and M1.2 are accepted for progression by the user (2026-10-24). E is integrated on main at `7fe74c1`; the 2026-10-21 F audit passed 166 tests. The refined M1.3-A design is accepted for progression. M1.3-B is accepted for progression. M1.3-C is accepted for progression after PR #4/baseline verification. M1.3-D synthetic charge/full-refund execution is implemented, verified (396 reactor tests), pending user acceptance; no distributed workflow execution exists. See [transaction design](docs/M1_3_TRANSACTION_DESIGN.md) and [decision record](docs/DECISIONS.md).

Implemented endpoints:

| Service | Endpoint | Behavior |
|---|---|---|
| Checkout | GET `/api/v1/purchases/{purchaseId}` | Read durable local purchase snapshot; no workflow advancement |
| Inventory | GET `/api/v1/items/{sku}` | Authoritative catalog/stock snapshot |
| Inventory | PUT `/api/v1/reservations/{reservationId}` | 201 new allocation; 200 identical replay; retained negative outcomes/conflicts |
| Inventory | GET `/api/v1/reservations/{reservationId}` | Persisted reservation snapshot; no expiry mutation |
| Inventory | PUT `/api/v1/reservations/{reservationId}/commit` | Atomic ACTIVE-to-COMMITTED before DB deadline; idempotent replay |
| Inventory | PUT `/api/v1/reservations/{reservationId}/release` | Atomic release/expiry reclamation; idempotent replay |
| Payment Simulator | GET `/api/v1/payments/{paymentId}` | Read stored PENDING/SUCCEEDED/DECLINED outcome |
| Payment Simulator | PUT `/api/v1/payments/{paymentId}` | 201 new synthetic charge identity; 200 matching replay; retained deterministic outcome |
| Payment Simulator | PUT `/api/v1/payments/{paymentId}/refunds/{refundId}` | 201 new full refund; 200 replay; one refund identity per successful charge |
| Payment Simulator | GET `/api/v1/payments/{paymentId}/refunds/{refundId}` | Read refund under its correct parent; no resolution during GET |
| Notification | POST `/api/v1/notifications` | 201 new; 200 identical replay; 409 conflicting identity |
| Notification | GET `/api/v1/notifications/{notificationId}` | Read synthetic stored receipt |

No Checkout orchestration, autonomous expiry/recovery, resilience policy, delivery worker, telemetry stack, or Compose behavior is implemented. STORED means a local receipt, never actual email delivery or authoritative purchase confirmation.

## Build and test

Prerequisites: JDK 21, access to Maven Central for the first dependency download, and a free Docker-compatible engine running Linux containers for service PostgreSQL tests. No paid infrastructure or cloud account is required. The wrapper pins Maven 3.9.15 with distribution checksum verification; Boot 4.1.1 manages dependencies.

Commands run from the repository root in PowerShell (the isolated cache path shown is this workspace):

```powershell
$env:MAVEN_USER_HOME = 'D:\agies\.m2'
.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B verify
.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B -pl services/inventory-service -am test
```

Inventory tests use real PostgreSQL 17.11 in disposable Testcontainers containers, Flyway migrations, an opt-in synthetic catalog, and restricted runtime credentials. They fail rather than silently skip if Docker is unavailable. There is no H2 substitution. Test fixtures create a separate empty database solely to verify denied cross-database connection privileges.

Build artifacts are under `services/<module>/target/<module>-0.1.0-SNAPSHOT.jar`. Default ports: Checkout 8081, Inventory 8082, Payment 8083, Notification 8084. All four services require their own provisioned database and credentials for manual runs.

## Manual Inventory development

Provision `aegis_inventory` outside the application, with separate migrator/owner and runtime roles. Revoke PUBLIC database connection and schema-create privileges; runtime needs CONNECT, schema USAGE, SELECT on catalog_item/reservation_identity/reservation_request/reservation, INSERT on the three reservation tables, UPDATE(available_quantity,reserved_quantity,sold_quantity) on catalog_item and UPDATE(state) on reservation. Do not grant DELETE, TRUNCATE, DDL, object ownership, payload/price/deadline updates or cross-database access. Grants are external provisioning; Flyway owns Inventory schema evolution only. Credentials use `DB_URL`, `DB_USER`, `DB_PASSWORD`, `MIGRATION_USER`, `MIGRATION_PASSWORD`; never commit secrets. The old M1.2 SELECT-only role supports catalog reads but cannot execute C commands.

`INVENTORY_RESERVATION_TTL` defaults to `30s`, must be positive, and applies only to new reservations. It is a configurable operational assumption, not a completion guarantee. Database time is authoritative. Available stock is stored explicitly with reserved/sold/initial counters and conservation constraints. No restock/reset API exists. V3 refuses existing B reservation snapshots without a reviewed accounting conversion; do not remove the guard or alter applied migrations. Catalog rows and retained negative outcomes upgrade normally.

```powershell
java '-Duser.timezone=UTC' -jar services/inventory-service/target/inventory-service-0.1.0-SNAPSHOT.jar --spring.profiles.active=local
```

Use a UTC JVM for JDBC portability: this PostgreSQL image rejects the legacy host alias Asia/Calcutta sent by the JDBC driver. Tests pin user.timezone=UTC; this does not change user-facing scheduling timezone.

The explicit `local` profile adds a repeatable synthetic catalog fixture: AEGIS_ITEM (100 INR minor units, quantity 10) and AEGIS_EMPTY (250, quantity 0). It never overwrites existing rows. Default configuration runs only schema migrations and inserts no catalog data. No completed purchase/payment seed records exist. Stock is a point-in-time read, never an allocation promise. Full reproducible provisioning/Compose belongs to M1.4.

## Design and contracts

One PostgreSQL server with separate service databases/roles is the intended topology; it does not provide physical resource isolation. Independent service settings permit future resource limits. Business behavior remains separate from future telemetry, policies and inference. AWS requires separate approval and verified free usage eligibility.

- [Project specification](docs/PROJECT_SPEC.md)
- [Architecture and invariants](docs/ARCHITECTURE.md)
- [Exact six-phase, 25-milestone roadmap](docs/ROADMAP.md)
- [Decision register and verification](docs/DECISIONS.md)
- [Contributor instructions](AGENTS.md)
- OpenAPI: [Checkout](contracts/checkout-v1.json), [Inventory](contracts/inventory-v1.json), [Payment](contracts/payment-v1.json), [Notification](contracts/notification-v1.json)

Accepted B contract refinements are applied. M1.2 operation metadata now reports implemented; Inventory reservation operations are now registered in C; Payment charge/refund operations are registered in D; Checkout mutation operations remain reserved. Notification receiver replay (201 new, 200 same, 409 conflict) is implemented in accepted M1.2-D.

## Local logs

Build logs live in `logs/`, which is excluded from Git along with Maven caches and build artifacts. To capture a test run in PowerShell, create the directory if needed and redirect output to `logs/inventory-tests.log`. Test reports remain under the Inventory module target/surefire-reports directory.


## Run only the PostgreSQL database tests

Start Docker Desktop in Linux-container mode and wait for `docker version` to show both Client and Server. From D:\agies in PowerShell:

```powershell
$env:MAVEN_USER_HOME = 'D:\agies\.m2'
New-Item -ItemType Directory -Force logs | Out-Null
.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -pl services/inventory-service -am '-Dtest=InventoryApplicationTest' test 2>&1 | Tee-Object -FilePath logs/postgres-tests.log
```

Expect 15 tests with zero failures/errors/skips and BUILD SUCCESS. Testcontainers creates PostgreSQL, Flyway applies the schema and local fixture, and tests exercise real HTTP catalog reads, invalid rows, migration validation and restricted-role isolation. Containers are cleaned up automatically. No manual database, credentials, Compose, or pre-created catalog is needed for this test command. First execution may download Maven dependencies and Docker images. XML/text reports are in `services/inventory-service/target/surefire-reports/`. To run all Inventory unit/API/database tests, omit the `-Dtest=InventoryApplicationTest` argument.


## Payment and Notification development

Use separate databases/roles; no service connects to another service database. Schema provisioning is manual until M1.4. Configure each process independently with `DB_URL`, `DB_USER`, `DB_PASSWORD`, `MIGRATION_USER`, `MIGRATION_PASSWORD`, and optional `PORT`. Defaults identify service-local databases but contain no passwords. Flyway uses the migration owner; runtime credentials must be restricted.

| Service | Database / default app role | Required runtime privileges |
|---|---|---|
| Payment | `aegis_payment` / `aegis_payment_app` | CONNECT, schema USAGE; SELECT/INSERT on payment, charge_policy, refund; UPDATE(state,decline_code,updated_at) on payment; UPDATE(state,updated_at) on refund |
| Notification | `aegis_notification` / `aegis_notification_app` | CONNECT, schema USAGE, SELECT on notification_receipt; INSERT on notification_id, purchase_id, kind only |

Revoke PUBLIC connection/schema-create privileges appropriately. Runtime roles must not own objects, update/delete receipts, create tables, or connect to sibling databases. Provision/grant privileges with an administrator outside the service; migrations create only service-owned objects. No runtime credentials are embedded. Payment migrations insert **no outcomes**; its records exist only in isolated test fixtures. Notification has no seed data or workers.

After setting each service's environment and building:

```powershell
java '-Duser.timezone=UTC' -jar services/payment-simulator/target/payment-simulator-0.1.0-SNAPSHOT.jar
java '-Duser.timezone=UTC' -jar services/notification-service/target/notification-service-0.1.0-SNAPSHOT.jar
```

Run these in separate terminals/processes with their own credentials. Default ports are 8083/8084. The APIs are synthetic local-development surfaces; no authentication platform or public deployment is introduced.

Notification uses a short READ COMMITTED transaction: INSERT ON CONFLICT DO NOTHING RETURNING, then a separate SELECT if a competing identity exists. Compare parsed purchase UUID/kind, preserving the original receipt/time. The transaction proxy commits before the controller returns success. No SELECT-before-INSERT race, JVM lock/cache, overwrite, or caught uniqueness error followed by queries in an aborted transaction is used. A timeout/unavailable response does not prove an earlier write failed; retry with the same identity.

### D verification

From the repository root, with Docker running:

```powershell
$env:MAVEN_USER_HOME = 'D:\agies\.m2'
.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B -pl services/payment-simulator,services/notification-service -am test
.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B verify
```

D full verification (historical): **105 tests, zero failures/errors/skips**. Payment 34, Notification 39, Inventory regression 31, Checkout startup 1. Flyway validation, real PostgreSQL constraints/role isolation, database outages, two-instance duplicate races, waiting behind uncommitted rows, and application-context restart were tested. Reports are under each module's `target/surefire-reports`; logs are ignored under `logs/m1.2-d-*.log`. Testcontainers provisions and cleans disposable environments; no manual database is needed for automated tests.

The two Notification instances have independent Spring contexts/HTTP servers/pools in one test JVM. Restart closes/recreates one full application context while preserving PostgreSQL; this is not an OS-process crash or complete deployment restart experiment. Full process/deployment reproducibility remains M1.4. At that historical M1.2-D run, dedicated full OpenAPI validation was unavailable; subsequent B/D validation evidence is recorded below. That run checked response fields, statuses, enums, nulls and errors without changing contracts.

## Checkout development (M1.2-E)

GET `/api/v1/purchases/{purchaseId}` reads the complete local purchase snapshot. Strict UUID validation returns 400 INVALID_REQUEST; missing identity returns 404 PURCHASE_NOT_FOUND. Storage loss/timeouts return 503 SERVICE_UNAVAILABLE; unexpected failures return sanitized 500 INTERNAL_ERROR. Missing state never becomes a failed or successful purchase. All eleven contract properties are returned; amountMinor/currency remain explicit nulls until established together. GET performs no state updates or remote lookups. Purchase POST is absent.

Provision `aegis_checkout` and separate `aegis_checkout_migrator`/`aegis_checkout_app` credentials manually, outside the application. The migrator owns its schema/objects; runtime grants are CONNECT on that database, USAGE on its schema, and SELECT on purchase only. Revoke PUBLIC connection/schema-create privileges and cross-database access; grant no INSERT/UPDATE/DELETE/TRUNCATE/DDL or migration-history access to the runtime role. Before initial migration, the owner may set default SELECT privileges for this schema, then narrow them to purchase after migration. Tests grant SELECT only on purchase after owner migration. No grants or roles are automatically provisioned in application migrations.

Set `DB_URL` (default jdbc:postgresql://localhost:5432/aegis_checkout), `DB_USER` (default aegis_checkout_app), `DB_PASSWORD`, `MIGRATION_USER`, `MIGRATION_PASSWORD`, and optional `PORT` (8081) separately for this process. No passwords have defaults.

```powershell
$env:MAVEN_USER_HOME = 'D:\agies\.m2'
.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B -pl services/checkout-service -am test
.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B -pl services/checkout-service -am package
java '-Duser.timezone=UTC' -jar services/checkout-service/target/checkout-service-0.1.0-SNAPSHOT.jar
```

Checkout's V1 creates only the purchase read model and primary-key index, with no seed records. Sixteen hypothetical test-only snapshots cover every valid state/step/flag/price combination, including long monetary and integer quantity boundaries. They do not prove payment success, stock commitment, or executed workflows. The default empty database therefore returns 404 for purchase queries. Full provisioning/Compose remains M1.4; no purchase creation API exists yet.

Database CHECK constraints protect static representations, including paired positive INR amounts, contract snapshot combinations and finite ordered timestamps. They cannot prove cross-service evidence or legal historical transitions. M1.3 must separately add durable intent, guarded transitions, stable operation identities and recovery obligations through new migrations.

E verification: **62 Checkout tests; 166 full-reactor tests, zero failures/errors/skips**. Checkout includes 8 unit, 8 MVC, 45 PostgreSQL/application/migration/isolation, and 1 real storage-loss case. All existing service regressions pass. The matrix test checks 400 candidates (16 valid, 384 rejected) within one test; these are not 400 independently counted tests. The standalone executable JAR started against disposable PostgreSQL with separate owner/reader roles and no purchase seed records. See D-014 in [DECISIONS.md](docs/DECISIONS.md) for commands, corrected initial failures, limitations and changed-file inventory. Logs: `logs/m1.2-e-*.log`; XML reports: `services/*/target/surefire-reports/`. E and M1.2 were subsequently accepted for progression. F audit evidence is summarized below; M1.3-A is design only.

## M1.2 acceptance and M1.3-A design status

The user accepted M1.2 for progression to M1.3-A. The 21 October audit verified 166 tests with zero failures/errors/skips and four independent packaged starts; these are historical results, not a new run for the 24 October documentation work. No substantial foundation redesign was identified. The audit's initial JAR lock came from a stale agent-owned smoke process; it was removed and the reactor rerun passed.

B now hardens Payment timestamps through V2 and runs isolated dedicated OpenAPI validation. Existing five endpoints retain their M1.2 behavior; C adds only the four Inventory reservation handlers.

[The M1.3-A proposal](docs/M1_3_TRANSACTION_DESIGN.md) covers workflow ordering, safety/liveness, state transitions, durable identities, rejection retention, concurrency, compensation, recovery and proposed contract deltas. The user accepted the refined baseline, accepted B/C for progression and authorized D only; E and later remain unauthorized.

## M1.3-B persistence foundations

Three new service-owned `V2__transaction_foundations.sql` migrations add Checkout key/workflow/intent/observation/notification-intent storage; Inventory request outcomes and reservation snapshots; and Payment finite timestamp guards, immutable policy and refund storage. Applied V1 migrations are untouched. No sample purchases/payments/refunds are inserted on startup.

New internal repositories support canonical replay/conflict, atomic storage admission, mappings and fenced observation writes. These are not registered HTTP mutations. At B, Inventory allocation/conservation/expiry execution was unimplemented; C adds it as described below. D now executes synthetic charge/full-refund outcomes. Checkout orchestration, workers and notification dispatch remain unimplemented. Payment admission persists PENDING metadata; later D execution must resolve under its encompassing local transaction. No success is fabricated by B.

Manual runtime privileges stay minimal: existing reads need their existing SELECT grants. Only when internal B writer primitives are deliberately used, grant Checkout SELECT/INSERT on purchase, purchase_key, purchase_workflow, workflow_intent and workflow_observation plus UPDATE on purchase_workflow/workflow_observation only; Inventory now needs the exact C grants in Manual Inventory development above; Payment now needs the exact D grants listed above, including narrowly scoped state/timestamp updates. Do not grant DELETE/TRUNCATE/DDL, migration-history writes or cross-database access. Tests use broader business-table UPDATE grants specifically to exercise guarded/illegal updates. Migrator ownership remains separate; application migrations create no roles/databases. No complete deployment/provisioning script is introduced.

Build/test command remains `.\mvnw.cmd -B verify`. This workspace uses `$env:MAVEN_USER_HOME='D:\agies\.m2'` and `$env:MAVEN_OPTS='-Dmaven.repo.local=D:/agies/.m2'` for its ignored local cache. Testcontainers creates disposable PostgreSQL environments; migration tests validate service-owned versions (Inventory now V1/V2/V3; its local-profile tests also include the repeatable catalog fixture). Existing query fixtures remain test-only; their cleanup cascades across new service-local foreign keys.

Dedicated contract tool is isolated at `.tools/openapi-validator` (ignored), not an application dependency. `openapi-spec-validator 0.9.0` checks all four OpenAPI3.1 specifications; `jsonschema 4.26.0` checks 25 schema examples. Specification validation does not certify an unimplemented route or prove distributed safety. See D-017 for actual command/test evidence and the changed-file inventory.

B final verification: **231 tests, zero failures/errors/skips** (Checkout85, Inventory49, Payment58, Notification39), including65 new PostgreSQL foundation cases. V1-to-V2 data preservation and invalid legacy timestamp rejection passed. Full reactor and independent changed-service packaging passed; four JARs contain current migrations and no test fixtures. Final log: `logs/m1.3-b-final-verified.log`; contracts: `logs/m1.3-b-final-contracts.log`. B was subsequently accepted for progression by the explicit C authorization. See C evidence below; C was subsequently accepted for progression by D authorization after baseline verification.

## M1.3-C reservation behavior

Use the four Inventory contracts listed above. New identities bind purchaseId/sku/quantity permanently. Replays preserve the original price, expiration and established outcome; stock/price changes cannot turn a rejected identity into an allocation. Conflicts use RESERVATION_ID_REUSED or PURCHASE_RESERVATION_EXISTS. ACTIVE allocation transfers available to reserved; commit transfers reserved to sold; release/expiry transfers reserved to available exactly once. Terminal states are immutable. A commit at/after the deadline establishes EXPIRED and returns 409 RESERVATION_EXPIRED after cleanup commits; release at/after deadline returns 200 EXPIRED. COMMITTED replay is 200 even after the deadline.

GET may show overdue ACTIVE: reads do not mutate stock. Idle reservations retain reserved stock until a command reclaims them; autonomous cleanup belongs to F. A timeout means the mutation outcome may be unknown: retry the original identity/payload. None of these operations provides cross-service atomicity or authenticates callers. See D-018 in [DECISIONS.md](docs/DECISIONS.md) for verification, limitations and pending acceptance.

Final C verification (2026-10-25): `.\mvnw.cmd -B verify` passed **311 tests, 0 failures, 0 errors, 0 skips**: Checkout85, Inventory129, Payment58, Notification39. All231 previous tests remain, with80 new C cases. Inventory independent packaging and executable-JAR startup with PostgreSQL/narrow runtime grants passed. All four OpenAPI3.1 documents passed openapi-spec-validator0.9.0; six actual Inventory responses passed referenced JSON Schema/format checks with jsonschema4.26.0. That historical C evidence is in D-018; subsequent C acceptance and D implementation are recorded in D-019.

## M1.3-D synthetic Payment execution

Normal valid charge/refund admissions resolve to SUCCEEDED using retained AEGIS_SUCCESS_V1/NORMAL_SUCCESS policy. New identity201 and replay200 describe creation/replay, not a promised business success. Existing supported PENDING resolves only through matching PUT; GET stays read-only. Terminal states and timestamps are immutable; terminal replay never executes the policy again. Unsupported/missing/inconsistent policy leaves existing PENDING unchanged and returns sanitized INTERNAL_ERROR. No real money, provider or caller-selectable outcome controls exist.

Configure Payment separately with DB_URL, DB_USER, DB_PASSWORD, MIGRATION_USER, MIGRATION_PASSWORD and optional PORT. Runtime needs CONNECT/USAGE, SELECT/INSERT on payment/charge_policy/refund, UPDATE(state,decline_code,updated_at) on payment and UPDATE(state,updated_at) on refund. Grant no identity/policy/payload updates, DELETE/TRUNCATE/DDL/history access or sibling database connection. Migration owner remains separate. V3 freezes terminal metadata and preserves legacy rows. No migrations insert transaction fixtures. The trusted local HTTP-caller assumption is not authentication.

Only full INR refunds with RESERVATION_EXPIRED are accepted. The original charge stays SUCCEEDED after refund. An established FAILED refund remains FAILED and blocks replacement identities; future Checkout must retain that compensation obligation. A timeout/missing acknowledgement never establishes decline or failed refund: reuse the original identity/payload.

Run `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B -pl services/payment-simulator -am verify` for targeted tests, or `.\mvnw.cmd '-Dmaven.repo.local=D:/agies/.m2' -B verify` for all services. Docker Linux containers are required; Testcontainers provisions disposable PostgreSQL. See D-019 in [DECISIONS.md](docs/DECISIONS.md) for actual results, scope and limitations. D remains pending user acceptance; E has not begun.

Final D verification (2026-11-29): **396 full-reactor tests, 0 failures, 0 errors, 0 skips** (Checkout85, Inventory129, Payment143, Notification39). Targeted Payment verify passed143; all311 baseline cases remain plus85 new D cases. Independent packaging and corrected actual-JDK startup/cleanup passed with an empty migrated PostgreSQL database and narrow runtime grants. All4 OpenAPI specs and9 actual response samples validated. A smoke-launcher child-JVM lock initially blocked repackage; it was positively identified/removed and the helper corrected before final successful checks. See D-019 for commands, exact evidence and limitations. D is ready for review, not accepted automatically.
