# Week 16 (F4) – Test Report

**Student:** Stephanie Mhay D. De Leon (2510576)  
**Course:** WEBDEV2  
**Branch tested:** `week16`  
**Dates:** 6 December 2026 (run 1), 7 December 2026 (run 2)

---

## 1. Environment

| Item | Value |
|---|---|
| OS / shell | Windows 10/11, PowerShell 5.1 |
| JDK / Maven | OpenJDK 25.0.4 (compiles with `--release 17`) / Apache Maven 3.9.16 via `.\mvnw.cmd` |
| Spring Boot / Security / Hibernate | 4.1.2 / 7.1.2 / 7.4.13 |
| MySQL | 26.7 (local service), database `webdev2_clinic_test`, account `clinic_test` (DML only) |
| API/security test DB | H2 in memory, `MODE=MySQL` (profile `test`, no `.env` read) |
| Browser (UAT) | Chromium-based browser (`1280x800` desktop & `375x700` mobile) |

Test infrastructure already in the project (no new dependencies were needed): `spring-boot-starter-test` (JUnit Jupiter, Mockito, AssertJ), `spring-boot-starter-webmvc-test` (MockMvc), `spring-boot-starter-security-test`.

---

## 2. Maven runs (full, unfiltered: `.\mvnw.cmd test`)

### Run 1 – 6 Dec 2026, 23:02–23:03 (+08:00) – **BUILD FAILURE**

| Test class | Run | Failures | Errors | Skipped |
|---|---|---|---|---|
| `SecurityAndApiIntegrationTest` (API/security, H2) | 8 | 0 | 0 | 0 |
| `VaccinationMySqlIntegrationTest` (real MySQL) | 3 | **1** | 0 | 0 |
| `OwnerServiceTest` | 3 | 0 | 0 | 0 |
| `PetServiceTest` | 4 | 0 | 0 | 0 |
| `VaccinationServiceTest` | 3 | 0 | 0 | 0 |
| **Total** | **21** | **1** | **0** | **0** |

The single failure was `mysqlEnforcesForeignKeyRestrictAndCheckConstraints:180`: the test expected `DataIntegrityViolationException` but MySQL's CHECK violation (error 3819) arrived as `UncategorizedSQLException`. MySQL did reject the bad statement correctly; the **test's assumption** was wrong (defect D2 in `defects.md`). The commit test (MY1) and the rollback test (MY2) **passed** in this run. Raw output: `evidence/mysql_run1_before_fix.txt`.

### Run 2 – 7 Dec 2026, 13:06–13:07 (+08:00) – after the fix to `VaccinationMySqlIntegrationTest`

Same command, same branch, no filter:

```powershell
.\mvnw.cmd test | Tee-Object -FilePath docs\week16\evidence\full_suite_run2.txt
```

| Test class | Run | Failures | Errors | Skipped |
|---|---|---|---|---|
| `SecurityAndApiIntegrationTest` | 8 | 0 | 0 | 0 |
| `VaccinationMySqlIntegrationTest` | 3 | 0 | 0 | 0 |
| `OwnerServiceTest` | 3 | 0 | 0 | 0 |
| `PetServiceTest` | 4 | 0 | 0 | 0 |
| `VaccinationServiceTest` | 3 | 0 | 0 | 0 |
| **Total** | **21** | **0** | **0** | **0** |

Build result: **BUILD SUCCESS** (33.198 s), finished at `2026-12-07T13:07:18+08:00`. Raw output: `evidence/full_suite_run2.txt`.

No test was skipped, ignored or filtered away in either run: the Maven `Tests run` total equals the number of `@Test` methods in `src/test/java` (10 service + 8 API/security + 3 MySQL = 21). An earlier filtered run (`-Dtest=` four classes, 18 tests, 21:24) is **not** used as evidence.

---

## 3. Real MySQL transaction state (asserted by `VaccinationMySqlIntegrationTest`)

