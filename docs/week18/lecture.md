# Week 18 – Final Lecture Notes: Architecture, Security, Transactions and Release Defense

**Student:** Stephanie Mhay D. De Leon (2510576) · **Branch:** `finals` (from `week17`) · **Repo:** https://github.com/stepanotchie/webdev2

## 1. Architecture and request trace (my design)

Pet Clinic is a deliberate **modular monolith**: one Spring Boot process serves the vanilla JS frontend (`src/main/resources/static`) and the `/api/**` REST API on the same origin. I chose this over a split SPA+API deployment because session-cookie authentication is simplest and safest same-origin: the `HttpOnly` session cookie rides every request automatically, `SameSite=Lax` behaves predictably, and no CORS credentials matrix has to be reasoned about in production (`CORS_ALLOWED_ORIGINS` defaults to empty in `prod`).

Request path for `GET /api/pets?species=dog&page=0&size=5`:

1. **Browser** — `static/js/api.js` `apiFetch()` attaches `Accept: application/json`, credentials, and for writes the `X-CSRF-TOKEN` header from `GET /api/auth/csrf` (token cached, rotated on login).
2. **Security filter chain** (`security/SecurityConfig.java`) — resolves the session, enforces CSRF on mutations, then `authorizeHttpRequests`: anonymous → `401` via `SecurityResponseHandlers`, authenticated-but-wrong-role → `403`.
3. **Controller** (`controller/PetController.java`) — binds query params (`species`, `page`, `size` capped, `sort`, `direction`), returns `Page<PetDTO>`; never exposes the `Pet` entity.
4. **DTO boundary** (`dto/request|response`) — `CreatePetRequest`/`UpdatePetRequest`/`PatchPetRequest` carry Bean Validation (`@NotBlank`, trimmed `@Size`, `@Email`, `@Min`); `PetDTO` is the only shape that crosses the wire.
5. **Service** (`service/PetService.java`) — business rules: trim/normalize, microchip uniqueness → `409`, owner existence → `404`, delete-policy (pets with vaccination records refused) → `409`.
6. **Repository/JPA** (`repository/PetRepository.java`) — Spring Data derived queries + `Pageable`; entities map to the maintainer-owned schema.
7. **MySQL** — HikariCP connects as `clinic_app` (DML only, no DDL); Hibernate `ddl-auto=validate` verifies agreement at boot.
8. **Errors** — `exception/GlobalExceptionHandler` maps domain exceptions to one `ErrorResponse` JSON shape (`status/message/timestamp/errors`) with semantic codes `400/401/403/404/409`; stack traces never leave the server; `ApiRequestIdFilter` adds `X-Request-Id` for log correlation.

HTTP decisions: `201`+`Location` on create, `200` on read/update, `204` on delete, `401` unauthenticated, `403` authenticated-but-denied (role **or** CSRF — deliberately indistinguishable in shape, distinguished in logs by category), `404` missing resource, `409` business conflict, `400` validation/business-param.

## 2. Authentication, authorization and security reasoning

- **Passwords:** BCrypt adaptive hashing (`PasswordEncoder`), cost 12, stored in `staff_account.password_hash`; raw passwords exist only in env vars during one-time `provision` profile runs and are never committed or shown.
- **Sessions:** server-side `HttpSession`; the session id lives in an `HttpOnly`, `SameSite=Lax`, `Secure`(prod default) cookie with 30-minute timeout. Logout `POST /api/auth/logout` invalidates server-side — replaying the old cookie yields `401` (UAT6).
- **CSRF:** synchronizer-token pattern — `GET /api/auth/csrf` issues a token bound to the session; every mutation must echo it in `X-CSRF-TOKEN`. The token **rotates on login**, so clients re-fetch it (my own UAT script hit this — `403` until refreshed; documented in `API.md`). Missing token → `403` before auth checks; this is why anonymous `POST` returns `403` not `401`.
- **Roles:** `READER` (GET only) vs `MANAGER` (all writes) enforced by `@PreAuthorize("hasRole('MANAGER')")` **and** URL rules — hidden UI buttons are never the only barrier; direct API calls get `403` (UAT3).
- **Ownership:** owners are shared clinic staff records, not per-user tenants, so row-level ownership checks don't apply; the role boundary is the enforced ownership model here.
- **Database identity:** runtime connects as `clinic_app` — `SELECT/INSERT/UPDATE/DELETE` on five tables, `SELECT` on `staff_account`, **no** `CREATE/ALTER/DROP/GRANT`, no view access. Schema changes are a maintainer activity (`db/*.sql` + `access_control.sql` template), never runtime.

