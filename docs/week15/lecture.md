# Week 15 (F3) – Lecture Notes: Authentication and Authorization

**Student:** Stephanie Mhay D. De Leon (2510576)

**Course:** WEBDEV2

**Repo:** https://github.com/stepanotchie/webdev2

**Branch:** `week15` (I created it from `week14` and kept all my CRUD and workflow code)

Until week 14, anybody who could reach `http://localhost:8080` could read, change and delete every record in my Pet Clinic. This week I fixed that. These notes explain, in my own words, **who** my system recognises, **what** each person may do, and **why** I built it this way. My executed tests are in [security_tests.md](security_tests.md) and my setup and defects are in [checkpoint.md](checkpoint.md).

---

## 1. Authentication versus authorization

| | Authentication | Authorization |
|---|---|---|
| Question | **Who** is sending this request? | **What may** this person do? |
| In my app | Username + password, then a session | The role (READER or MANAGER) checked against the endpoint |
| Failure status | **401 Unauthorized** (really "unauthenticated") | **403 Forbidden** |
| Where it happens | Spring Security filter chain (`UsernamePasswordAuthenticationFilter`) | `authorizeHttpRequests` rules **and** `@PreAuthorize` in the services |

The most important rule I learned: **the browser is not a security boundary.** My JavaScript hides the *Add*, *Edit*, *Delete* and *Vaccinate* controls from a READER, but that is only politeness. Anyone can open DevTools, or use `curl`, and send `DELETE /api/pets/1` directly. So the real check lives on the server, and the UI only mirrors it. I proved this in [security_tests.md](security_tests.md) by calling the API directly without the UI.

Two things that are **not** security for my API, and that I did not mix up with it:

- **CORS** only tells a *browser* which other origins may read responses. `curl` ignores it completely.
- **MySQL grants** limit what my *application's database account* can do. They say nothing about which *person* using the app may do what. I use both layers, but they answer different questions (section 7).

---

## 2. Roles, the permission matrix and ownership

### Why `staff_account` and not `app_user`

In my code `AppUser` is the **pet owner**, a client of the clinic. Owners never log in. The handbook also says account tables do not replace my three domain tables. So I did not put passwords on `app_user`. I added one new table, `staff_account`, for the **clinic staff** who use the system (`db/week15_auth.sql`). Owners stay what they were: data.

### My two roles

- **READER**: front-desk staff. They look things up (pets, owners, vaccine stock, vaccination history) but cannot change anything.
- **MANAGER**: clinic manager. Everything a READER can do, plus create / update / delete pets and owners, and record vaccinations (which changes vaccine stock).

### Permission matrix

| Endpoint | Anonymous | READER | MANAGER |
|---|:---:|:---:|:---:|
| Static page, `/css/**`, `/js/**` (no clinic data) | ✅ | ✅ | ✅ |
| `GET /api/auth/csrf` (a token only) | ✅ | ✅ | ✅ |
| `POST /api/auth/login` | ✅ | ✅ | ✅ |
| `GET /api/auth/me` | 401 | ✅ | ✅ |
| `POST /api/auth/logout` | needs token | ✅ | ✅ |
| `GET /api/pets`, `/api/pets/{id}`, `/api/pets/{id}/vaccinations` | 401 | ✅ | ✅ |
| `GET /api/owners`, `/api/owners/{id}` | 401 | ✅ | ✅ |
| `GET /api/vaccines`, `/api/vaccines/{id}` | 401 | ✅ | ✅ |
| `POST / PUT / PATCH / DELETE /api/pets…` | 401 (see note) | **403** | ✅ |
| `POST / PUT / DELETE /api/owners…` | 401 | **403** | ✅ |
| `POST /api/vaccinations` (the business workflow) | 401 | **403** | ✅ |
| `/actuator/health` | ✅ | ✅ | ✅ |
| Anything else I did not list | denied | denied | denied |

