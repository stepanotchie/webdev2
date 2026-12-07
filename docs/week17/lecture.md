# Week 17 (F5) – Lecture Notes: Deployment Topology, Release Configuration and Handoff

**Student:** Stephanie Mhay D. De Leon (2510576)  
**Course:** WEBDEV2  
**Repo:** https://github.com/stepanotchie/webdev2  
**Branch:** `week17` (final feature freeze on top of `week16`; no framework upgrade, no new features)

Week 16 proved the application *works*. Week 17 proves it can be *released*: a clean `./mvnw clean verify`, a packaged `target/clinic-0.0.1-SNAPSHOT.jar`, a `prod` profile with no localhost defaults, a reviewed MySQL bundle owned by a maintainer, and a six-scenario UAT executed against the packaged artifact rather than the IDE.

---

## 1. Deployment topology and the request path

I deliberately kept the **monolith topology**: one Spring Boot process serves both the vanilla JS frontend (`src/main/resources/static`) and the `/api/**` JSON API on the same origin (`http://localhost:8080`).

Why this is the right release choice for my system:

- **Session authentication needs same-origin cookies.** I use a server-side `HttpSession` with an `HttpOnly` cookie as the login credential. Serving frontend and API from one origin means the browser sends the cookie automatically, `SameSite=Lax` behaves predictably, and I do not have to reason about third-party-cookie blocking.
- **CSRF stays simple.** My writes require the `X-CSRF-TOKEN` header issued by `GET /api/auth/csrf`. Same-origin deployment means the token endpoint, the cookie, and the writes all share one origin — no CORS preflight is involved in the normal release path.
- **One artifact, one process, one port.** The release is `java -jar target/clinic-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod`. There is no Node build step, no separate static host to keep in sync, and the "frontend API base" problem (`config.js` `API_BASE`) defaults to `""` — same origin — so it cannot accidentally point at my laptop when deployed elsewhere.

Request path in production: `browser → HTTPS (TLS terminator or the JVM) → Tomcat :8080 → Spring Security filter chain (session + CSRF) → controller → service (@Transactional) → MySQL via HikariCP as clinic_app`. If a reverse proxy terminates TLS, `server.forward-headers-strategy` must stay `none` unless the proxy is trusted — blindly trusting `X-Forwarded-*` lets a client spoof scheme/host and can break secure-cookie decisions. I configured it as an explicit opt-in (`FORWARD_HEADERS_STRATEGY=framework` only behind a known proxy).

If someone later splits frontend and backend onto different origins, the cost is explicit and documented: `CORS_ALLOWED_ORIGINS` must name the exact frontend origin, `credentials` must be allowed, cookies need `SameSite=None; Secure`, and the whole matrix must be re-tested in that environment. I did not leave the dev CORS default (`http://localhost:3000`) active in `prod` — `application-prod.properties` defaults it to empty.

## 2. Configuration, cookies and secrets