## 3. Business rules and transaction explanation

The core invariant: **one vaccination = one `vaccination_record` row AND exactly one `stock_doses` decrement — atomically.** `VaccinationService.vaccinate()` is `@Transactional`: it reads the vaccine `SELECT … FOR UPDATE` (InnoDB row lock serializes concurrent vaccinations of the last dose — the second waiter sees stock 0 and gets `409`), computes `doseNumber = max+1` under the same lock, decrements stock, inserts the record via `saveAndFlush`, then commits or rolls back as a unit. Failure proof: Bordetella (`stock_doses=0`) → `409` and DB verification shows stock, record count and per-pet rows all unchanged (UAT5). The week-16 MySQL integration test MY2 proves the harder case — an exception *after* both writes flush still rolls back both (post-write hook, disabled in prod).

Delete policies are deliberate `ON DELETE RESTRICT` + service guards: pets with history and owners with pets return `409` — medical history is never silently cascade-deleted.

## 4. Testing, debugging and release rationale — and my diagnoses

21 automated tests, all passing on `finals` (`docs/week18/evidence/mvnw_test_finals.txt`): 10 service unit tests (Mockito — business math in isolation), 8 API/security tests (real `SecurityConfig` chain on H2 — statuses, CSRF, session lifecycle), 3 real-MySQL integration tests on disposable `webdev2_clinic_test` (commit, post-write rollback, constraint enforcement). I know each layer's blind spot: mocks can't prove FK/CHECK/collation, H2 can't prove InnoDB locking, API tests can't prove browser behavior — which is why the release also has the executed UAT transcript and the restore rehearsal. Full matrix: `docs/week16/test_matrix.md`, `infoman1/week16/test_matrix.md`.

**Defect I diagnosed and fixed (week 16, D-series):** duplicate-resource handling originally surfaced as a generic `500`/data exception instead of a semantic `409`. Root cause: the service checked-then-inserted without relying on the unique constraint, and the constraint violation wasn't translated. Fix at the responsible layer — catch the duplicate path, throw `DuplicateResourceException` → `GlobalExceptionHandler` → `409` `ErrorResponse`; regression covered by API test. During week 17 UAT I also diagnosed a *process* defect: writes landing in `webdev2_clinic_restore_check` because a stale jar held port 8080 — caught by `AUTO_INCREMENT`/row-count mismatch, fixed by verifying the `Database JDBC URL` in the startup log (now a documented maintainer step).

**Release tradeoff:** I kept `ddl-auto=validate` + maintainer-owned SQL rather than `update` — schema changes become reviewed, ordered, reversible-by-reinstall operations and the runtime identity stays least-privilege; the cost is no automatic migrations (accepted, documented). Monolith+same-origin vs split deployment traded deployment simplicity for giving up independent frontend scaling — right-sized for this system.

## 5. Individual technical communication

I designed and implemented the full stack solo: schema/seed/views SQL, JPA entities and repositories, DTOs + Bean Validation, the service transaction boundary incl. `FOR UPDATE` locking, the Spring Security session/CSRF/role chain, the vanilla JS UI with loading/empty/error states, the three-layer test suite, the `prod` profile hardening, all docs, and the executed UAT/backup-restore evidence. My honest limitations are listed in `docs/week18/submission.md` §Known limitations.