**Note on anonymous writes:** Spring runs the CSRF check *before* the login check. So an anonymous write **with** a valid token gets **401**, but an anonymous write **without** a token gets **403** ("Security token missing or expired"). That is why a dead session also looks like a 403 on writes (section 5).

I wrote the rule as **"every read needs a login, every write needs MANAGER, everything unlisted is closed"**. I chose "closed by default" (`anyRequest().denyAll()`) so that if I add a new endpoint next week and forget the security rule, it is *unreachable* instead of accidentally public.

### Where I check it (the "backend boundary")

1. **Request boundary:** `SecurityConfig.authorizeHttpRequests(...)` checks the URL and HTTP method before my controller runs.
2. **Service boundary:** every mutating method in `PetService`, `OwnerService` and `VaccinationService` has `@PreAuthorize("hasRole('MANAGER')")`. If I ever add a second controller or a scheduled job that calls the service, the rule still applies. Method security is switched on with `@EnableMethodSecurity`.

### Ownership: why I did not need it

The handbook says to enforce object ownership "where required". In my domain it is **not required**, and I want to explain why instead of just skipping it: ownership means *"this record belongs to this logged-in person, so only they may edit it"* (for example, a customer editing only their own orders). In my system the records (pets, owners, vaccines) belong to the **clinic**, not to an individual staff member, and the pet owners are not users. So a staff member's role decides the access, and there is no "my records" concept. If I later let pet owners log in to see **their own** pets, I would add an `owner_id` link on the account and check `pet.ownerId == currentUser.ownerId` inside the service. A role alone would not be enough there, because every owner would have the same role.

---

## 3. Authentication and password design

### Session or token? I chose server-side sessions

| | Server-side session (my choice) | Token (e.g. JWT) |
|---|---|---|
| What the browser holds | A random session id in an **HttpOnly cookie** | A signed token that JavaScript usually has to store |
| Logout | The server deletes the session, so access ends **immediately** | The token stays valid until it expires, unless I build a revocation list |
| Extra work | None, Spring Security does it | Key management, expiry, refresh, revocation |
| Risk I must handle | CSRF (cookies are sent automatically) | XSS stealing a token from `localStorage` |

My page and my API are served by the **same Spring Boot app on the same origin**, so cookies are simple and safe. The handbook recommends this baseline and warns against homemade token cryptography, so I did not build one.

### How the login works

1. The browser asks `GET /api/auth/csrf` and receives a token (section 5).
2. It sends `POST /api/auth/login` as a form (`username`, `password`) with the token in the `X-CSRF-TOKEN` header.
3. Spring Security's `UsernamePasswordAuthenticationFilter` loads the account through my `StaffUserDetailsService`, hashes the typed password with BCrypt and compares it with the stored hash.
4. On success Spring creates a **new session id** (this prevents *session fixation*: an attacker cannot give me a session id in advance and then use it after I log in), rotates the CSRF token, and my `loginSuccess` handler answers `200` with `{ "username", "role" }`.
5. On failure my handler answers `401 "Invalid username or password."` The message is the **same** for a wrong password, an unknown user and a disabled account, so nobody can find out which usernames exist.

### Password storage

- I use Spring's `PasswordEncoder` abstraction with `BCryptPasswordEncoder(12)`. BCrypt is **adaptive** (the cost factor 12 means 2¹² rounds, and I can raise it as computers get faster), **salted** (two users with the same password get different hashes) and **one-way** (there is no way to "decrypt" it). I did not use plain text, MD5/SHA-256 on their own, or reversible encryption, because if my database leaks, reversible or fast hashes can be cracked or reversed quickly.
- The database column is `password_hash` and has a `CHECK` that a value must be exactly 60 characters starting with `$2a$`/`$2b$`/`$2y$`. So even a careless script **cannot** insert a plain-text password.
- The hash never leaves the server. `CurrentUserDTO` has only `username` and `role`. `StaffAccount.toString()` leaves the hash out so it cannot end up in a log. I never log the raw password.

