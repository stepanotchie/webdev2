# Week 15 (F3) – Security Tests

**Student:** Stephanie Mhay D. De Leon (2510576) · 

**Course:** WEBDEV2 · 

**Branch:** `week15`

Everything in the "Actual" columns comes from my own run on 6 December 2026 (the console output in `evidence/security_matrix_run.png` and my screenshots). I did not copy expected values into the actual columns.

## 1. Test context (so a 403 means what I think it means)

| Item | Value |
|---|---|
| App | `./mvnw spring-boot:run`, page and API on `http://localhost:8080` (same origin) |
| Database | MySQL `webdev2_clinic` (server version 26.7.0), app connected as `clinic_app` (not root) |
| Accounts (fictional) | `clinic.manager` → role MANAGER, `clinic.reader` → role READER. The passwords are only in my local `.env` and are **never** shown here |
| Session design | Server-side session, HttpOnly cookie, CSRF token kept in the session |
| How the "browser" is simulated | `curl.exe` with a **separate cookie file per identity** (`-b`/`-c`), driven by `scripts/security-matrix.ps1` |
| CSRF rule for the tests | Every role/permission test sends a **valid session and a valid `X-CSRF-TOKEN`**, fetched from `GET /api/auth/csrf` with the same cookie file. So the 403 in S5 can only be about the **role**. Only S7 deliberately breaks the token |
| Redaction | The script prints no passwords, tokens or cookies. In screenshots I covered the `Cookie` value and the `X-Csrf-Token` value (red marks) |

## 2. How I ran it

**Automated, direct to the API (no UI involved):**

```powershell
# app running, accounts provisioned, run from the repository root
powershell -ExecutionPolicy Bypass -File scripts\security-matrix.ps1
```

The script printed one table (Case, Identity, Request, Expected, Actual, Result) and a note per case with the owner counts before and after each denied write. It ended with **ALL CASES PASSED** (`evidence/security_matrix_run.png`).

**MySQL checks** (`evidence/S5_db_unchanged.png`, `evidence/03_staff_account_hashes.png`):

```sql
SELECT COUNT(*) AS owners_total FROM app_user;
SELECT COUNT(*) AS leftovers   FROM app_user WHERE username LIKE 'w15-%';
SELECT username, role_name, account_status, LEFT(password_hash, 7) AS hash_prefix, CHAR_LENGTH(password_hash) AS hash_len
FROM staff_account;
```

## 3. The eight required scenarios

| # | Identity / role | CSRF context | Request | Expected | Actual status | Actual UI / database result | Evidence |
|---|---|---|---|:---:|:---:|---|---|
| **S1** Anonymous protected read denied | none | not needed (GET) | `GET /api/pets` | **401** | **401** ✅ | The page shows the sign-in form instead of data. Nothing in the database changes | `S1_anonymous_401.png` |
| **S2** Valid login succeeds | `clinic.manager` | token fetched first, sent in `X-CSRF-TOKEN` (value hidden) | `POST /api/auth/login` (form: username, password) | **200** `{username, role}` | **200** ✅ `{"username":"clinic.manager","role":"MANAGER"}` | The header shows "clinic.manager (Manager)" and the Add / Edit / Delete buttons appear | `S2_login_ok.png` |
| **S3** Invalid password denied | `clinic.manager` with a wrong password | valid token | `POST /api/auth/login` | **401** | **401** ✅ with the generic message | Red message under the form, no session is created | `S3_login_bad_401.png` |
| **S4** Permitted role reads | `clinic.reader` | not needed (GET) | `GET /api/pets` | **200** | **200** ✅ | The pet table shows (8 pets, 2 pages). Only the **Details** button is shown. No Add, Edit, Delete or Vaccinate tab | `S4_reader_reads_200.png` |
| **S5** Read-only role cannot mutate | `clinic.reader` | **valid session + valid token** | `POST /api/owners` with a valid body | **403** | **403** ✅ "You do not have permission to do this." | `owners before=3 after=3`; `leftovers` query = 0 | `S5_reader_write_403.png`, `S5_db_unchanged.png` |
| **S6** Manager can mutate | `clinic.manager` | valid session + valid token | `POST /api/owners` (valid body) | **201** | **201** ✅ new owner id = 4 | The count went 3 → 4. The script then deleted the temporary owner again and the count was back to 3 | `S6_manager_write_201.png` |
| **S7a** Missing CSRF token | `clinic.manager` | valid session, **no** token | `POST /api/owners` | **403** | **403** ✅ "Security token missing or expired. Please try again." | `owners before=4 after=4` | `S7_no_csrf_403.png` |
| **S7b** Invalid CSRF token | `clinic.manager` | valid session, **wrong** token | `POST /api/owners` | **403** | **403** ✅ same "Security token…" message | `owners before=4 after=4` | `S7_bad_csrf_403.png` |
| **S8a** Logout | `clinic.manager` | valid token | `POST /api/auth/logout` | **204** | **204** ✅ | The UI returns to the sign-in form with "You have been signed out." | `S8_logout_204.png`, `S8_ui_signed_out.png` |
| **S8b** Logout really ended access | the old cookie, replayed | not needed (GET) | `GET /api/pets` with the cookie copied **before** logout | **401** | **401** ✅ | The server no longer knows that session id | `S8_after_logout_401.png` |