| Decision | Release setting | Reason |
|---|---|---|
| Profile | `prod` (`application-prod.properties`) | No localhost fallbacks: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` are **required** — the app refuses to guess |
| Secrets | environment variables / `.env` (git-ignored); `.env.example` lists names only | No password, DSN credential or key is committed; `setup.md` shows `Read-Host`-style prompting |
| Session cookie | `HttpOnly`, `SameSite=Lax`, `Secure` default **true** in prod, 30 min timeout | The cookie *is* the credential; `Secure` requires HTTPS, so local HTTP rehearsals must explicitly set `SESSION_COOKIE_SECURE=false` (documented) |
| Actuator | only `health` exposed, `show-details=never` | Liveness proves process + pool are up; it deliberately does **not** prove business workflows work, and exposes no internals |
| Error responses | `include-stacktrace/message/exception/binding-errors = never` + `X-Request-Id` | No stack traces or binding internals leak; request IDs correlate with safe logs |
| Hibernate | `ddl-auto=validate` | The runtime account cannot create/alter tables; schema drift fails fast at startup instead of silently mutating |

## 3. Schema release strategy: install ≠ run

The database release is a **reviewed SQL bundle** (`db/` here, mirrored byte-for-byte in `infoman1/week17/release/`): `schema.sql` → `seed.sql` → `views.sql` → `week15_auth.sql`, executed in that order by a maintainer as an administrative account *before* the application starts. There is no auto-DDL at runtime: `clinic_app` holds only `SELECT/INSERT/UPDATE/DELETE` on the tables it needs and `SELECT` on `staff_account`, with no `CREATE/ALTER/DROP/GRANT`.

Migration ownership: schema changes are made by editing the reviewed SQL files and re-running them on a fresh database (the project is pre-production; there is no production data to migrate). `ddl-auto=validate` means if entities and schema ever diverge, startup fails loudly — the failure mode is "fix the SQL", never "Hibernate quietly alters production".

Account provisioning is also separated: staff accounts (`clinic.manager`, `clinic.reader`) are created by the one-time `provision` Spring profile, which needs temporary `INSERT/UPDATE` on `staff_account`; those grants are revoked immediately after. Passwords come from `PROVISION_*_PASSWORD` env vars, are BCrypt-hashed, and are never stored or published.

## 4. One UAT finding, analysed

**Finding:** while running UAT I discovered writes landing in the wrong database. An old `clinic-0.0.1-SNAPSHOT.jar` process from an earlier session still held port 8080 — pointed at `webdev2_clinic_restore_check` — so my "webdev2_clinic" UAT actually wrote vaccination records into the restore-check schema. I caught it only because post-write row counts didn't match (`AUTO_INCREMENT` was 18 while the target table showed max id 6).

**Root cause and fix:** it was an environment/process problem, not application code — two instances can coexist only if ports differ, and the stale one owned 8080. The fix was operational: stop the stale process, restart, and **verify the JDBC URL printed in the startup log** before trusting any run. I added that check to `uat.md`/`checkpoint.md` and it is exactly why the release docs tell a maintainer to read the `Database JDBC URL` line at boot.

**Lesson for the rubric:** a green health check is not proof you are testing the right system. Liveness (`/actuator/health`) tells you *a* database answered; the JDBC URL in the log plus row-level verification tells you it was the *intended* one. This is also why `restore_report.md` (INFOMAN1) records source and target names explicitly.

## 5. Recovery limitations (honest list)

- **No automated DB migrations.** Schema evolution is "edit reviewed SQL + reinstall on a fresh DB". Acceptable now; a real production system would need a migration tool (Flyway/Liquibase) — noted as a limitation, not a defect.
- **Backups are manual.** `mysqldump --single-transaction` is documented and rehearsed (see `infoman1/week17/restore_report.md`), but there is no scheduled backup job; recovery is a documented manual procedure, point-in-time recovery is not configured.
- **Session store is in-memory.** Restarting the app logs everyone out (sessions do not survive restart — acceptable; data does, which UAT6 proves). A shared session store would be needed for multi-instance deployment.
- **HTTPS is not terminated by the app in this rehearsal.** `SESSION_COOKIE_SECURE=true` is the prod default; the local run used `false` over plain HTTP. A real public deployment needs TLS at the proxy/JVM and the forwarded-header decision documented above.
- **No remote hosting was used** (no instructor-accessible environment; per the brief a local packaged rehearsal is acceptable). Everything above is environment-agnostic configuration, but it has only been executed locally.

## 6. Handoff reasoning

The release is reproducible because every hidden assumption was made explicit: exact artifact name (`clinic-0.0.1-SNAPSHOT.jar`), exact SQL order, exact env var names, exact profile, exact verification commands, and exact expected outputs. `setup.md` is written for a maintainer who has never seen this laptop; `API.md` matches the shipped request/response shapes including CSRF rotation; `user_guide.md` describes the real screens. A new person should be able to go from empty database to verified running release without asking me a single question — that is the standard I held the docs to.