### Account provisioning (no public registration)

A public sign-up form would let anyone try to create a MANAGER account, so I did not build one (the handbook says it is not required). Instead I created a small opt-in tool, `AccountProvisioner`, that only runs with the Spring profile `provision`:

- It reads two passwords I chose from my **local, git-ignored `.env`** (`PROVISION_MANAGER_PASSWORD`, `PROVISION_READER_PASSWORD`).
- It requires at least 12 characters, hashes them with the same BCrypt encoder and inserts or updates `clinic.manager` and `clinic.reader` (fictional accounts).
- The role is **fixed in my code**, never taken from a request. No HTTP payload can ever say "make me a MANAGER".
- Nothing with a working password is committed. `.env.example` has placeholders only.

**Limitation I know about:** my login has no lockout or rate limit, so someone could try many passwords. BCrypt slows each guess, but a real deployment should add throttling.

---

## 4. My security configuration, explained piece by piece

All of it is in `src/main/java/com/clinic/security/SecurityConfig.java`.

| Piece of code | What it does and why I wrote it |
|---|---|
| `@EnableWebSecurity`, `@EnableMethodSecurity` | Switch on the filter chain and `@PreAuthorize` checks |
| `PasswordEncoder` bean (`BCryptPasswordEncoder(12)`) | The one encoder used for hashing at provisioning **and** for checking at login |
| `StaffUserDetailsService` | Finds the account by username and gives Spring the hash, the role and "disabled" status. It never sees a raw password |
| `.cors(withDefaults())` + `CorsConfigurationSource` bean | CORS runs **inside** the security chain so a preflight (which has no cookie) is not rejected. Only origins from `CORS_ALLOWED_ORIGINS` are allowed, no `*`, because `*` cannot be combined with credentials |
| CSRF left **enabled** (default) | The token is kept in the server session (`HttpSessionCsrfTokenRepository`). I did not disable it to make `fetch` work |
| `.httpBasic(disable)` | No browser pop-up login; only my session login exists |
| `.requestCache(disable)` | Spring would otherwise remember rejected requests to redirect after login. I never redirect, so this avoids creating useless sessions for anonymous calls |
| `.formLogin(... loginProcessingUrl("/api/auth/login") ... successHandler ... failureHandler)` | Spring's own login filter, but my handlers answer **JSON** instead of redirecting |
| `.logout(... logoutUrl("/api/auth/logout") ... invalidateHttpSession ... deleteCookies("JSESSIONID"))` | Logout is a `POST` with a CSRF token. It destroys the server session and removes the cookie |
| `.exceptionHandling(entryPoint, accessDeniedHandler)` | Anonymous → **401 JSON**, not a redirect to an HTML login page. Logged in but not allowed, or a bad CSRF token → **403 JSON**. This is why the frontend never gets "Unexpected token <" |
| `.authorizeHttpRequests(...)` | The permission matrix from section 2, first matching rule wins, ending in `denyAll()` |

### A trap I avoided

My `GlobalExceptionHandler` from week 11 has a catch-all `@ExceptionHandler(Exception.class)` that returns `500`. A `@PreAuthorize` failure throws `AccessDeniedException` *inside* Spring MVC, so the catch-all would have turned a "forbidden" into a misleading **500**. I added explicit handlers: `AccessDeniedException` → 403 and `AuthenticationException` → 401. (URL-level denials never reach the handler, because the security filter answers first.)

---

## 5. CSRF, CORS and cookies

### The CSRF threat in one story

My browser stores the session cookie after I log in, and the browser attaches that cookie to **every** request to my site, including requests started by a **different** website. If I visit an evil page while I am logged in, that page could make my browser send `POST /api/owners` or `DELETE /api/pets/1` to my app, with my cookie, without me noticing. That is **Cross-Site Request Forgery**. The server cannot tell it from a real click, because the cookie is valid.

