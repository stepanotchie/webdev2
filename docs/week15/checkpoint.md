# Week 15 (F3) – Checkpoint

**Student:** Stephanie Mhay D. De Leon (2510576)

**Course:** WEBDEV2

**Branch:** `week15` (I created it with `git switch week14`, then `git switch -c week15`)

**Repository:** https://github.com/stepanotchie/webdev2/tree/week15
**My app is at:** the repository root

**In one sentence:** my Pet Clinic now needs a **login**. Staff sign in with a username and password (stored as BCrypt hashes), the server keeps a session in an HttpOnly cookie, every write carries a CSRF token, and the backend allows reads for **READER** and **MANAGER** but writes for **MANAGER** only, even if somebody bypasses my page and calls the API directly.

---

## 1. Versions I used

| Item | Version |
|---|---|
| JDK | 17 (set in my `pom.xml`) |
| Spring Boot | 4.1.2 (unchanged). Spring Security comes from the Boot parent: I added only `spring-boot-starter-security` and did **not** write a version number |
| Spring Security (resolved) | `7.1.2` (`spring-security-web:7.1.2`, verified via `./mvnw dependency:tree "-Dincludes=org.springframework.security"`) |
| MySQL | 26.7.0 (`SELECT VERSION();`, see `evidence/03_staff_account_hashes.png`) |
| Browser | Chrome (Incognito, DevTools open) |
| Database for week 15 | `webdev2_clinic` with `schema.sql`, `seed.sql`, `views.sql` from before, **plus** `db/week15_auth.sql` |

---

## 2. Setup, provisioning and how I run it (no real secrets anywhere)

```bash
git clone https://github.com/stepanotchie/webdev2.git
cd webdev2
git switch week15

# 1. private settings (never committed). Open .env and set the values described in step 3 and 4.
cp .env.example .env          # PowerShell: Copy-Item .env.example .env

# 2. database. If I still have my week 14 database, I only need the new table (2a). A fresh one needs all the scripts.
#    2a. the new account table
mysql -u <admin> -p webdev2_clinic < db/week15_auth.sql
#    2b. (fresh database only, in this order)
#        mysql -u <admin> -p -e "CREATE DATABASE webdev2_clinic CHARACTER SET utf8mb4"
#        mysql -u <admin> -p webdev2_clinic < db/schema.sql
#        mysql -u <admin> -p webdev2_clinic < db/seed.sql
#        mysql -u <admin> -p webdev2_clinic < db/views.sql
#        mysql -u <admin> -p webdev2_clinic < db/week15_auth.sql

# 3. restricted database account (NOT root). First edit the placeholder password inside the file.
mysql -u root -p < db/week15_app_user.sql
#    PowerShell equivalent for "<":  Get-Content db\week15_app_user.sql | mysql -u root -p
#    then in .env:  DB_USERNAME=clinic_app   DB_PASSWORD=<the password I chose>
```

**Provision the two fictional test accounts (once, and again whenever I want to reset a password):**

1. In `.env` add two passwords **I choose myself** (at least 12 characters, different from each other, not containing the username):
   `PROVISION_MANAGER_PASSWORD=...` and `PROVISION_READER_PASSWORD=...`
2. The provisioner needs to write to `staff_account`, which the restricted account normally cannot. So I grant that **temporarily** (a good GRANT/REVOKE exercise), run it, and take it away again:

```sql
GRANT INSERT, UPDATE ON webdev2_clinic.staff_account TO 'clinic_app'@'localhost';
```
```bash
./mvnw spring-boot:run "-Dspring-boot.run.profiles=provision"     # Windows: mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=provision"
# expected last lines: Created account 'clinic.manager' ... Created account 'clinic.reader' ... Provisioning finished.
```
```sql
REVOKE INSERT, UPDATE ON webdev2_clinic.staff_account FROM 'clinic_app'@'localhost';
SHOW GRANTS FOR 'clinic_app'@'localhost';      -- evidence: staff_account is SELECT only
```

3. Start the app and open **http://localhost:8080/**, then sign in with one of the two accounts:

