# Week 17 (F5) – Release UAT

**Student:** Stephanie Mhay D. De Leon (2510576)
**Branch:** `week17` · **Artifact:** `target/clinic-0.0.1-SNAPSHOT.jar` (`java -jar … --spring.profiles.active=prod`)
**Environment:** local packaged-release rehearsal — Windows 11, JDK 25, Maven 3.9.16 (wrapper), MySQL 26.7.0, schema `webdev2_clinic`, runtime user `clinic_app` (least privilege, `ddl-auto=validate`).
**Tester / date:** Stephanie Mhay D. De Leon, 7 December 2026.
**Remote deployment:** not performed — no instructor-accessible hosting is available; per the brief, a documented local packaged-release rehearsal is the accepted evidence path. The same `prod` profile and environment variables apply unchanged on a remote host.

All six required scenarios were executed against the **packaged JAR** (not `spring-boot:run` / IDE), with a fresh login per role. Raw evidence: `evidence/uat_api_transcript.txt` (full request/response + direct MySQL verification), `evidence/uat1_crud_and_filter.png`, `evidence/uat2_vaccinate_transaction.png`, `evidence/uat3_reader_readonly.png`, `evidence/uat4_anonymous_signin.png`, `evidence/mvnw_clean_verify.txt`, `evidence/packaged_jar_start.txt`, `evidence/packaged_jar_restart.txt`.

| # | Scenario | Result | Evidence |
|---|----------|--------|----------|
| UAT1 | Anonymous protection / login | **Pass** | transcript §UAT1; `uat4_anonymous_signin.png` |
| UAT2 | Authorized CRUD (MANAGER) | **Pass** | transcript §UAT2; `uat1_crud_and_filter.png` |
| UAT3 | Read-only denial (READER) | **Pass** | transcript §UAT3; `uat3_reader_readonly.png` |
| UAT4 | Report / filter / pagination | **Pass** | transcript §UAT4 |
| UAT5 | Business transaction + failed rollback | **Pass** | transcript §UAT5; `uat2_vaccinate_transaction.png` |
| UAT6 | Logout / restart persistence | **Pass** | transcript §UAT6; `packaged_jar_restart.txt` |

---

## UAT1 — Anonymous protection and login

| Step | Expected | Actual |
|---|---|---|
| `GET /api/pets`, `GET /api/auth/me` with no session | `401` | `401` / `401` |
| `GET /` with no session | `200`, serves the sign-in page (records hidden) | `200`; screenshot `uat4_anonymous_signin.png` shows only the Sign-in form |
| `POST /api/pets` anonymous **and** without CSRF token | rejected before auth check | `403` (CSRF runs first — correct order) |
| `GET /api/auth/csrf` → `POST /api/auth/login` as `clinic.manager` | `200` + `{"username":"clinic.manager","role":"MANAGER"}` | exactly that; session cookie set |
| Wrong credentials | `401 {"status":401,"message":"Invalid username or password."}` | verified in week 15/16 matrix; unchanged code path |

**Finding noted:** the CSRF token **rotates on login**. A client that fetched `/api/auth/csrf` before logging in must fetch it again afterwards; writes with the pre-login token return `403 {"message":"Security token missing or expired…"}`. This is intended Spring Security behaviour and is how `static/js/api.js` already works, but it is easy to miss in a hand-rolled API client — it is now called out in `API.md` and `setup.md`.

## UAT2 — Authorized CRUD (MANAGER)

| Step | Expected | Actual |
|---|---|---|
| `GET /api/owners?size=5` | `200` paged owner list | `200`, `totalElements` correct |
| `POST /api/pets` valid body | `201 Created` + `Location` header, pet created | `201`; body `{"id":11,"name":"UAT Release Pup",…,"contactEmail":"uat@example.com"}` |
| `GET /api/pets/{id}` read-back | returns the new pet | identical DTO |
| `PATCH /api/pets/{id}` `{contactEmail}` | partial update only | `contactEmail` → `uat2@example.com`, other fields unchanged |
| `POST /api/pets` duplicate `microChipNumber` | `409` conflict, nothing written | `409` |
| `POST /api/pets` blank name/species/microchip, `ownerId:999` | `400` field errors | `400` |
| `DELETE /api/pets/1` (Buddy — has vaccination records) | `409`, delete-policy enforced | `409` |
| `DELETE /api/pets/{newId}` (no records) | `204`, then `404` on read | `204` → `404` |

