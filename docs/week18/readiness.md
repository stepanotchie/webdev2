# Week 18 – Release-Readiness Audit (WEBDEV2, ongoing assessment 6)

**Auditor:** Stephanie Mhay D. De Leon (2510576) · **Date:** 7 December 2026 · **Branch:** `finals`

## File manifest & source locations

| Required item | Location | Verified |
|---|---|---|
| Complete source + Maven wrapper | repo root (`pom.xml`, `mvnw`, `mvnw.cmd`, `src/`) | ✅ on `finals` |
| Vanilla JS frontend | `src/main/resources/static/` | ✅ |
| Schema/seed/views/auth SQL | `db/schema.sql`, `seed.sql`, `views.sql`, `week15_auth.sql`, `week15_app_user.sql`, `week16_test_db.sql` | ✅ matches `infoman1/week18/release/` |
| Config examples (no secrets) | `.env.example`, `src/main/resources/application{,-prod,-test,-mysql-test}.properties` | ✅ placeholders only |
| Automated tests | `src/test/java` — 21 tests | ✅ 21/21 pass on `finals` |
| `docs/week18/submission.md` | this folder | ✅ |
| `docs/week18/lecture.md` | this folder | ✅ |
| `docs/week18/test_report.md` + `evidence/` | this folder | ✅ build log, start/restart logs, UAT transcript, 4 screenshots, test summary |
| Setup/API/user guides | `docs/week17/setup.md`, `API.md`, `docs/week17/user_guide.md` | ✅ referenced from `submission.md` |
| `docs/week18/readiness.md` | this file | ✅ |

## Repository permission check

- `https://github.com/stepanotchie/webdev2` — public repo, branch `finals` pushed (`git push -u origin finals`); assessor can browse source without authentication.
- All week18 commits authored solely by `stepanotchie <stephaniemhaydeleon@lorma.edu>`; no co-author trailers.
- Paired release: `https://github.com/stepanotchie/infoman1/tree/main/week18` (public).

## Video check (to complete at upload)

- [x] Video uploaded to YouTube as **Unlisted** (not private/public). — https://youtu.be/zftFuuU2Jcg
- [ ] Playback verified in a signed-out/private browser window.
- [ ] Audio audible; narration intelligible; on-screen text/code readable at 1080p.
- [x] Timestamp index in `submission.md` matches actual video chapters (10 chapters, 0:00–56:45).
- [ ] Video demonstrates the `finals` branch build (`clinic-0.0.1-SNAPSHOT.jar`); no passwords visible anywhere (terminal, screenshots, docs).

## Requirement → document/timestamp map

See `submission.md` §Timestamp index — every final-exam sequence item (identity, architecture, ERD, browser workflow, negative/security, CSRF, business integrity + savepoint, access control, testing/release, recovery, individual defense) maps to a chapter and to files in this repo or `infoman1/week18/`.

## Known-limitations declaration

Present in `submission.md` §Known limitations and `lecture.md` §5 — sessions in-memory, manual backups, fresh-install schema, local rehearsal only.
