# Week 17 (F5) – Checkpoint: Release, Documentation and Handoff

**Student:** Stephanie Mhay D. De Leon (2510576)  
**Course:** WEBDEV2  
**Branch:** `week17` (branched from `week16`; earlier branches untouched)  
**Repository / submission link:** https://github.com/stepanotchie/webdev2/tree/week17  
**Paired INFOMAN1 release:** https://github.com/stepanotchie/infoman1/tree/main/week17  
**Schema bundle (shared, byte-identical):** `db/` in this repo = `infoman1/week17/release/` (`schema.sql`, `seed.sql`, `views.sql`, `week15_auth.sql`, `access_control.sql` ≡ `week15_app_user.sql`)

**In one sentence:** the Pet Clinic F5 release is a clean-buildable `target/clinic-0.0.1-SNAPSHOT.jar` running under a hardened `prod` profile against a maintainer-installed, least-privilege MySQL schema — rehearsed end-to-end locally (remote hosting unavailable) with a passing six-scenario UAT, restart persistence, and complete setup/API/user documentation.

---

## 1. Release notes

**Tested state:** branch `week17` @ commit recorded at push time (see `git log`); Spring Boot 4.1.2 / Java 17 bytecode (built on JDK 25), Maven wrapper 3.9.16, MySQL 26.7.0, schema revision = the `db/` SQL bundle above (no migrations needed — fresh-install model, `ddl-auto=validate`).

**Changes since week16:**
- New `prod` Spring profile (`application-prod.properties`): required DB env vars, no localhost defaults, `SESSION_COOKIE_SECURE=true` default, `FORWARD_HEADERS_STRATEGY=none` default, empty CORS default, only `/actuator/health` exposed.
- `.env.example` extended with release variables (`SERVER_PORT`, `SESSION_COOKIE_SECURE`, `FORWARD_HEADERS_STRATEGY`, `PROVISION_*`, `TEST_DB_*`).
- `API.md` updated: `X-Request-Id`, `/actuator/health`, trimmed-length validation, CSRF rotation note, post-write hook wording.
- New docs: `docs/week17/{setup,user_guide,uat,lecture,checkpoint}.md` + `evidence/`.
- **No application code changes** — week 16's feature set is frozen; week 17 is packaging, configuration, docs and evidence only.

**Fixed defects during week 17:** none in product code. Two UAT findings were environmental/process issues (CSRF token rotation in my own test script; a stale jar process holding port 8080 pointed at the restore-check DB) — both diagnosed, worked around, and documented; see `uat.md` §Defects and `lecture.md` §4.

**Known limitations:** in-memory sessions (restart logs users out; data persists), manual `mysqldump` backups (rehearsed, not scheduled), no Flyway-style migrations (fresh-install SQL model), HTTPS termination delegated to deployment environment, local-only rehearsal (no public URL). Full list in `lecture.md` §5.

**Recovery strategy:** cross-reference `infoman1/week17/restore_report.md` — verified `mysqldump --single-transaction` → separate empty target `webdev2_clinic_restore_check` → row/view/constraint checks → app re-pointed at target and workflow re-verified. The project-owned procedure is also in `infoman1/week17/setup.md` §2.

## 2. Where the release actually ran

| Item | Location |
|---|---|
| Source | `https://github.com/stepanotchie/webdev2` branch `week17` |
| Build | `.\mvnw.cmd clean verify` → `target/clinic-0.0.1-SNAPSHOT.jar` (`evidence/mvnw_clean_verify.txt`) |
| Runtime command | `java -jar target\clinic-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod` with `DB_URL/DB_USERNAME/DB_PASSWORD` (+`SESSION_COOKIE_SECURE=false` for local HTTP) |
| Database | MySQL `webdev2_clinic` @ localhost:3306, installed from `db/*.sql` in order, runtime user `clinic_app` (no DDL) |
| Rehearsal type | **local packaged-release rehearsal** (remote hosting unavailable — recorded per Guide 3) |
| Startup proof | `evidence/packaged_jar_start.txt`, `evidence/packaged_jar_restart.txt` (JDBC URL, Tomcat :8080, `Started ClinicApplication`) |
| UAT proof | `docs/week17/uat.md` + `evidence/uat_api_transcript.txt` + 4 screenshots |

## 3. Acceptance self-check

- [x] Clean build and packaged startup succeed from `setup.md` instructions (`mvnw clean verify` log + two packaged starts).
- [x] Frontend/API/database connect in the release environment (same-origin static UI + `/api/**` + MySQL, all verified through the JAR).
- [x] Security works outside dev mode: prod profile, secure-cookie default, empty CORS default, CSRF+session enforced, role 403s (UAT1–UAT3).
- [x] Runtime account/secrets/schema separated: `clinic_app` least-privilege, `ddl-auto=validate`, secrets only in env vars, provisioning grants revoked.
- [x] UAT, restart persistence, API/user guides and release notes match the submitted code (this file, `uat.md`, `API.md`, `user_guide.md`).

## 4. Week 18 final-recording outline (draft)

Record against the **pinned week17 commit** running from the packaged JAR. Timestamp topics + test data:

| # | Segment | What to show | Test data |
|---|---|---|---|
| 1 | Requirements & architecture (0:00–1:30) | Slide/diagram: browser → same-origin Spring Boot → MySQL; roles | — |
| 2 | ERD & normalization (1:30–3:00) | `db/schema.sql` tables: `app_user`, `staff_account`, `pet`, `vaccine`, `vaccination_record`; FK/CHECK constraints | schema files |
| 3 | Auth & roles (3:00–4:30) | Sign-in screen → manager vs reader; reader write → 403 | `clinic.manager` / `clinic.reader` (fictional) |
| 4 | CRUD walkthrough (4:30–6:30) | Pets tab: filter `Dog`, paginate, add pet `UAT Final Pup`/`MC-FINAL-01`, edit email, details popup | pet id from live run |
| 5 | Report/view (6:30–7:30) | Pet details vaccination history; vaccines stock list showing Bordetella `0` | pet 1 Buddy; vaccine 4 |
| 6 | Transaction success (7:30–9:00) | Vaccinate Milo (id 5) — pick an in-stock vaccine; show stock decrement + record | pet 5, e.g. vaccine 3 FVRCP |
| 7 | Transaction failure/rollback (9:00–10:00) | Vaccinate with Bordetella (stock 0) → `409`, stock/history unchanged | pet 5 + vaccine 4 |
| 8 | Security & least privilege (10:00–11:30) | `SHOW GRANTS FOR 'clinic_app'`; anonymous `401`; logout → `401` | `clinic_app` grants output |
| 9 | Persistence & restore (11:30–13:00) | Restart JAR → data persists; show `infoman1/week17/restore_report.md` results | restore_check DB |
| 10 | Close: limitations & Q&A prep (13:00–14:00) | Known-limitations list from `lecture.md` §5 | — |

**Recording notes:** use the real running app (no slideshow substitutes); have the MySQL client open for the grants/stock checks; keep `SESSION_COOKIE_SECURE=false` only for the local HTTP recording and say so on camera.
