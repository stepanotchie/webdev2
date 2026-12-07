# Week 16 (F4) – Checkpoint

**Student:** Stephanie Mhay D. De Leon (2510576)  
**Course:** WEBDEV2  
**Branch:** `week16` (branched from `week15`)  
**Repository:** https://github.com/stepanotchie/webdev2/tree/week16  
**Shared INFOMAN1 week 16 evidence:** https://github.com/stepanotchie/infoman1/tree/main/week16

**In one sentence:** the Pet Clinic release candidate has 21 automated tests across three layers (10 service, 8 API/security with the real filter chain, 3 against a real MySQL test database including a commit and a post-write rollback test), root-cause fixes, separated dev/test/release configuration, safe request-ID logging, and an 8-case browser acceptance pass.

---

## 1. Feature-complete checklist

- [x] `week16` branched from `week15`; earlier branches untouched.
- [x] Authenticated CRUD for pets and owners, vaccine list, transactional vaccination workflow, BCrypt login, `HttpOnly` session cookie, CSRF protection and `READER`/`MANAGER` roles all still work (`scripts\security-matrix.ps1`, UAT1–UAT8).
- [x] **Service tests:** 10 implemented (minimum 3) – `test_matrix.md` §1.
- [x] **API/security tests:** 8 implemented (minimum 5), real `SecurityConfig` chain, CSRF supplied where roles are tested – §2.
- [x] **MySQL integration:** commit (MY1) and post-write rollback (MY2) through the real Spring service, verified by an independent connection, no `@Transactional` on the test; plus a constraint test (MY3) – §3.
- [x] Separate configuration: `application.properties` (dev), `application-prod.properties` (release), `application-test.properties` (H2), `application-mysql-test.properties` (`webdev2_clinic_test`); secrets only in git-ignored `.env` / `.env.test`; names listed in `.env.example`.
- [x] Safe logging: `X-Request-Id`, category-only error logs, no stack traces in responses.
- [x] Defects D1–D3 fixed at the responsible layer (`defects.md`).
- [x] Final unfiltered `.\mvnw.cmd test` after the D2 fix: counts recorded in `test_report.md` §2 → **done** (7 Dec 2026: 21 run, 0 failures, 0 errors, 0 skipped)
- [x] 8 browser cases executed and screenshots saved → **done** (7 Dec 2026: all 9 screenshots `uat1_login.png`–`uat8_vaccinate_mobile.png`, `uat7_session_expired.png` saved in `docs/week16/evidence/`)

---

## 2. Reproducible setup (no secrets committed)

```powershell
# One-time, as MySQL administrator. The local copy is git-ignored (*.local.sql).
Copy-Item db\week16_test_db.sql db\week16_test_db.local.sql
# edit ONLY the .local.sql copy: replace <TEST_DB_PASSWORD> and <TEST_REPORT_PASSWORD>
$mysql = "C:\Program Files\MySQL\MySQL Server 26.7\bin\mysql.exe"
Get-Content db\week16_test_db.local.sql | & $mysql -u root -p                  # database + users
Get-Content db\schema.sql        | & $mysql -u root -p webdev2_clinic_test
Get-Content db\seed.sql          | & $mysql -u root -p webdev2_clinic_test
Get-Content db\views.sql         | & $mysql -u root -p webdev2_clinic_test
Get-Content db\week15_auth.sql   | & $mysql -u root -p webdev2_clinic_test
Remove-Item db\week16_test_db.local.sql
```

Git-ignored `.env.test` (variable names are in `.env.example`):

```
TEST_DB_URL=jdbc:mysql://localhost:3306/webdev2_clinic_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
TEST_DB_USERNAME=clinic_test
TEST_DB_PASSWORD=<your test password>
```

Run everything (no filter, nothing skipped):

```powershell
.\mvnw.cmd test
```

**Safety:** the test account has DML only and only on `webdev2_clinic_test`; `application-mysql-test.properties` never reads `DB_URL`; `VaccinationMySqlIntegrationTest` aborts if `SELECT DATABASE()` is not `webdev2_clinic_test`; no script contains `DROP`/`TRUNCATE` against a development database.

**Browser acceptance against the test database** (PowerShell session variables only, nothing written to a file):

```powershell
$env:DB_URL      = "jdbc:mysql://localhost:3306/webdev2_clinic_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:DB_USERNAME = "clinic_test"
$env:DB_PASSWORD = Read-Host "test password"
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=provision"   # once: creates clinic.manager / clinic.reader (passwords from .env)
.\mvnw.cmd spring-boot:run                                          # then open http://localhost:8080/
```

Check the start-up log shows `Database JDBC URL [jdbc:mysql://localhost:3306/webdev2_clinic_test…` before using the UI.

---

## 3. Shared MySQL evidence (INFOMAN1)

Constraint experiments, query plans and privilege checks are kept once, in the INFOMAN1 repository `week16/` folder linked above, and are not duplicated here. This repository contributes the application-level proof of the same transaction: `VaccinationMySqlIntegrationTest` (MY1, MY2).

---

## 4. Remaining limitations

1. `SELECT … FOR UPDATE` serialisation of the last dose is explained but not stress-tested with concurrent threads.
2. No login throttling and in-memory sessions (single instance).
3. API/security tests use H2; MySQL-specific behaviour is covered by the MySQL suite only for the vaccination transaction and the constraints in MY3.
4. Browser acceptance is manual.
5. Full list with status: `defects.md` §3.
