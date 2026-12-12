# Fitness Club

Fitness Club is a Java 25 / Spring Boot 4.1.2 REST API for managing trainers, members, class sessions, enrollments, and asynchronous trainer-workload reports. PostgreSQL 18 is the only supported database; Flyway owns the schema.

## Requirements

- JDK 25
- Maven 3.9+
- Docker with Docker Compose (required for PostgreSQL and Testcontainers integration/E2E tests)

## Run locally

Start PostgreSQL with the supplied Compose file:

```shell
docker compose up -d
```

The default connection is `jdbc:postgresql://localhost:5432/fitnessclub` with username and password `fitnessclub`. Override `DB_URL`, `DB_USERNAME`, or `DB_PASSWORD` to use another database.

Run the application:

```shell
mvn spring-boot:run
```

Flyway applies migrations on startup. Hibernate validates the resulting schema; it does not create or update tables. Stop the local database with `docker compose down`.

The default application zone is UTC. Report calculation delay defaults to `PT0S`; the bounded report executor defaults to core size 2, maximum size 4, and queue capacity 50.

## API

All endpoints are under `/api`. JSON request and response bodies use records.

| Method | Path | Purpose | Success |
|---|---|---|---|
| `POST` | `/api/trainers` | Create trainer | `201 Created` + `Location` |
| `GET` | `/api/trainers/{id}` | Get trainer | `200 OK` |
| `GET` | `/api/trainers` | Paginated trainer list | `200 OK` |
| `PUT` | `/api/trainers/{id}` | Update trainer | `200 OK` |
| `DELETE` | `/api/trainers/{id}` | Delete trainer without sessions | `204 No Content` |
| `POST` | `/api/members` | Create member | `201 Created` + `Location` |
| `GET` | `/api/members/{id}` | Get member | `200 OK` |
| `GET` | `/api/members` | Paginated member list | `200 OK` |
| `PUT` | `/api/members/{id}` | Update member | `200 OK` |
| `DELETE` | `/api/members/{id}` | Delete member without enrollments | `204 No Content` |
| `POST` | `/api/sessions` | Create a future session | `201 Created` + `Location` |
| `GET` | `/api/sessions/{id}` | Get session | `200 OK` |
| `GET` | `/api/sessions` | Paginated list; optional `trainerId`, `date`, and `status` filters | `200 OK` |
| `PUT` | `/api/sessions/{id}` | Update a scheduled session | `200 OK` |
| `DELETE` | `/api/sessions/{id}` | Delete a session without enrollments | `204 No Content` |
| `POST` | `/api/sessions/{id}/complete` | Complete a scheduled session | `200 OK` |
| `POST` | `/api/sessions/{id}/cancel` | Cancel a scheduled session | `200 OK` |
| `POST` | `/api/sessions/{id}/enrollments` | Enroll `{ "memberId": "…" }` | `201 Created` + `Location` |
| `GET` | `/api/sessions/{id}/enrollments` | List session enrollments | `200 OK` |
| `DELETE` | `/api/sessions/{id}/enrollments/{memberId}` | Unenroll a member | `204 No Content` |
| `POST` | `/api/reports/trainer-workload` | Request `{ "from": "YYYY-MM-DD", "to": "YYYY-MM-DD" }` | `202 Accepted` + report `Location` |
| `GET` | `/api/reports/{id}` | Poll report task and read its result | `200 OK` |

List endpoints accept `page` (default `0`), `size` (default `20`, maximum `50`), and `sort=property,asc|desc`. Sort properties are whitelisted by resource. Session `date` uses ISO-8601 and the configured `app.zone`. Report date ranges are inclusive and may span at most 366 days.
Trainer, member, and session responses omit entity versions, and paginated responses omit the `first` and `last` fields.
Paginated responses contain `content`, `page`, `size`, `totalElements`, and `totalPages`.

### Status codes and errors

Errors use Spring `ProblemDetail` JSON with `type`, `title`, `status`, and `detail`. Bean-validation failures also include an `errors` array of field messages.

| Status | Meaning |
|---|---|
| `400 Bad Request` | Bean validation, malformed JSON, invalid UUID/enum/date, invalid pagination/sort, or invalid report period |
| `404 Not Found` | Unknown resource or route |
| `409 Conflict` | Business-rule violation, invalid state transition, duplicate email, database constraint, or optimistic-lock conflict |
| `500 Internal Server Error` | Unexpected failure, with a sanitized response detail |

Business-rule conflicts use `409` because the request conflicts with persisted state or a concurrency constraint and is not semantically invalid independent of the current resource state.

## Session state machine

```mermaid
stateDiagram-v2
    [*] --> SCHEDULED: create
    SCHEDULED --> COMPLETED: POST /api/sessions/{id}/complete
    SCHEDULED --> CANCELLED: POST /api/sessions/{id}/cancel
    COMPLETED --> [*]
    CANCELLED --> [*]
```

`COMPLETED` and `CANCELLED` are terminal. Only the service action methods perform these transitions; requests cannot set a status. Cancelling a session changes each `ACTIVE` enrollment to `CANCELLED`. Unenrollment deletes its enrollment row.

## Design decisions

### Anemic Domain Model and guarded transitions

Entities are immutable-style data holders containing persistence data and mappings only, with no setters or mutator methods. Business rules and state transitions live in transactional services, keeping invariants in one place and making them unit-testable without a persistence context. A state change builds a new entity instance with the same id and loaded `@Version`, then persists it with `repository.save(...)` (merge) and continues with the instance returned by `save`; carrying the loaded version preserves optimistic locking. Session and report status changes happen in dedicated service action methods; there is no generic status-update endpoint or status field in request DTOs. Controllers depend on services and DTO mappers, not repositories or entities.

