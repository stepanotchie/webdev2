# Week 16 (F4) – Lecture Notes: Layered Testing, Diagnostics and Release Hardening

**Student:** Stephanie Mhay D. De Leon (2510576)  
**Course:** WEBDEV2  
**Repo:** https://github.com/stepanotchie/webdev2  
**Branch:** `week16` (branched from `week15`, preserving all CRUD, workflow, and security features)

Until week 15, I verified my Pet Clinic manually through Postman, `curl` scripts, and browser clicks. That caught bugs, but it meant every code change forced me to repeat checks by hand. In week 16, I replaced manual-only checking with an automated, multi-layered test suite, fixed real root-cause defects I uncovered while auditing the layers, hardened configuration and logging, and prepared the release candidate.

---

## 1. Test strategy: testing at the right layer (and each layer's limitations)

I structured my tests across four layers so each question is answered by the tool built to prove it:

| Layer | What I used | What it proves | What it **cannot** prove (its limitation) |
|---|---|---|---|
| **1. Service unit tests** (`OwnerServiceTest`, `PetServiceTest`, `VaccinationServiceTest`) | JUnit 6 + Mockito (`@ExtendWith(MockitoExtension.class)`) | Business decisions in isolation: trimming/normalizing inputs, stock-zero `ConflictException`, delete-policy guards, and dose number math | Mocked repositories never execute SQL, so they **cannot** prove foreign keys, `CHECK` constraints, MySQL case-insensitive collations, or real transaction rollback |
| **2. Controller / API & Security tests** (`SecurityAndApiIntegrationTest`) | `@SpringBootTest` + `@AutoConfigureMockMvc` + Spring Security Test + H2 (`test` profile) | HTTP request binding, `@Valid` Bean Validation `400` payloads, JSON `ErrorResponse` shape, HTTP status codes, and the **real** `SecurityConfig` filter chain (401, role 403 vs CSRF 403, full login/logout session lifecycle) | H2 `MODE=MySQL` is still an in-memory approximation: it **cannot** prove MySQL `utf8mb4_0900_ai_ci` collation behavior, `SELECT ... FOR UPDATE` InnoDB locking, or `clinic_app` privilege limits |
| **3. Real MySQL integration tests** (`VaccinationMySqlIntegrationTest`) | `@SpringBootTest` + `@ActiveProfiles("mysql-test")` against `webdev2_clinic_test` | Real Spring `@Transactional` commit across `vaccine` + `vaccination_record`, real post-write failure **rollback**, and real MySQL `FOREIGN KEY` / `CHECK` enforcement | Does not test browser DOM state, JavaScript `fetch()` CSRF rotation, or keyboard/mobile layout |
| **4. Browser acceptance (UAT) & live security matrix** | Browser UI + `scripts/security-matrix.ps1` | End-to-end human workflow: login screen, table pagination/empty/error states, reload persistence, dialogs, small viewport, and keyboard tab navigation | Slower to run and fragile for testing deep unit edge cases |

My rule for choosing a layer is simple: **test business math with mocks, HTTP/security wiring with `MockMvc`, database atomicity and constraints with MySQL, and human usability in the browser.**

---

## 2. Transaction & security test validity (avoiding false positives)

### Rollback-test false-positive risk (`@Transactional` on tests)
If I annotate a Spring integration test method with `@Transactional`, Spring's test runner starts a transaction **before** the test method begins and rolls it back **when the test finishes**. That causes two dangerous false positives:
1. Inside `VaccinationService.vaccinate()`, `@Transactional` uses default `REQUIRED` propagation, so it silently joins the test's outer transaction instead of creating a real production commit boundary. Even if I forgot `@Transactional` on the service method, the test would still roll back at the end and fool me into thinking my service handles rollback!
2. If I read the database using the same `EntityManager` or connection inside the test transaction, I see uncommitted writes (dirty/local state) instead of what another client actually sees after commit/rollback.

