# Week 16 (F4) – Defects, Hardening and Tested Risks

**Student:** Stephanie Mhay D. De Leon (2510576)  
**Course:** WEBDEV2  
**Branch:** `week16`

Three genuine defects were found and fixed at the responsible layer. Hardening changes that were not bugs are listed separately in §2 so that nothing is presented as a defect that was not one.

---

## 1. Defects (reproduction → root cause → fix → retest)

### D1 – Pet API gave wrong statuses for optional/padded/case-variant input (backend)

- **Reproduction:** `POST /api/pets` with (a) `"contactEmail": ""`, (b) `"name": " A "`, (c) `"microChipNumber": "mc-1001"` (existing chip is `MC-1001`), (d) a `contactEmail` longer than 100 characters.
- **Expected:** (a) saved with `contactEmail = null`, 201; (b) 400 validation error; (c) friendly 409 duplicate message; (d) 400.
- **Actual:** (a) and (b) passed Bean Validation (`@Email` accepts `""`; `@Size(min = 2)` counted the spaces) and were rejected later by MySQL `chk_pet_contact` / `chk_pet_name`, so the client got a generic 409 instead of 201/400. (c) bypassed the case-sensitive Java check and relied on MySQL's case-insensitive `uk_pet_microchip`. (d) had no length rule.
- **Root cause (layer = backend DTO validation + service normalization + repository):** `PetService` did not trim or normalize like `OwnerService` does, the DTOs lacked `@Size(max = 100)` on `contactEmail`, and `PetRepository.existsByMicroChipNumber` was case-sensitive while the database is not.
- **Fix:** `CreatePetRequest`, `UpdatePetRequest`, `PatchPetRequest` (`@Size(max = 100)`); `PetService` (trim, blank email → `null`, trimmed-length check → `InvalidRequestException` 400); `PetRepository` (`existsByMicroChipNumberIgnoreCase`, `…IgnoreCaseAndIdNot`). Nothing was changed in the frontend to hide the symptom.
- **Retest:** `PetServiceTest` (SU4–SU7) and `SecurityAndApiIntegrationTest` AS5, AS6, AS7 pass.

### D2 – MySQL constraint test asserted the wrong exception type (test code, found by run 1)