Both rows are read by an independent `JdbcTemplate` connection **outside** the service transaction. Neither the class nor any method is `@Transactional`, so `VaccinationService.vaccinate` opens and ends its own real MySQL transaction.

| Case | Pre-state | Action | Post-state | Result |
|---|---|---|---|---|
| MY1 commit | Rabies stock 25; 6 vaccination records | `vaccinate(pet 3, vaccine 1)` succeeds | Rabies stock 24; 7 records; Coco dose number 1 | PASS (run 1) |
| MY2 rollback | DHPP stock 18; 6 records; `MAX(id)` 6 | hook throws `IllegalStateException` **after** the UPDATE and INSERT were flushed | DHPP stock 18; 6 records; `MAX(id)` 6 (identical to pre-state) | PASS (run 1) |

The safety guard `SELECT DATABASE()` aborts the class if the connection is not `webdev2_clinic_test`, so the fixture reset (`DELETE FROM …`) can never touch `webdev2_clinic`.

---

## 4. Browser acceptance (manual, app on `http://localhost:8080/` connected to `webdev2_clinic_test`)

| Case | Result | Screenshot |
|---|---|---|
| UAT1 login / invalid login | **PASS** | `uat1_login.png` |
| UAT2 list, empty state, detail, reload | **PASS** | `uat2_detail.png` |
| UAT3 create + reload | **PASS** | `uat3_create.png` |
| UAT4 update + reload | **PASS** | `uat4_update.png` |
| UAT5 delete policy (409 and 204) | **PASS** | `uat5_delete_policy.png` |
| UAT6 invalid form + duplicate 409 | **PASS** | `uat6_validation_conflict.png` |
| UAT7 forbidden (403) + expired session | **PASS** (Reader read-only UI verified + `401` session-expired flow; server `403` POST proved by `AS3`/`S5`) | `uat7_reader_403.png`, `uat7_session_expired.png` |
| UAT8 vaccination flow, keyboard, 375 px | **PASS** | `uat8_vaccinate_mobile.png` |

Defects found during UAT: none (D1–D3 verified). Tested risks and sandbox limitations are recorded honestly in `defects.md` §3.

---

## 5. Live regression against the running app

`scripts\security-matrix.ps1` (10 cases S1–S8b: anonymous 401, login, bad login, reader read, reader write 403 with valid CSRF, manager write 201, missing/invalid CSRF 403, logout 204, replayed session 401). It creates and deletes one temporary owner.

| Run | App connected to | Result |
|---|---|---|
| 6 Dec 2026 | development database `webdev2_clinic` | 10/10 PASS |
| 7 Dec 2026 (final, during UAT) | `webdev2_clinic_test` | **10/10 PASS** (`owners before=3 after=3`, `new owner id=5` cleaned up) |

Final output: `evidence/security_matrix_run.txt` (overwritten by the final run).

---

## 6. Regression summary

- The only source change after run 1 is in test code (`VaccinationMySqlIntegrationTest`) plus the setup script `db/week16_test_db.sql`; no production class changed, so run 1's 20 passing tests are re-executed in run 2 as a check, not assumed.
- Earlier-week behaviour (CRUD, vaccination transaction, login, roles, CSRF) is covered by SU/AS/MY tests and by the live matrix above.

## 7. Evidence index (`docs/week16/evidence/`)

| File | Content |
|---|---|
| `mysql_run1_before_fix.txt` | Full run 1 output (21 run, 1 failure) – reproduction for D2 |
| `full_suite_run2.txt` | Full run 2 output after the fix |
| `security_matrix_run.txt` | Live security matrix, 10/10 |
| `uat1_login.png` … `uat8_vaccinate_mobile.png`, `uat7_session_expired.png` | Browser acceptance screenshots |

Shared MySQL evidence (constraint experiments, `EXPLAIN`, privilege checks) lives in INFOMAN1 `week16/` and is referenced from `checkpoint.md`, not duplicated here. No password, cookie or CSRF token is stored in this folder.
