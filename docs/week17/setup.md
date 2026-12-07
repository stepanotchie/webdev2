# Week 17 (F5) – Setup, Build & Deployment Guide (WEBDEV2)

**Student:** Stephanie Mhay D. De Leon (2510576)  
**Branch:** `week17`  
**Artifact built by Maven:** `target/clinic-0.0.1-SNAPSHOT.jar`

This guide lets a maintainer install the MySQL schema, configure environment variables safely, provision fictional staff accounts, build the packaged JAR, and run/verify the release without guessing undocumented settings.

---

## 1. Prerequisites

| Tool | Verified Version | Purpose |
|---|---|---|
| JDK | Java 25 (`--release 17` compiled via `pom.xml`) | Build and run `clinic-0.0.1-SNAPSHOT.jar` (any JDK 17+ works) |
| Maven Wrapper | `./mvnw` (macOS/Linux) or `.\mvnw.cmd` (Windows), Maven `3.9.16` | Reproducible build, tests, and packaging |
| MySQL Server & Client | MySQL `26.7.0` (requires MySQL `8.0.16+` for enforced `CHECK` constraints) | Persistent relational database |

---

## 2. Database Installation (Before Starting the App)

Schema DDL is owned by the maintainer SQL scripts in `db/` (identical to `infoman1/week17/release/`). The runtime account has **no** `CREATE`, `ALTER`, `DROP`, or `GRANT` privileges; Hibernate runs with `spring.jpa.hibernate.ddl-auto=validate`.

Run these scripts in exact order against a new empty database (example: `webdev2_clinic` for normal release, or `webdev2_clinic_restore_check` for restore verification):

```powershell
$mysql = "C:\Program Files\MySQL\MySQL Server 26.7\bin\mysql.exe"

# 1. Create an empty database as MySQL administrator (root)
& $mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS webdev2_clinic CHARACTER SET utf8mb4;"

# 2. Install schema, seed data, report views, and staff_account table in order
Get-Content db\schema.sql     | & $mysql -u root -p webdev2_clinic
Get-Content db\seed.sql       | & $mysql -u root -p webdev2_clinic
Get-Content db\views.sql      | & $mysql -u root -p webdev2_clinic
Get-Content db\week15_auth.sql | & $mysql -u root -p webdev2_clinic
```

### Least-Privilege Database User Setup
Copy `db\week15_app_user.sql` (or `infoman1\week17\release\access_control.sql`), replace placeholder passwords in a temporary local copy (`*.local.sql`, git-ignored), run as `root`, then delete the local copy:
- `clinic_app@localhost`: `SELECT, INSERT, UPDATE, DELETE` on `app_user` and `pet`; `SELECT, UPDATE` on `vaccine`; `SELECT, INSERT` on `vaccination_record`; `SELECT` on `staff_account`; no DDL, no views.
- (Note: if provisioning staff accounts with `clinic_app`, grant `INSERT, UPDATE` on `staff_account` temporarily during provisioning and `REVOKE` immediately afterwards.)

---

## 3. Environment Variables & Profiles (No Secrets Committed)

`.env.example` lists every supported variable name. Never commit `.env`, `.env.*`, or `*.local.sql`.

| Variable | Required in `prod`? | Default in default profile | Purpose |
|---|---|---|---|
| `DB_URL` | **Yes** | `jdbc:mysql://localhost:3306/webdev2_clinic?...` | JDBC URL of target MySQL schema |
| `DB_USERNAME` | **Yes** | `clinic_app` | Restricted runtime MySQL username (never `root`) |
| `DB_PASSWORD` | **Yes** | *(empty)* | Password for `DB_USERNAME` |
| `SERVER_PORT` | No | `8080` | HTTP port |
| `SESSION_COOKIE_SECURE` | No (`true` in `prod`) | `false` (dev) / `true` (`prod`) | Set `true` over HTTPS; set `false` only on plain `http://localhost` |
| `FORWARD_HEADERS_STRATEGY` | No (`none` in `prod`) | `none` | Keep `none` unless behind a trusted TLS proxy (set `framework` there) |
| `CORS_ALLOWED_ORIGINS` | No | `http://localhost:3000` (dev) / empty (`prod`) | Comma-separated browser origins if frontend is hosted separately |
| `PROVISION_MANAGER_PASSWORD` | Provision only | *(none)* | >= 12 chars, sets `clinic.manager` BCrypt hash |
| `PROVISION_READER_PASSWORD` | Provision only | *(none)* | >= 12 chars, sets `clinic.reader` BCrypt hash |

**Frontend API base:** `src/main/resources/static/js/config.js` defaults `API_BASE` to `""` (same origin). Because Spring Boot serves the static vanilla JS frontend on the same origin as `/api/**`, no cross-origin cookie or CORS configuration is needed in the standard release.

---

## 4. Provision Fictional Staff Accounts (One-Time Setup)

Temporarily grant `INSERT, UPDATE ON webdev2_clinic.staff_account` to `clinic_app`, supply the two passphrases in environment variables (or `.env`), run the `provision` profile, and revoke the temporary grant:

```powershell
# With DB_URL, DB_USERNAME, DB_PASSWORD, PROVISION_MANAGER_PASSWORD, PROVISION_READER_PASSWORD set:
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=provision"
```
Then immediately run as MySQL `root`:
```sql
REVOKE INSERT, UPDATE ON webdev2_clinic.staff_account FROM 'clinic_app'@'localhost';
SHOW GRANTS FOR 'clinic_app'@'localhost';
```

---

## 5. Build, Package, and Run the Release Artifact

### Clean Build & Test Verification
```powershell
.\mvnw.cmd clean verify
```
Generated executable JAR: **`target/clinic-0.0.1-SNAPSHOT.jar`**

### Start the Packaged Release (`prod` profile)
Set your environment variables in PowerShell (for a local `http://localhost` rehearsal, explicitly override `SESSION_COOKIE_SECURE=false`; in real HTTPS deployment keep `true`):

```powershell
$env:DB_URL                  = "jdbc:mysql://localhost:3306/webdev2_clinic?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:DB_USERNAME             = "clinic_app"
$env:DB_PASSWORD             = Read-Host "Enter DB_PASSWORD"
$env:SESSION_COOKIE_SECURE   = "false"   # true in HTTPS production

java -jar target\clinic-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```
*(macOS/Linux: `./mvnw clean verify` then `SPRING_PROFILES_ACTIVE=prod java -jar target/clinic-0.0.1-SNAPSHOT.jar`.)*

---

## 6. Post-Start Verification & Troubleshooting

1. **Liveness check:** `GET http://localhost:8080/actuator/health` → `200 {"status":"UP"}` (internals hidden via `show-details=never`). Note: `/actuator/health` proves the app and DB pool are reachable, **not** that business CRUD/transactions pass.
2. **Auth & workflow smoke:** Open `http://localhost:8080/`, sign in, or run `powershell -ExecutionPolicy Bypass -File scripts\security-matrix.ps1`.
3. **Common issues:**
   - `Access denied (1045)`: check `DB_USERNAME` and `DB_PASSWORD`; ensure `clinic_app@localhost` was created.
   - `Schema-validation: missing table`: run `schema.sql` and `week15_auth.sql` in order before starting the JAR.
   - Login succeeds (`200`) then `/api/auth/me` returns `401` on HTTP: `SESSION_COOKIE_SECURE=true` is set over plain `http://`—use HTTPS or set `SESSION_COOKIE_SECURE=false` for local HTTP testing.
   - `403` on writes after login: ensure `X-CSRF-TOKEN` header is refreshed from `GET /api/auth/csrf` after login.