UI evidence: `uat1_crud_and_filter.png` (pets list with species filter/sort/pagination and details popup).

## UAT3 — Read-only denial (READER)

Logged in as `clinic.reader` (`role:"READER"`).

| Request | Expected | Actual |
|---|---|---|
| `GET /api/pets?page=0&size=2` | `200` (reads allowed) | `200` |
| `POST /api/pets` | `403` | `403` |
| `PATCH /api/pets/8` | `403` | `403` |
| `DELETE /api/pets/8` | `403` | `403` |
| `POST /api/vaccinations` | `403` | `403` |
| `POST /api/owners` | `403` | `403` |

Write controls are also hidden in the UI for READER; the server denies them regardless (defence in depth). UI evidence: `uat3_reader_readonly.png`.

## UAT4 — Report / filter / pagination

| Query | Expected | Actual |
|---|---|---|
| `GET /api/pets?species=dog&page=0&size=2&sort=name&direction=asc` | page metadata + 2 dogs | `totalElements=4 totalPages=2`, Buddy, Coco |
| same, `page=1` | remaining 2 dogs, `last=true` | Max, Rocky, `last=true` |
| `species=rabbit` (case-insensitive) | only Bella | `totalElements=1` |
| `GET /api/pets/1/vaccinations` | chronological history report | 3 rows: Rabies d1, DHPP d1, DHPP d2 |
| `GET /api/vaccines?size=20` | stock report incl. out-of-stock | Bordetella `stockDoses=0`, others correct |

## UAT5 — Business transaction: commit and rollback

`POST /api/vaccinations` is one atomic transaction (`vaccination_record` INSERT + `vaccine.stock_doses` UPDATE, row locked `FOR UPDATE`).

| Step | Expected | Actual |
|---|---|---|
| DB before | DHPP `18`, Bordetella `0`, records `6` | confirmed via `clinic_app` SELECT |
| `{petId:5, vaccineId:2}` (DHPP) | record + stock −1, `doseNumber` assigned | `{"record":{"id":7,…,"doseNumber":1},"remainingStock":17}`; DB: DHPP `17`, records `7`, new row `pet_id=5 vaccine_id=2 dose 1 2026-12-07` |
| `{petId:5, vaccineId:4}` (Bordetella, stock 0) | `409`, **nothing** written | `409 "Vaccine 'Bordetella' is out of stock. No vaccination was recorded."`; DB unchanged: Bordetella `0`, records `7`, `milo_bordetella=0` |

UI evidence: `uat2_vaccinate_transaction.png`. The deeper post-write-failure rollback path (exception **after** both writes flush) is covered by the week-16 MySQL integration test MY2 and remains disabled in the release runtime (`app.workflow.fail-after-write=false` in `application-prod.properties`).

## UAT6 — Logout and restart persistence

| Step | Expected | Actual |
|---|---|---|
| `POST /api/auth/logout` (with CSRF) | `204`, session invalidated | `204` |
| `GET /api/auth/me`, `GET /api/pets` with old cookie | `401` | `401` / `401` |
| Stop the `java -jar` process, restart with the same command | app starts, schema validates | `Started ClinicApplication in 17.986 s`; `evidence/packaged_jar_restart.txt` |
| `GET /actuator/health` after restart | `200 {"status":"UP"}` | UP |
| Re-login, `GET /api/pets/5/vaccinations` | UAT5 record still present | `[{:"vaccineName":"DHPP","doseNumber":1,"dateGiven":"2026-12-07"}]` |
| Direct DB check | row + stock `17` persisted | confirmed (`vaccination_record` id 7, `vaccine.stock_doses=17`, `pet` count 8) |

## Defects found and fixed during UAT

- **D-UAT1 (test-harness, not product):** first transcript run reused the pre-login CSRF token → `403`. Re-fetching `/api/auth/csrf` after login fixed it; documented in `API.md`/`setup.md`. No code change needed.
- **D-UAT2 (environment, not product):** an earlier `clinic-0.0.1-SNAPSHOT.jar` process from a prior session still held port 8080 pointed at `webdev2_clinic_restore_check`, so UAT writes initially landed in the restore-check schema. Detected by comparing `AUTO_INCREMENT`/row counts across schemas; resolved by stopping the stale process and restarting against `webdev2_clinic`. Lesson recorded in `lecture.md` and `checkpoint.md` (verify the JDBC URL in the startup log before trusting a run).

No product defects remain open. All six scenarios pass on the submitted branch state.