- **Reproduction:** first unfiltered `.\mvnw.cmd test` (6 Dec 2026, 23:02): 21 run, **1 failure**, `VaccinationMySqlIntegrationTest.mysqlEnforcesForeignKeyRestrictAndCheckConstraints:180` – expected `DataIntegrityViolationException`, was `UncategorizedSQLException` (SQL state HY000, **error code 3819**) for `UPDATE vaccine SET stock_doses = -1 WHERE id = 4`. Output kept in `evidence/mysql_run1_before_fix.txt`.
- **Expected vs actual:** MySQL must reject the negative stock – and it did. Only the Java exception class differed from what the test assumed.
- **Root cause (layer = the test, not the application):** Spring's JDBC error translation maps MySQL duplicate-key and foreign-key codes (for example 1062, 1451) to `DataIntegrityViolationException`, but has no mapping for 3819 (`ER_CHECK_CONSTRAINT_VIOLATED`), so `JdbcTemplate` throws the generic `UncategorizedSQLException`.
- **Fix:** `VaccinationMySqlIntegrationTest` – CHECK cases now assert a `DataAccessException` whose root cause is `SQLException` with `getErrorCode() == 3819` (so it still proves *MySQL's CHECK* said no), and every case also asserts the row is unchanged afterwards (Buddy still exists, stock of Bordetella still 0, no `bad.user`). The FK case still expects `DataIntegrityViolationException` (error 1451).
- **Retest / regression:** full suite run 2 (`evidence/full_suite_run2.txt`, 7 Dec 2026): **21 run, 0 failures, 0 errors, 0 skipped** (`BUILD SUCCESS`). No production code was touched; MY1 (commit) and MY2 (rollback) passed in both runs.

### D3 – Tabs not keyboard-navigable, tab bar and form fields overflowed on narrow screens, stale banners (frontend)

- **Reproduction (found by reading `app.js`/`styles.css` against the keyboard and small-viewport requirement, then checked in UAT8):** `.tab` buttons only had a `click` handler, so ArrowLeft/ArrowRight/Home/End did nothing on the `role="tablist"`; `.tabs` had no wrapping and inputs had a fixed `min-width`, so a 375 px viewport scrolled horizontally; a success/error banner stayed visible after switching tabs.
- **Expected vs actual:** arrow keys move between visible tabs; no horizontal page scroll at 375 px; banners cleared when the tab changes.
- **Root cause (layer = frontend):** missing `keydown` handling and responsive CSS.
- **Fix:** `src/main/resources/static/js/app.js` (arrow/Home/End handling over visible tabs, flash banners cleared in `selectTab`), `src/main/resources/static/css/styles.css` (`flex-wrap` on `.tabs`, `max-width: 100%` on inputs, `@media (max-width: 520px)` rules).
- **Retest:** UAT8 – **PASS** (`ArrowRight`/`ArrowLeft` moved between tabs; at `375x700` max visible control right edge was `325.41px <= 360px` with zero horizontal scroll), `evidence/uat8_vaccinate_mobile.png`.

---

## 2. Hardening changes (not defects)

| ID | Change | Why | Verified by |
|---|---|---|---|
| H1 | The week-14 runtime switch `FAIL_AFTER_WRITE` was replaced by the interface `VaccinationPostWriteHook`. Production has no implementation (no-op); `TestVaccinationPostWriteHook` exists only under `src/test` with `@Profile({"test","mysql-test"})`. | A release build must not contain a switch that can crash a commit on purpose; the rollback test still needs a failure *after* both writes. | SU1–SU3, MY2, `application*.properties` set `app.workflow.fail-after-write=false` |
| H2 | `ApiRequestIdFilter` adds an `X-Request-Id` header and an MDC `requestId` to every log line; `GlobalExceptionHandler` and `SecurityResponseHandlers` log only `category`, status and the operation name; `server.error.include-*` are `never`. | Correlate a user's failure with a server log without logging passwords, cookies, CSRF tokens or request bodies, and without exposing stack traces. | AS1 asserts the header; log lines in `evidence/full_suite_run2.txt` |
| H3 | `db/week16_test_db.sql` now uses database-level DML grants on `webdev2_clinic_test.*`. | Table-level `GRANT` fails with ERROR 1146 while the tables do not exist yet, so the documented setup order could not work from a clean MySQL. | Follow `checkpoint.md` §2 on a fresh test database |

---

## 3. Remaining tested risks and limitations

| # | Risk / limitation | Mitigation today | Status |
|---|---|---|---|
| R1 | Two clients taking the last dose at the same time | `VaccineRepository.findByIdForUpdate` locks the vaccine row (`SELECT … FOR UPDATE`) until commit/rollback | Explained, not stress-tested with threads |
| R2 | No login rate limiting or account lock-out | BCrypt cost 12, generic 401 message | Out of scope for this release |
| R3 | HTTP sessions are in memory | Single instance, 30 min idle timeout, `HttpOnly`, `SameSite=Lax` | Acceptable for a single-node project |
| R4 | A CHECK violation reaches Java differently depending on the access path (D2: `JdbcTemplate` gives `UncategorizedSQLException`; `GlobalExceptionHandler` only maps `DataIntegrityViolationException` to 409) | API validation and `PetService` normalization stop invalid values before MySQL (D1); the generic 500 handler returns a safe message | API-level test against MySQL for a CHECK violation not written |
| R5 | API/security tests run on H2 | MySQL-specific behaviour (collation, locking, constraints, privileges) is covered separately by the MySQL suite and INFOMAN1 week 16 evidence | By design |
| R6 | Browser acceptance is manual, not automated | Eight written cases with screenshots | By design |
