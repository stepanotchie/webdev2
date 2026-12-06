# My Week 15 evidence

**What is in this folder:** the screenshots and console output from my own run on 6 December 2026. Each file hides the **values** of `Cookie`, `Set-Cookie` and `X-CSRF-TOKEN`, and must never show a password. I use fictional accounts only.

Starting point: the database from week 14 plus `db/week15_auth.sql`; the app connected as `clinic_app`; accounts `clinic.manager` and `clinic.reader` provisioned from my local `.env`.

| File | What it must show | Case |
|---|---|---|
| `01_provisioning_output.png` | The provisioner's console: "Created account 'clinic.manager' … 'clinic.reader'", no passwords | setup |
| `02_show_grants.png` | `SHOW GRANTS FOR 'clinic_app'@'localhost'` (staff_account SELECT only, no DROP/ALTER/GRANT) | R9 |
| `03_staff_account_hashes.png` | The `staff_account` query: `$2a$12$` prefix, length 60, no readable password | X5 |
| `S1_anonymous_401.png` | DevTools Network: `GET /api/pets` without login → **401** + JSON body; page shows the sign-in form | S1 |
| `S2_login_ok.png` | `POST /api/auth/login` → **200** `{username, role}`; header shows the user; Network shows the CSRF header name (value hidden) | S2 |
| `S3_login_bad_401.png` | Wrong password → **401**, message under the form | S3 |
| `S4_reader_reads_200.png` | READER signed in: pets table, **no** Add/Edit/Delete/Vaccinate | S4 |
| `S5_reader_write_403.png` | Script or DevTools: READER `POST /api/owners` with a **valid** token → **403** "permission" message | S5 |
| `S5_db_unchanged.png` | MySQL `COUNT(*)` before and after the denied write | S5 |
| `S6_manager_write_201.png` | MANAGER `POST /api/owners` → **201** | S6 |
| `S7_no_csrf_403.png`, `S7_bad_csrf_403.png` | MANAGER session, token missing / wrong → **403** "security token" message | S7 |
| `S8_logout_204.png`, `S8_after_logout_401.png`, `S8_ui_signed_out.png` | Logout → **204**; replayed old cookie → **401**; the UI back on the sign-in form | S8 |
| `security_matrix_run.png` (or `.txt`) | The whole `security-matrix.ps1` table, all PASS | S1–S8 |
| `X1_hidden_button_403.png` | READER with the role edited in DevTools: Add pet form opens, Save → **403**, no new row | X1 |
| `X2_session_expired.png` | After restarting the app: "Your session has expired…" and the sign-in form | X2 |
| `X3_cookie_flags.png` | DevTools → Application → Cookies: `HttpOnly` ✓, `SameSite=Lax` | X3 |
| `X4_crud_still_works_201_created.png`, `…_200_edit.png`, `…_204_deleted.png` | MANAGER create (201), edit (200), delete (204) | X4 |