```bash
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

**Run the security matrix (needs the app running and both accounts):**

```powershell
powershell -ExecutionPolicy Bypass -File scripts\security-matrix.ps1
```

**Opt-in API smoke test (profile `smoke`)** now logs in first. I add `SMOKE_USERNAME=clinic.manager` and `SMOKE_PASSWORD=...` to `.env`, then `./mvnw spring-boot:run "-Dspring-boot.run.profiles=smoke"`.

**Secrets:** `.env` is in `.gitignore`. `.env.example` only has placeholders. No password, hash of a real password, token or cookie is committed (`db/week15_auth.sql` contains **no accounts**). The cookie flags (`HttpOnly`, `SameSite=Lax`, 30-minute idle timeout) are in `application.properties`; I set `SESSION_COOKIE_SECURE=true` only when the app is served over HTTPS.

---

## 3. My requirements and where the proof is

| ID | What it should do | Where it lives | Cases |
|---|---|---|---|
| R1 | Staff sign in with a username and password; a wrong password is refused with a generic message | `SecurityConfig` (`formLogin`), `StaffUserDetailsService`, `auth.js` | S2, S3 |
| R2 | Passwords are stored only as BCrypt hashes. Hashes and passwords never appear in a response or a log | `PasswordEncoder` bean, `StaffAccount`, `CurrentUserDTO`, `chk_staff_account_hash` | X5 |
| R3 | Anonymous users cannot read any clinic data | `authorizeHttpRequests` (`/api/**` needs a role), JSON 401 entry point | S1 |
| R4 | A READER can read but never write; a MANAGER can do both | URL rules + `@PreAuthorize` in the three services | S4, S5, S6, X1 |
| R5 | The session design keeps CSRF protection. Writes without a valid token are refused | CSRF left enabled; `GET /api/auth/csrf`; `api.js` `getCsrf()`/`request()` | S7a, S7b |
| R6 | Logout ends access immediately | `.logout(...)` (invalidate session, delete cookie), `logout()` in `auth.js` | S8a, S8b |
| R7 | The page shows a sign-in screen, role-aware controls, and a clear message when the session expires | `auth.js`, `index.html`, `pets.js`/`owners.js` (`auth.isManager()`), `api.js` 401/403 handling | S2, S4, X1, X2 |
| R8 | My week 13–14 features still work for an authorized user | unchanged CRUD, workflow, validation, error handling | X4 |
| R9 | The application's database account is **not** root | `db/week15_app_user.sql`, `.env.example` (`clinic_app`) | `SHOW GRANTS` evidence |
| R10 | Security failures use the same JSON error shape as the rest of my API | `SecurityResponseHandlers`, `GlobalExceptionHandler` (401/403) | S1, S5, S7 |

---

## 4. Executed results (actual versus expected)

The full table with request, identity, CSRF context, status and database result is in **[security_tests.md](security_tests.md)**. Screenshots are listed in **[evidence/README.md](evidence/README.md)**.

| Case | Expected | Actual |
|---|---|---|
| S1 anonymous read | 401 | **401** |
| S2 valid login | 200 + role | **200** `{"username":"clinic.manager","role":"MANAGER"}` |
| S3 wrong password | 401 | **401** |
| S4 READER reads | 200 | **200** |
| S5 READER writes (valid token) | 403, rows unchanged | **403**, owners 3 → 3 |
| S6 MANAGER writes | 201 | **201**, owner id 4 (cleaned up afterwards) |
| S7a/S7b missing / invalid CSRF token | 403, rows unchanged | **403** and **403**, owners 4 → 4 |
| S8a/S8b logout, then replay old cookie | 204, then 401 | **204**, then **401** |
| X1 hidden button | 403 | **403** "You do not have permission…" (no MySQL screenshot for this one) |
| X2 expired session | clear sign-in prompt | **401** on `GET /api/owners`, page shows "Your session has expired…" |
| X3 cookie flags | HttpOnly, SameSite=Lax | **HttpOnly ✓, Lax** |
| X4 CRUD still works | same as week 14 | **201 / 200 / 204** for create / edit / delete |
| X5 hashes | `$2a$12$`, length 60 | **`$2a$12$`, 60** for both accounts |

---

## 5. Changed API contract (details also in `API.md`)

| Area | Before (week 14) | Now (week 15) |
|---|---|---|
| Every `/api/**` endpoint | open | needs a session. Anonymous → **401** |
| `GET /api/**` | open | **READER** or **MANAGER** |
| `POST / PUT / PATCH / DELETE /api/**` | open | **MANAGER** only (READER → **403**) and a valid `X-CSRF-TOKEN` header (otherwise **403**) |
| New `GET /api/auth/csrf` | – | public; returns `{ headerName, parameterName, token }` |
| New `POST /api/auth/login` | – | form fields `username`, `password`; **200** `{ username, role }` or **401** |
| New `POST /api/auth/logout` | – | **204**; session destroyed |
| New `GET /api/auth/me` | – | **200** `{ username, role }` or **401** |
| Error shape | `{ status, message, timestamp, errors }` | unchanged: 401 and 403 use the same shape |
| CORS | `WebConfig` (MVC) | moved into the security chain (`SecurityConfig.corsConfigurationSource`); same allowed origins, plus the `X-CSRF-TOKEN` header; `WebConfig.java` deleted |
| Database account | `root` in `.env.example` | `clinic_app` with least privilege |

---

## 6. Known defects and limits

| # | Defect / limit | Impact | What I would do next |
|---|---|---|---|
| D1 | No login lockout or rate limiting | Someone could try many passwords (BCrypt only slows each guess) | Throttle failed logins per username and IP |
| D2 | Sessions live in server memory | Restarting the app signs everybody out (I use that for test X2) | Spring Session with a database if I ever run two instances |
| D3 | `Secure` cookie flag is off on `http://localhost` | The cookie could travel in clear text on a real network | Deploy behind HTTPS and set `SESSION_COOKIE_SECURE=true` (week 17) |
| D4 | No password change screen and no account management UI | Passwords are reset by re-running the provisioner | Not needed for this milestone |
| D5 | The Postman collection from week 14 does not log in | Its requests now return 401 | Add a login + CSRF pre-request script, or rely on `security-matrix.ps1` and the smoke profile |
| D6 | Only two roles; recording a vaccination needs MANAGER | A real clinic would let a vet vaccinate but not delete owners | Add a third role `VET` with the matrix updated |
| D7 | Automated Spring Security tests are not written yet | The matrix is run by a script, not by JUnit | Week 16 (F4) |
| D9 | The `SHOW GRANTS` evidence has no rows for the two report views | The report views may not be readable by `clinic_app` | Re-run the two `GRANT SELECT ON …v_…` lines of `week15_app_user.sql` after `views.sql` |
| D8 | I only test the same-origin setup | The cross-origin (Live Server `:5500`) setup is implemented but not tested | Test it if I need it, or leave it unused |

---

## 7. INFOMAN1 cross-reference (shared system)

My two courses use one application and one MySQL schema. The **database account** and **GRANT/REVOKE** work for INFOMAN1 week 15 uses exactly the account in `db/week15_app_user.sql` (`clinic_app`): the least-privilege grants, the temporary `GRANT INSERT, UPDATE … staff_account` then `REVOKE`, and the `SHOW GRANTS` output. The INFOMAN1 files are in https://github.com/stepanotchie/infoman1/tree/main/week15 . Application roles (READER/MANAGER) decide which **person** may do what; MySQL grants decide what the **application's account** may do. They are different layers.

---

## 8. Review fixes before submitting

- Deleted a stray curl cookie-jar file named `-b` that held a `JSESSIONID`, and added `-b`, `*.jar`, `cookies*.txt` to `.gitignore`.
- Added the missing `application-provision.properties`.
- Restored `.mvn/wrapper/maven-wrapper.properties` and `.postman/resources.yaml` that had been deleted from my working folder.
- Renamed `S8 UI view_sign_out.png` to `S8_ui_signed_out.png` (no spaces in file names).

---

## 9. Change log (what I changed this week)

- **Added:** `spring-boot-starter-security`; `security/` package (`SecurityConfig`, `SecurityResponseHandlers`, `StaffUserDetailsService`, `AccountProvisioner`); `AuthController`; `StaffAccount` + `StaffAccountRepository`; `CsrfTokenDTO`, `CurrentUserDTO`; `db/week15_auth.sql`, `db/week15_app_user.sql`; `application-provision.properties` (`server.port=0`, so provisioning never clashes with a running app); `auth.js`; `scripts/security-matrix.ps1`; this week's docs.
- **Changed:** `GlobalExceptionHandler` (401/403 handlers); `PetService`, `OwnerService`, `VaccinationService` (`@PreAuthorize`); `api.js` (credentials, CSRF header, 401/403 handling); `index.html` (sign-in form, user bar, `data-requires-role`); `pets.js`, `owners.js` (Edit/Delete only for MANAGER); `app.js` (starts with `initAuth()`); `styles.css`; `application.properties` (cookie settings); `.env.example` (`clinic_app`, placeholders); `PetApiSmokeRunner` (logs in, sends the CSRF token).
- **Removed:** `config/WebConfig.java` (CORS moved into the security chain so it runs before authentication).
- **Not changed:** schema of the week 13 tables, the business workflow, validation and error handling of week 14.