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

/*
 * The one function every request goes through (GET, POST, PUT, PATCH, DELETE).
 * A response can be JSON, an empty 204, or an error body, so it must not call response.json() blindly:
 *   - 204 No Content (a successful DELETE) has no body at all -> body = null
 *   - JSON bodies are parsed; anything else (for example an HTML error page) is NEVER shown to the user
 *   - !response.ok -> throw ApiError(message, status, details) using my week 11 ErrorResponse { status, message, errors }
 * Week 15 will add the session / CSRF header here, in this one place.
 */
async function request(path, options = {}) {
  let response;
  try {
    response = await fetch(`${API_BASE}${path}`, {
      ...options,
      headers: { Accept: "application/json", ...(options.headers || {}) },
    });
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
    const message = details && details.message ? details.message : `Request failed (${response.status})`;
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
