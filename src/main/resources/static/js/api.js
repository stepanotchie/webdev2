"use strict";

const API_BASE = (window.APP_CONFIG && window.APP_CONFIG.API_BASE) || "";

class ApiError extends Error {
  constructor(message, status, details) {
    super(message);
    this.name = "ApiError";
    this.status = status;   // 0 = the request never got an HTTP response
    this.details = details; // parsed JSON error body (my ErrorResponse), if there was one
  }
}

// Same origin -> "same-origin" cookies. A separate API origin needs "include" (and CORS_ALLOWED_ORIGINS on the server).
const CREDENTIALS = API_BASE ? "include" : "same-origin";
const SAFE_METHODS = ["GET", "HEAD", "OPTIONS"];

/*
 * Week 15: the CSRF token. The session cookie is sent by the browser automatically, which is exactly why an
 * attacker's page could try to ride on it. So every state-changing request must ALSO carry this token in a header
 * that a foreign page cannot read or set. I keep it only in memory (never in localStorage) and throw it away
 * whenever the security state changes (login, logout, a 403), because Spring rotates it.
 */
let csrfState = null;

function clearCsrf() {
  csrfState = null;
}

async function getCsrf() {
  if (csrfState) return csrfState;
  let response;
  try {
    response = await fetch(`${API_BASE}/api/auth/csrf`, { credentials: CREDENTIALS, headers: { Accept: "application/json" } });
  } catch (cause) {
    throw new ApiError("Can't connect to the server. Please make sure it is running, then try again.", 0);
  }
  if (!response.ok) throw new ApiError(`Could not get a security token (${response.status}).`, response.status);
  csrfState = await response.json(); // { headerName, parameterName, token }
  return csrfState;
}

/*
 * The one function every request goes through (GET, POST, PUT, PATCH, DELETE).
 * A response can be JSON, an empty 204, or an error body, so it must not call response.json() blindly:
 *   - 204 No Content (a successful DELETE or logout) has no body at all -> body = null
 *   - JSON bodies are parsed; anything else (for example an HTML error page) is NEVER shown to the user
 *   - !response.ok -> throw ApiError(message, status, details) using my ErrorResponse { status, message, errors }
 * Week 15 adds, in this one place:
 *   - credentials, so the HttpOnly session cookie is sent
 *   - the CSRF header on every POST / PUT / PATCH / DELETE
 *   - 401 -> "session expired" prompt (unless the caller is the login itself: skipSessionHandling)
 *   - 403 -> forget the token and check whether my session is still alive (a dead session also gives 403 on writes,
 *            because the CSRF check runs before the login check)
 */
async function request(path, options = {}) {
  const { skipSessionHandling = false, ...fetchOptions } = options;
  const method = (fetchOptions.method || "GET").toUpperCase();
  const headers = { Accept: "application/json", ...(fetchOptions.headers || {}) };

  if (!SAFE_METHODS.includes(method)) {
    const csrf = await getCsrf();
    headers[csrf.headerName] = csrf.token;
  }

  let response;
  try {
    response = await fetch(`${API_BASE}${path}`, { ...fetchOptions, credentials: CREDENTIALS, headers });
  } catch (cause) {
    // fetch() rejects for "connection refused" AND for CORS blocks; DevTools -> Network/Console tells them apart.
    throw new ApiError("Can't connect to the server. Please make sure it is running, then try again.", 0);
  }

  const type = response.headers.get("content-type") || "";
  let body = null;
  if (response.status !== 204) {
    try {
      body = type.includes("application/json") ? await response.json() : await response.text();
    } catch (parseError) {
      body = null; // a broken body must not hide the real status code
    }
  }

  if (!response.ok) {
    const details = body !== null && typeof body === "object" ? body : null;
    let message = details && details.message ? details.message : `Request failed (${response.status})`;

    if (response.status === 401 && !skipSessionHandling) {
      message = "Your session has expired. Please sign in again.";
      if (typeof handleSessionExpired === "function") handleSessionExpired(message);
    } else if (response.status === 403 && !skipSessionHandling) {
      clearCsrf(); // the next write fetches a fresh token
      if (typeof checkSessionAfter403 === "function") await checkSessionAfter403();
    }
    throw new ApiError(message, response.status, details);
  }
  return body;
}

// Small wrappers so the rest of my code reads clearly.
function getJson(path) {
  return request(path);
}

function sendJson(method, path, payload) {
  return request(path, {
    method,
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
}

function deleteResource(path) {
  return request(path, { method: "DELETE" }); // resolves to null for 204
}

// Spring returns the page either flat ({content, number, totalPages, ...}) or nested under "page".
// Read both so the UI does not depend on one serialization mode.
function pageMeta(page) {
  const m = page.page || page;
  const number = m.number ?? 0;
  const totalPages = m.totalPages ?? 1;
  const totalElements = m.totalElements ?? page.content.length;
  return { number, totalPages, totalElements, first: number <= 0, last: number >= totalPages - 1 };
}
