# Week 18 – Final Submission (WEBDEV2)

**Student:** Stephanie Mhay D. De Leon (2510576) — sole contributor
**Repository:** https://github.com/stepanotchie/webdev2
**Final branch:** `finals` → https://github.com/stepanotchie/webdev2/tree/finals (created from `week17` @ `8c16858`; identical tree, docs/week18 added)
**Paired INFOMAN1 release:** https://github.com/stepanotchie/infoman1/tree/main/week18 (database bundle `week18/release/`: `schema/seed/views/week15_auth.sql` byte-identical to this repo's `db/`; `access_control.sql` is the expanded sanitized privilege template)
**Unlisted walkthrough video:** https://youtu.be/zftFuuU2Jcg — "Pet Clinic - Full-Stack Release and Walkthrough"; timestamp index below; verify signed-out playback before submitting.

## Timestamp index (combined WEBDEV2 + INFOMAN1 video)

| Time | Chapter | Covers |
|---|---|---|
| 0:00–2:00 | Identity & what I built | student ID, Pet Clinic overview, `finals` branch, `week18` folder |
| 2:00–5:00 | How a request travels through the app | `api.js` → security filter → `PetController` → `PetService` → `PetRepository` → MySQL |
| 5:00–8:00 | Database design (INFOMAN1) | five tables, PK/FK/CHECK constraints, delete policy, report view with LEFT JOIN |
| 8:00–13:00 | Live app demo | login, pets filter/sort/pagination, pet details, create/edit, delete-policy refusal vs allowed delete |
| 13:00–16:00 | Security proof via API | anonymous 401, CSRF token rotation (stale 403 vs fresh 200), reader-role 403s, logout → 401 |
| 16:00–19:30 | Vaccination transaction & savepoints | atomic record + stock −1, out-of-stock 409 with zero DB change, MySQL verification, SQL `SAVEPOINT`/`ROLLBACK TO`/`ROLLBACK` demo |
| 19:30–22:00 | Database users & least privilege | `clinic_app`/`clinic_report`/`clinic_backup`/`clinic_restore*` grants, denied DDL (1142) and CHECK (3819), revoke/restore evidence |
| 22:00–24:30 | Tests & release | `mvnw test` 21/21, fixed 500→409 defect, packaged `java -jar` start, env var names |
| 24:30–26:30 | Backup & restore proof | `mysqldump` → `webdev2_clinic_restore_check` → counts/views/constraints → app on `clinic_restore_app` |
| 26:30–28:00 | Wrap-up & limitations | sole contribution, same-origin monolith tradeoff, honest limits, thank you |

## Document index

- Setup/build/run/deploy: `docs/week17/setup.md` (final, unchanged)
- API reference: `API.md` (root)
- User guide: `docs/week17/user_guide.md`
- Release UAT: `docs/week17/uat.md`
- Final exam reasoning: `docs/week18/lecture.md`
- Executed test/acceptance results: `docs/week18/test_report.md` + `docs/week18/evidence/`
- Readiness audit: `docs/week18/readiness.md`
- Prior milestone evidence (unchanged): `docs/week13`–`docs/week16/`

## Contributor declaration

All design, code, tests, documentation, UAT execution, backup/restore rehearsal and recording are the sole work of Stephanie Mhay D. De Leon (2510576). No group members.

## Known limitations (declared)

In-memory sessions (restart ends sessions; data persists); manual `mysqldump` backups without scheduling/PITR; fresh-install schema model (no Flyway migrations); HTTPS termination delegated to the deployment environment; local packaged rehearsal only — no public hosting.