The defence is a **CSRF token**: a secret value that is *not* in a cookie. The real page fetches it and puts it in a header. An evil page cannot read it (the browser's same-origin policy blocks it from reading my API's response) and cannot guess it, so its forged request has no valid token and gets **403**.

### Token lifecycle in my app

```mermaid
sequenceDiagram
  participant B as Browser (api.js)
  participant S as Spring Security
  B->>S: GET /api/auth/csrf (no cookie yet)
  S-->>B: token A + Set-Cookie JSESSIONID (anonymous session holds token A)
  B->>S: POST /api/auth/login + header X-CSRF-TOKEN: A
  S->>S: token A matches, password OK, NEW session id, token rotated to B
  S-->>B: 200 {username, role} + new JSESSIONID cookie
  B->>B: forget token A (clearCsrf)
  B->>S: GET /api/auth/csrf
  S-->>B: token B
  B->>S: POST /api/owners + X-CSRF-TOKEN: B
  S-->>B: 201 Created
  B->>S: POST /api/auth/logout + X-CSRF-TOKEN: B
  S->>S: session destroyed
  S-->>B: 204 + cookie deleted
  B->>B: forget token B
```

Rules I follow in `api.js`:

- The token lives **in memory only**, in the variable `csrfState`. Never in `localStorage`, never in the page source.
- It is sent on every `POST`, `PUT`, `PATCH`, `DELETE` (and therefore on login and logout), never on `GET`.
- I throw it away after login, after logout and after any `403`, because Spring rotates it, and then fetch a fresh one.
- An expired session shows a clear "Your session has expired" sign-in screen. A dead session actually answers a **write** with **403** (the CSRF check runs *before* the login check), so after any 403 my code calls `GET /api/auth/me`: if that returns 401, I show the sign-in prompt; if it returns 200, the person is still signed in and the 403 was about their role.

### Cookie settings (`application.properties`)

| Setting | Value | Why |
|---|---|---|
| `http-only` | `true` | JavaScript cannot read the session id, so an XSS bug cannot steal it |
| `same-site` | `lax` | The browser does not attach the cookie to cross-site `POST/PUT/DELETE`; a second layer behind the token |
| `secure` | `false` locally, `true` with HTTPS (`SESSION_COOKIE_SECURE`) | A `Secure` cookie is never sent over plain `http://localhost`, so it would break my local login; in a deployment with HTTPS it must be on |
| `timeout` | `30m` | An idle session ends by itself |

I do not store the password or session id in `localStorage`, and the password input is cleared after every submit.

### CORS is a different thing

| | CSRF protection | CORS |
|---|---|---|
| Protects against | A foreign page making my browser send a forged, cookie-carrying request | A foreign page **reading** my API's responses |
| Enforced by | My server (token check) | The browser (using headers my server sends) |
| Stops `curl`? | Yes (no token = 403) | **No** (curl ignores CORS) |
| Authentication? | No | **No** |

My decision: I serve the page and the API from **one origin** (`http://localhost:8080`), so no CORS entry is needed at all and cookies need no special handling. For the Live Server case (`:5500`) I would set `CORS_ALLOWED_ORIGINS=http://localhost:5500` (an exact origin, never `*`), `credentials: "include"` in the frontend (`API_BASE` set), and the cookie must still be sent (localhost ports are the same *site*, so `SameSite=Lax` works). I tested only the same-origin setup (`http://localhost:8080`). The cross-origin setup is implemented but untested, so I do not rely on it.

---

## 6. Role-aware frontend (convenience, not security)