### Conflict responses

Business-rule failures return `409 Conflict`, not `422 Unprocessable Content`, because they depend on current state (capacity, enrollment window, lifecycle state, uniqueness, overlap, or concurrent version). The same status is used for database constraint and optimistic-lock failures, giving clients one consistent conflict-handling path.

### Concurrency and overlap

`@Version` protects mutable state. Enrollment loads its session with `OPTIMISTIC_FORCE_INCREMENT` so concurrent enrollment attempts conflict instead of both relying on a stale capacity count. The service checks trainer overlap for a useful domain error; PostgreSQL's GiST exclusion constraint is the final safety net for concurrent writers. Session intervals are half-open, so back-to-back sessions are allowed; cancelled sessions do not block another session.

### Enrollment deletion and cancellation

Unenrollment is a hard delete because the specified operation removes that member's enrollment and no enrollment audit history is required. Session cancellation is different: active enrollment records are retained as `CANCELLED`, preserving the cancellation outcome and preventing re-enrollment for the same session/member pair.

### Asynchronous reports

Workload aggregation may be long-running, so the HTTP request only persists a `PENDING` task and returns `202 Accepted`; clients poll its `Location` until it reaches `DONE` or `FAILED`. The task is stored in PostgreSQL so its status and result survive ordinary request completion and are retrievable by ID.

The request publishes an event handled by a synchronous listener after transaction commit, ensuring the worker can read the committed task row. The listener dispatches through the worker's `@Async` proxy and marks the task `FAILED` with a safe message if the bounded executor rejects it. Status transitions use separate short service transactions rather than holding a transaction open during calculation. The worker applies any configured simulated delay before calling the calculator, so the wait does not hold a database connection; the calculator's read-only transaction covers only the report query. A bounded, dedicated executor limits worker threads and queued work and prevents report load from consuming an unbounded amount of application resources.

There is no restart recovery or retry scheduler: a process restart during calculation can leave a task in `RUNNING`. Operators may identify such tasks in the database; automated recovery is not currently implemented.

### Assumptions

- Both report endpoints treat `from` and `to` as inclusive local dates in `app.zone`; the 366-day limit counts both endpoints.
- `averageFillRate` is the arithmetic mean of each trainer's per-session active-enrollment/capacity ratio for sessions starting in the requested period. Cancelled sessions remain in the session count and contribute zero active enrollments.
- Trainers with no sessions in the requested period are included in the report with zero counts and a zero fill rate.
- The HTTP examples use dates in 2030 so their sample sessions remain future-dated; update those environment values when adapting the requests.

## Database schema and migrations

Hibernate is configured with `ddl-auto: validate`; database DDL is maintained only in `src/main/resources/db/migration`.

| Migration | Schema |
|---|---|
| `V1__init_schema.sql` | `trainers`, `members`, `class_sessions`, and `enrollments`; UUID primary keys, foreign keys, unique email and session/member constraints, status/duration/capacity checks, versions, and foreign-key indexes |
| `V2__session_trainer_no_overlap.sql` | Enables `btree_gist` and excludes overlapping non-cancelled time ranges for the same trainer |
| `V3__report_tasks.sql` | Persists asynchronous report task state, period, JSON result, error, timestamps, and version |

All event timestamps use `TIMESTAMPTZ`. `class_sessions` stores `end_time`, computed by the service as start plus duration. PostgreSQL 18 is required for local development and integration testing.

Because the migrations were edited in place, a local database must be recreated with `docker compose down -v && docker compose up -d`.

## Tests

| Command | Scope |
|---|---|
| `mvn test` | Fast unit tests only; no Spring context or Docker |
| `mvn verify -Pintegration` | PostgreSQL/Testcontainers integration tests in `integration` |
| `mvn verify -Pe2e` | Random-port HTTP E2E tests in `e2e` |
| `mvn verify` | Unit, integration, and E2E tests |
| `mvn -q clean verify` | Clean build and all three test levels |

Integration and E2E tests require Docker. Testcontainers uses PostgreSQL 18 and the same Flyway migrations as the application. Test data uses unique identifiers; the integration cleanup script runs before every integration test (and after the Spring Boot integration tests, while `@DataJpaTest` tests roll back their transactions).

## IntelliJ HTTP client

Open the files in `http/`, select the `local` environment from `http-client.env.json`, and run requests in this order:

1. `registration.http`
2. `session-lifecycle.http`
3. `negative-scenarios.http`
4. `pagination-filters.http`
5. `report-async.http`

The registration request handlers save created IDs in IntelliJ's global client variables for subsequent requests.

## Project structure

```text
src/main/java/com/example/fitnessclub/
  config/       Clock, report properties, async executor
  domain/       JPA data holders and status enums
  exception/    Domain exceptions and centralized messages
  repository/   Spring Data repositories and report projection
  service/      Business rules, transactions, report worker/calculator
  web/          Controllers, request/response DTOs, mappers, error handler
src/main/resources/
  db/migration/ Flyway schema migrations
  application.yml
src/test/java/com/example/fitnessclub/
  service/      Unit tests
  integration/  PostgreSQL/Testcontainers integration tests
  e2e/          HTTP-only end-to-end tests
http/           IntelliJ HTTP Client requests and local environment
docs/SPEC.md    Domain and API specification
```