### How I read S5 and S7

- S5 and S7 are both **403**, so the status alone proves nothing. In S5 the token is **valid**, so the only thing that can be wrong is the **role**. In S7 the role is **valid** (MANAGER) and the token is **bad**, so the only thing that can be wrong is **CSRF**. The two response messages are different too ("permission" versus "security token"), and I can see that in the script output.
- S6 proves the other direction. With a valid token a MANAGER **can** write, so the S5 failure is not caused by a broken token mechanism.
- The database counts show that the denied requests changed nothing (3 → 3 in S5, 4 → 4 in S7a and S7b).

## 4. Extra checks in the browser (supporting the eight)

| # | What I did | Expected | Actual |
|---|---|---|---|
| **X1** Hidden button is not protection | Signed in as `clinic.reader`. In the DevTools console I ran `auth.user.role = "MANAGER"; applyRoleVisibility(); selectTab("pets");`, opened **Add pet**, filled the form (Goldie / Cat / MC-1111) and pressed **Save pet** | The form opens (the UI is fooled) but the server answers **403** | The form opened. The Console shows `POST /api/pets 403 (Forbidden)` and the page shows "You do not have permission to do this." (`X1_hidden_button_403.png`). I did not capture a MySQL query for this case, so "no new row" is not proven by a screenshot (the matrix run proves the same rule for owners) |
| **X2** Session expiry is explained | Signed in as MANAGER, then restarted the app (sessions are in memory, so mine was gone) and used the page | A clear sign-in prompt, not "Unexpected token <" | I clicked the **Owners** tab. `GET /api/owners` returned **401** (Network tab) and the page showed "Your session has expired. Please sign in again." with the sign-in form (`X2_session_expired.png`). This is the read path. I did not capture the write path (403 → `GET /api/auth/me` → 401) |
| **X3** Cookie flags | DevTools → Application → Cookies after login | `HttpOnly` ✓, `SameSite=Lax`, no `Secure` on `http://localhost` | `JSESSIONID` has **HttpOnly ✓**, **SameSite = Lax**, Secure not ticked. The value is covered (`X3_cookie_flags.png`) |
| **X4** Authorized CRUD still works | As MANAGER I created, edited and deleted records from the page | Same behaviour as week 14 | Create **201**, edit **200**, delete **204** (`X4_crud_still_works_201_created.png`, `…_200_edit.png`, `…_204_deleted.png`). I did not include a vaccination in these screenshots |
| **X5** Password storage | Ran the `staff_account` query | `$2a$12$`, length 60, no readable password | Both accounts are `ACTIVE` with prefix `$2a$12$` and length **60** (`03_staff_account_hashes.png`) |
| **X6** Restricted database account | `SHOW GRANTS FOR 'clinic_app'@'localhost'` after the REVOKE | `staff_account` is SELECT only; no DROP, ALTER or GRANT | Confirmed (`02_show_grants.png`): `app_user` and `pet` full CRUD, `staff_account` SELECT only, `vaccination_record` SELECT + INSERT, `vaccine` SELECT + UPDATE |

## 5. Defects found while testing and reviewing

| # | What was wrong | What I did |
|---|---|---|
| T1 | The Console in the X1 screenshot shows an older `POST /api/auth/login 401`. That is the expected S3 wrong-password request, not a bug | none needed |
| T2 | A curl cookie-jar file named `-b` (it contains a `JSESSIONID`) was lying in the repository folder, probably left by a curl command where the cookie-file name was missing | Deleted it and added `-b`, `*.jar` and `cookies*.txt` to `.gitignore`. The handbook says never to commit session cookies |
| T3 | My notes said `application-provision.properties` (it sets `server.port=0`) existed, but the file was missing, so the provisioning run would try to use port 8080 | Created `src/main/resources/application-provision.properties` |
| T4 | `.mvn/wrapper/maven-wrapper.properties` and `.postman/resources.yaml` were missing from my working folder, so `./mvnw` would not work after cloning | Restored both from Git (`git checkout -- .mvn .postman`) |
| T5 | My `SHOW GRANTS` output has no rows for the two report views, although `week15_app_user.sql` grants them | I need to check that `views.sql` was run before the grant script; if the views exist, I run the two `GRANT SELECT` lines again |

The case I thought most likely to break was S7. Spring checks CSRF **before** it checks the login, so I expected confusing results. It behaved as designed, and my 401/403 messages make the two 403 cases easy to tell apart.