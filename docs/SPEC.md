# Fitness Club — specification (Domain D6 + Engineering task I7)

## Entities
- Trainer: id (UUID), fullName, email (unique), specialization (optional), version.
- Member: id (UUID), fullName, email (unique), phone (optional), version.
- ClassSession: id (UUID), name, trainer (ManyToOne), startTime (Instant), durationMinutes, endTime (Instant, computed by the service as startTime + duration, stored in DB), capacity, status (SCHEDULED | COMPLETED | CANCELLED), version (@Version).
- Enrollment: id (UUID), session, member, status (ACTIVE | CANCELLED), enrolledAt (Instant). UNIQUE (session_id, member_id).
- ReportTask (I7): id (UUID), type, status (PENDING | RUNNING | DONE | FAILED), periodFrom/periodTo (LocalDate), resultJson (TEXT), errorMessage, createdAt, startedAt, finishedAt, version.

## REST API (all under /api)
- Trainers, Members, Sessions: POST (201 + Location), GET /{id}, GET list (paginated, sort whitelist, invalid page/size/sort -> 400), PUT /{id}, DELETE /{id} (204).
- GET /api/sessions?trainerId=&date=&status= (all optional; `date` = ISO date interpreted in the app time zone, property `app.zone`, default UTC). Use JPA Specifications (avoid PostgreSQL null-parameter typing problems).
- POST /api/sessions/{id}/enrollments  body {memberId} -> 201, Location /api/sessions/{id}/enrollments/{memberId}
- GET /api/sessions/{id}/enrollments -> list of enrollments
- DELETE /api/sessions/{id}/enrollments/{memberId} -> 204
- POST /api/sessions/{id}/complete -> 200 SessionResponse
- POST /api/sessions/{id}/cancel -> 200 SessionResponse
- I7: POST /api/reports/trainer-workload  body {from, to} (LocalDate, from <= to, max range 366 days) -> 202 Accepted, Location /api/reports/{id}, body {id, status}
- I7: GET /api/reports/{id} -> 200 {id, status, createdAt, startedAt, finishedAt, result (when DONE), error (when FAILED)}; 404 if unknown.

## Business rules (services)
Session create/update:
- trainer must exist; capacity >= 1; durationMinutes in 15..480; startTime must be in the future at creation.
- A trainer's sessions must not overlap in time: intervals are half-open [start, end), back-to-back is allowed, CANCELLED sessions do not block, on update the session itself is excluded. Checked in the service (clear 409) AND enforced in the DB by an exclusion constraint (btree_gist, trainer_id WITH =, tstzrange(start_time, end_time) WITH &&, WHERE status <> 'CANCELLED'). DB violation also maps to 409.
- Update only for SCHEDULED sessions; new capacity must be >= number of ACTIVE enrollments. PUT never changes status.
- Delete a session only if it has no enrollments, otherwise 409.
Trainer delete: 409 if the trainer has sessions. Member delete: 409 if the member has enrollments. Duplicate email -> 409.
Enroll:
- session must be SCHEDULED; now <= startTime - 2 hours; member must exist; member not already enrolled (409); ACTIVE enrollments < capacity (409).
- Load session with lock mode OPTIMISTIC_FORCE_INCREMENT so concurrent enrolments conflict on @Version (-> 409 via optimistic-lock handler).
Unenroll: session must be SCHEDULED; now <= startTime - 2 hours; enrollment must exist (404). The enrollment row is deleted.
Complete: only from SCHEDULED. Cancel: only from SCHEDULED; in the SAME transaction all ACTIVE enrollments of the session become CANCELLED.
Any other transition -> 409 (InvalidStateTransition).

## I7 — asynchronous report
- POST creates ReportTask(PENDING) in a committed transaction, publishes a domain event, returns 202 immediately.
- A worker bean method annotated `@Async("reportExecutor")` + `@TransactionalEventListener(phase = AFTER_COMMIT)` processes it: PENDING -> RUNNING -> DONE (or FAILED with error message). Every status change is its own short transaction in ReportTaskService (not inside the long computation).
- Dedicated bounded `ThreadPoolTaskExecutor` bean `reportExecutor` (core/max/queue from properties), `@EnableAsync` in config, wait for tasks on shutdown.
- The "long operation" is a trainer-workload report for the period: per trainer — sessionsTotal, scheduled, completed, cancelled, totalEnrolled (ACTIVE), averageFillRate (0..1, 2 decimals). A configurable artificial delay `app.report.simulated-delay` (Duration, default PT0S) simulates a long computation.
- Result is stored as JSON text and returned as a typed record in the GET response.
