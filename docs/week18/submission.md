# Week 18 – Final Submission (WEBDEV2)

**Student:** Stephanie Mhay D. De Leon (2510576) — sole contributor
**Repository:** https://github.com/stepanotchie/webdev2
**Final branch:** `finals` → https://github.com/stepanotchie/webdev2/tree/finals (created from `week17` @ `8c16858`; identical tree, docs/week18 added)
**Paired INFOMAN1 release:** https://github.com/stepanotchie/infoman1/tree/main/week18 (database bundle `week18/release/`: `schema/seed/views/week15_auth.sql` byte-identical to this repo's `db/`; `access_control.sql` is the expanded sanitized privilege template)
**Unlisted walkthrough video:** `PASTE_YOUTUBE_UNLISTED_URL_HERE` — timestamp index below; verify signed-out playback before submitting.

## Timestamp index (combined WEBDEV2 + INFOMAN1 video)

| Time | Chapter | Covers |
|---|---|---|
| 0:00–1:30 | Identity, problem, release topology | student, Pet Clinic requirements, repo/branch, same-origin monolith |
| 1:30–4:00 | Architecture request trace | `api.js` → `PetController`/DTO → `PetService` → `PetRepository`/JPA → MySQL and back |
| 4:00–6:30 | Data design (INFOMAN1) | ERD, PK/FK/CHECK, normalization, delete policy, views |
| 6:30–10:00 | Authenticated browser workflow | login, pets/owners CRUD, relationship selection, filter/pagination, reload persistence |
| 10:00–13:00 | Negative & security cases | invalid/duplicate/404, anonymous 401, reader 403, logout, CSRF missing-token 403 vs valid 200 |
| 13:00–16:00 | Business integrity | vaccinate success (record + stock −1), out-of-stock 409 rollback, SQL SAVEPOINT demo, `FOR UPDATE` concurrency |
| 16:00–19:00 | Access control & least privilege | `clinic_app`/`clinic_report`/`clinic_backup`/`clinic_restore*` grants, denied DDL/CHECK, revoke/restore evidence |
| 19:00–21:30 | Testing & release | `mvnw test` totals, one fixed defect, packaged `java -jar` start/restart, env var names |
| 21:30–23:30 | Recovery & restore verification | `mysqldump` → `webdev2_clinic_restore_check` → app on restore target |
| 23:30–25:00 | Individual defense & limitations | own contribution, tradeoff, root-cause diagnosis, honest limits |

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