**How my test avoids this (`VaccinationMySqlIntegrationTest`):**
- Neither the test class nor any test method has `@Transactional`.
- Every call to `vaccinationService.vaccinate(...)` goes through the real Spring AOP proxy, which opens, flushes, and either commits or rolls back its own MySQL transaction before returning to the test.
- To verify both outcomes, I use an independent `JdbcTemplate` (`independentJdbc`) to read `vaccine.stock_doses` and `vaccination_record` **outside** the service transaction before and after the service call.
- For the rollback test, `TestVaccinationPostWriteHook` throws `IllegalStateException` **after** `recordRepository.saveAndFlush(...)` has already sent both the `UPDATE vaccine` and `INSERT INTO vaccination_record` statements to MySQL. When the exception exits `vaccinate()`, Spring rolls back the real MySQL transaction, and `independentJdbc` confirms both tables retain their exact pre-test state (`DHPP` stock `18`, `6` records, `MAX(id) = 6`).

### The proxy / transaction boundary (why the unit test and the MySQL test answer different questions)
`@Transactional` and `@PreAuthorize` on `VaccinationService.vaccinate` only work when the call goes through the **Spring proxy** that wraps the bean. `VaccinationServiceTest` creates the service with `new`, so there is no proxy: no transaction, no role check, no rollback. That is exactly why it can prove the business decision (stock math, dose number, `ConflictException` when stock is 0) but **cannot** prove atomicity. In `VaccinationMySqlIntegrationTest` the service is `@Autowired`, so each call enters the proxy, which starts a MySQL transaction; the `UPDATE vaccine` and `INSERT vaccination_record` are flushed inside it; the `IllegalStateException` thrown by the test hook leaves the proxy as a `RuntimeException`, which is the default rollback trigger. The state is then read through a separate JDBC connection, so only committed data can be seen (MySQL's default isolation is `REPEATABLE_READ`, which hides uncommitted changes from other connections).

### Security test validity (filter chain and CSRF context)
Disabling Spring Security filters (for example `addFilters = false`) makes `MockMvc` blind to `SecurityConfig` and gives false confidence. In `SecurityAndApiIntegrationTest`:
- The full `SecurityConfig` filter chain stays **enabled**.
- When I test role enforcement (`READER` cannot `POST /api/pets`), I pass `.with(csrf())` alongside `@WithMockUser(username = "clinic.reader", roles = "READER")`. Because the CSRF token is valid, the `403` `"You do not have permission to do this."` can only come from authorization, not a missing token.
- Conversely, when I test CSRF enforcement (`MANAGER` without `.with(csrf())`), the role is valid (`MANAGER`) and the server answers `403` `"Security token missing or expired. Please try again."` — proving both checks independently.
- I also verify a real stateful `MockHttpSession` flow without `@WithMockUser`: `GET /api/auth/csrf` → `POST /api/auth/login` → `GET /api/auth/me` → rotated `GET /api/auth/csrf` → `POST /api/auth/logout` (`204`) → replaying the invalidated session returns `401`.

---

## 3. Root-cause diagnosis: API input mismatch hitting MySQL `CHECK` with `409`

- **Symptom & reproduction:** Sending `POST /api/pets` directly to the API with `"contactEmail": ""` (empty string) or `"name": " A "` (whitespace-padded single character) passed `@Valid` Bean Validation (`@Email` accepts `""`, and `@Size(min = 2)` counted the spaces on `" A "`), then crashed at MySQL with `DataIntegrityViolationException` from `chk_pet_contact` / `chk_pet_name`, returning `409 Conflict` instead of succeeding cleanly or returning `400 Validation failed`. Similarly, sending `"mc-1001"` bypassed `PetRepository.existsByMicroChipNumber` on case-sensitive checks before hitting MySQL's case-insensitive `uk_pet_microchip`.
- **Responsible layer:** Backend DTO validation and service normalization (`CreatePetRequest`, `UpdatePetRequest`, `PatchPetRequest`, `PetRepository`, `PetService`).
- **Fix:** Added `@Size(max = 100)` to `contactEmail` across all three Pet DTOs; normalized blank `contactEmail` to `null` and trimmed/checked `name`, `species`, and `microChipNumber` in `PetService`; and added `existsByMicroChipNumberIgnoreCase` / `existsByMicroChipNumberIgnoreCaseAndIdNot` in `PetRepository`.
- **Regression check:** `PetServiceTest` (unit) and `SecurityAndApiIntegrationTest` (MockMvc) verify that `contactEmail: ""` normalizes to `null` (`201`), `" A "` returns `400` instead of `409`, and `"mc-1001"` returns the friendly `409 DuplicateResourceException` message.

### Second diagnosis: my own MySQL constraint test failed on its first run
- **Symptom & reproduction:** the first unfiltered `.\mvnw.cmd test` (6 Dec 2026, 23:02) ran 21 tests with 1 failure: `mysqlEnforcesForeignKeyRestrictAndCheckConstraints:180` expected `DataIntegrityViolationException` but got `UncategorizedSQLException` (error code 3819) for `UPDATE vaccine SET stock_doses = -1`.
- **Responsible layer:** the test. MySQL rejected the statement correctly; Spring's JDBC error translation has no mapping for the CHECK error code 3819 (it does map foreign-key error 1451).
- **Fix:** assert a `DataAccessException` whose root `SQLException` has error code 3819, and assert the rows are unchanged afterwards. I did not loosen the test to "any exception", because that would also pass if the statement had failed for an unrelated reason.
- **Regression interpretation:** only test code changed. In run 1 the commit and rollback tests had already passed, so the second full run (`evidence/full_suite_run2.txt`) is a confirmation that all 21 tests pass together, not a new proof of the transaction behaviour.

---

## 4. Configuration isolation, test safety and logging decisions

- **Environment separation:**
  - `application.properties`: local dev defaults (`clinic_app`, `ddl-auto=validate`), explicit `server.error.include-stacktrace=never` / `include-message=never` / `include-exception=false`, and `app.workflow.fail-after-write=false`.
  - `application-prod.properties`: release profile requiring `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, enabling `SESSION_COOKIE_SECURE=true` by default, and locking `fail-after-write=false`.
  - `src/test/resources/application-test.properties`: isolated H2 `MODE=MySQL` database (`spring.config.import=` so tests never read local `.env`).
  - `src/test/resources/application-mysql-test.properties`: targets only the disposable `webdev2_clinic_test` database (`TEST_DB_URL`, `TEST_DB_USERNAME`, `TEST_DB_PASSWORD`).
- **Removing the runtime failure switch:** In week 14 I noted that `FAIL_AFTER_WRITE` belonged only in tests. In week 16 I replaced it with the `VaccinationPostWriteHook` interface: production has no failure bean, while `TestVaccinationPostWriteHook` is scoped strictly to `@Profile({ "test", "mysql-test" })` under `src/test/java`.
- **Database safety guard:** `VaccinationMySqlIntegrationTest` queries `SELECT DATABASE()` before resetting fixtures and aborts immediately if the target is not `webdev2_clinic_test`, ensuring tests can never wipe `webdev2_clinic`.
- **Safe, useful diagnostics (`ApiRequestIdFilter`, `GlobalExceptionHandler`, `SecurityResponseHandlers`):** Every request receives a short `X-Request-Id` stored in SLF4J `MDC` (`[%X{requestId}]`) alongside `op` and exception `category` (`VALIDATION`, `NOT_FOUND`, `DUPLICATE_CONFLICT`, `DATA_INTEGRITY`, `UNAUTHENTICATED`, `CSRF_REJECTED`, `ACCESS_DENIED`, `INTERNAL_ERROR`). Developer logs never print passwords, `Authorization` headers, cookies, CSRF tokens, or request bodies, and public `ErrorResponse` payloads never expose SQL details or Java stack traces.