- `auth.js` calls `GET /api/auth/me` on start-up. A `401` shows the sign-in form; a `200` shows the app.
- Elements with `data-requires-role="MANAGER"` (Add pet, Add owner, the Vaccinate tab) are hidden for a READER. The table builders in `pets.js` and `owners.js` only create Edit/Delete buttons when `auth.isManager()`.
- If I change `auth.user.role` to `"MANAGER"` in the DevTools console while signed in as the READER and call `applyRoleVisibility()`, the buttons appear, but pressing one still gets **403** from the server, because the role check does not trust the browser. That is my extra test X1 in [security_tests.md](security_tests.md), and it is how I check that the UI is not the protection.

---

## 7. Defence in depth: three separate locks

1. **The database account.** The app connects as `clinic_app`, not `root` (`db/week15_app_user.sql`). It has `SELECT/INSERT/UPDATE/DELETE` only on the tables where my code needs them, only `SELECT, UPDATE` on `vaccine`, only `SELECT, INSERT` on `vaccination_record`, only `SELECT` on `staff_account`, and no `DROP`, `ALTER` or `GRANT`. If someone found an SQL bug, the damage is limited.
2. **The URL rules** in `SecurityConfig` (who may call which endpoint).
3. **`@PreAuthorize`** in the service layer (who may run which business method).

These answer three different questions: "what may my application's account do in MySQL?", "which person may call this URL?" and "which person may run this action?" None of them replaces the others.

---

## 8. Reading the test results: 401 versus 403 versus CSRF

| Situation | Status | How I tell it apart |
|---|---|---|
| No valid session, read or write with a **valid** token | **401** | Message "Authentication required" |
| Valid session, role too low, **valid** token | **403** | Message "You do not have permission to do this." |
| Valid session and role, token **missing or wrong** | **403** | Message "Security token missing or expired." |
| Session expired and the old token no longer matches | **403** on a write | `GET /api/auth/me` then returns **401** |
| Wrong password | **401** | Message "Invalid username or password." |

Both the role failure and the CSRF failure are **403**, so I **cannot** tell them apart by the status number. I use the message **and** I control the test: for a role test I always send a *valid* session *and* a *valid* token, so the only thing that can be wrong is the role. If I had tested "READER cannot write" without a token, I would have seen 403 anyway and wrongly concluded that roles work (the handbook warns about exactly this). After each denied write I also checked that the **database rows did not change**.

My real results for the eight required scenarios are in [security_tests.md](security_tests.md). Summary of what I observed:

| Case | What I expected | What I actually saw (6 Dec 2026) |
|---|---|---|
| S1 anonymous read | 401 | **401** |
| S2 valid login | 200 | **200** `{"username":"clinic.manager","role":"MANAGER"}` |
| S3 wrong password | 401 | **401**, generic message |
| S4 READER reads | 200 | **200**; the page shows only the Details button |
| S5 READER writes (valid token) | 403, rows unchanged | **403** "You do not have permission to do this."; owners 3 → 3 |
| S6 MANAGER writes (valid token) | 201 | **201**, new owner id 4 (then deleted again) |
| S7 MANAGER writes, no/invalid token | 403 "token", rows unchanged | **403** both times, "Security token missing or expired. Please try again."; owners 4 → 4 |
| S8 after logout | 204, then 401 on the old cookie | **204**, then **401** with the replayed cookie |

The script printed **ALL CASES PASSED**. The only thing that could have fooled me is S5 versus S7, and the difference in the two messages (permission versus security token) shows that the roles are really enforced and CSRF is not the only thing blocking writes.

---

## 9. What I learned and what I would still improve

- The biggest surprise was that **two different problems both give 403** (role and CSRF), and that an expired session also shows up as a 403 on writes. Designing the test context carefully mattered more than the code.
- Spring Security is easy to turn on and easy to misconfigure. Making the default **"deny"** and answering with **JSON, not redirects**, solved most of my problems.
- I did **not** build: login lockout, password change, HTTPS locally, or automated Spring Security tests (those belong to week 16). I list them as known defects in [checkpoint.md](checkpoint.md) instead of hiding them.