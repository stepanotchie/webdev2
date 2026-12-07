# Week 18 – Final Test Report (WEBDEV2 `finals`)

**Student:** Stephanie Mhay D. De Leon (2510576) · **Branch:** `finals` (tree identical to `week17` @ `8c16858` + `docs/week18/`)
**Environment:** Windows 11, JDK 25 (bytecode target 17), Maven wrapper 3.9.16, MySQL 26.7.0, schemas `webdev2_clinic` (release) / `webdev2_clinic_test` (disposable tests) / `webdev2_clinic_restore_check` (restore target)
**Run date:** 7 December 2026

## 1. Automated suite — executed on `finals`

Command: `.\mvnw.cmd test` → **21 tests, 0 failures, 0 errors, 0 skipped** (`evidence/mvnw_test_finals.txt`, surefire summaries):

| Layer | Class | Tests | Proves | Cannot prove |
|---|---|---|---|---|
| Service unit | `OwnerServiceTest`, `PetServiceTest`, `VaccinationServiceTest` | 10 | business rules, normalization, conflict/delete guards, dose math | real SQL, constraints, transactions |
| API/security | `SecurityAndApiIntegrationTest` | 8 | real filter chain: 401/403/CSRF, login/logout session, `ErrorResponse` shape, validation 400s | MySQL-specific behavior (uses H2) |
| MySQL integration | `VaccinationMySqlIntegrationTest` | 3 | real commit, post-write rollback, FK/CHECK enforcement on `webdev2_clinic_test` | browser/UI behavior |

## 2. Packaged release rehearsal — executed

| Check | Command / action | Result | Evidence |
|---|---|---|---|
| Clean build | `.\mvnw.cmd clean verify` | BUILD SUCCESS → `target/clinic-0.0.1-SNAPSHOT.jar` | `evidence/mvnw_clean_verify.txt` |
| Packaged start (prod) | `java -jar … --spring.profiles.active=prod` | Tomcat :8080, `Started ClinicApplication`, JDBC URL = `webdev2_clinic` | `evidence/packaged_jar_start.txt` |
| Restart persistence | stop process, restart, re-login | UAT5 vaccination row + stock 17 persisted; health UP | `evidence/packaged_jar_restart.txt`, `uat_api_transcript.txt` §UAT6 |
| Health endpoint | `GET /actuator/health` | `200 {"status":"UP"}`, details hidden | transcript + logs |

## 3. Release UAT — 6/6 scenarios executed against the packaged JAR

Full transcript with request/response bodies and direct `clinic_app` SQL verification: `evidence/uat_api_transcript.txt`; browser screenshots `uat1`–`uat4*.png`; narrative `docs/week17/uat.md`.

| Scenario | Result |
|---|---|
| UAT1 anonymous protection/login | Pass — 401s, sign-in page, login → MANAGER session |
| UAT2 authorized CRUD | Pass — create 201, read-back, patch, 409 duplicate, 400 validation, 409 delete-policy, 204→404 |
| UAT3 read-only denial | Pass — reader GET 200, all mutations 403 |
| UAT4 report/filter/pagination | Pass — species filter case-insensitive, 2-page paging, vaccination history, vaccine stock list |
| UAT5 transaction + failed rollback | Pass — DHPP commit (record id 7, stock 18→17); Bordetella 409 with zero DB change |
| UAT6 logout/restart persistence | Pass — logout 204 → 401s; restart → data intact |

## 4. Security matrix highlights (live, prod profile)

Anonymous `GET /api/pets` → `401`; anonymous mutation without CSRF → `403`; reader mutations → `403`; missing CSRF on authenticated write → `403`; `/actuator` exposes only `health` with `show-details=never`; error responses contain no stack traces (`include-*=never`).

## 5. Environment variables referenced (names only — no values)

`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `SERVER_PORT`, `SESSION_COOKIE_SECURE`, `FORWARD_HEADERS_STRATEGY`, `CORS_ALLOWED_ORIGINS`, `PROVISION_MANAGER_PASSWORD`, `PROVISION_READER_PASSWORD`, `TEST_DB_URL`, `TEST_DB_USERNAME`, `TEST_DB_PASSWORD`. All documented in `.env.example` and `docs/week17/setup.md` §3.

## 6. Remaining limitations

- In-memory sessions: restart ends sessions (data persists — verified).
- Backups manual (`mysqldump` rehearsed in INFOMAN1 `week18`, not scheduled; no PITR).
- Schema model is fresh-install reviewed SQL; no migration framework.
- HTTPS/cookie-secure verified by configuration (`SESSION_COOKIE_SECURE=true` prod default); the rehearsal ran plain-HTTP localhost with the documented `false` override.
- Local packaged rehearsal only; no public hosting (permitted by the brief).
- `mvnw_clean_verify.txt` is a UTF-16 PowerShell transcript (renders correctly in VS Code/Notepad).
