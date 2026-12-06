"use strict";

/*
 * Week 15: login, logout and "who am I" in the browser.
 *
 * What lives where:
 *   - the session id is in an HttpOnly cookie. JavaScript cannot read it, and I never store anything secret
 *     (no password, no session id, no token) in localStorage or sessionStorage.
 *   - the CSRF token is in memory only (api.js).
 *   - `auth.user` below holds only { username, role }. It decides which buttons I SHOW. It never decides what is
 *     ALLOWED: the server checks the role on every request again, so editing this object in DevTools gains nothing.
 */
const auth = {
  user: null,
  isManager() {
    return this.user !== null && this.user.role === "MANAGER";
  },
};

const loginStatus = () => $("#login-status");

/* ---------- screens ---------- */

function showLogin(message = "", kind = "info") {
  auth.user = null;
  clearCsrf();
  // Close anything that is open, so no record stays on screen after sign-out or expiry.
  document.querySelectorAll("dialog[open]").forEach((d) => d.close());
  // Forget everything the previous person saw or typed (open forms, table rows, status banners).
  if (typeof closePetForm === "function") closePetForm();
  if (typeof closeOwnerForm === "function") closeOwnerForm();
  document.querySelectorAll("#app-shell tbody").forEach((body) => body.replaceChildren());
  document.querySelectorAll("#app-shell .status").forEach((node) => setStatus(node, "", ""));
  $("#app-shell").hidden = true;
  $("#user-bar").hidden = true;
  $("#boot-status").hidden = true;
  $("#login-section").hidden = false;
  $("#login-password").value = "";
  setStatus(loginStatus(), message, message ? kind : "");
  $("#login-username").focus();
}

function enterApp(user) {
  auth.user = user;
  $("#login-section").hidden = true;
  $("#boot-status").hidden = true;
  $("#app-shell").hidden = false;
  $("#user-bar").hidden = false;
  $("#user-info").textContent = `${user.username} (${user.role === "MANAGER" ? "Manager" : "Reader"})`;
  applyRoleVisibility();
  selectTab("pets"); // always start on a tab every role may see
}

// Hide the controls this role cannot use. This is a convenience only; the backend enforces the same rule.
function applyRoleVisibility() {
  document.querySelectorAll("[data-requires-role]").forEach((node) => {
    node.hidden = auth.user === null || node.dataset.requiresRole !== auth.user.role;
  });
}

/* ---------- hooks called by api.js ---------- */

function handleSessionExpired(message) {
  if (auth.user === null) return; // already on the sign-in screen
  showLogin(message, "error");
}

// After a 403 I cannot tell "wrong role" from "my session died" from "stale token" by the status alone.
// GET /api/auth/me tells me: 401 -> sign in again (handled by handleSessionExpired); 200 -> still signed in.
async function checkSessionAfter403() {
  try {
    await request("/api/auth/me");
  } catch (error) {
    // 401 was already handled inside request(); other errors do not change what I show.
  }
}

/* ---------- start-up, login, logout ---------- */

async function initAuth() {
  setStatus($("#boot-status"), "Checking your sign-in…", "info");
  $("#boot-status").hidden = false;
  try {
    const user = await request("/api/auth/me", { skipSessionHandling: true });
    enterApp(user);
  } catch (error) {
    if (error.status === 401) showLogin();
    else showLogin(error.message, "error"); // e.g. the server is not running
  }
}

async function submitLogin(event) {
  event.preventDefault();
  const form = $("#login-form");
  const submit = $("#login-submit");
  const username = form.elements.username.value.trim();
  const password = form.elements.password.value; // never trimmed, never logged, never stored
  clearFieldErrors(form);
  setStatus(loginStatus(), "", "");

  const errors = [];
  if (username === "") errors.push({ field: "username", message: "Enter your username" });
  if (password === "") errors.push({ field: "password", message: "Enter your password" });
  if (errors.length > 0) {
    showFieldErrors(form, errors);
    return;
  }

  setPending(form, submit, true, "Signing in…");
  try {
    clearCsrf(); // start from a fresh token for the login request
    const user = await request("/api/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({ username, password }), // Spring's login filter reads form fields
      skipSessionHandling: true,
    });
    clearCsrf(); // login rotates the token: the next write must fetch the new one
    enterApp(user);
  } catch (error) {
    clearCsrf();
    if (error.status === 401) setStatus(loginStatus(), "Invalid username or password.", "error");
    else if (error.status === 403) setStatus(loginStatus(), "The security token expired. Please press Sign in again.", "error");
    else setStatus(loginStatus(), error.message, "error");
  } finally {
    $("#login-password").value = ""; // do not leave the password sitting in the field
    setPending(form, submit, false);
  }
}

async function logout() {
  const button = $("#logout-btn");
  button.disabled = true;
  try {
    try {
      await request("/api/auth/logout", { method: "POST", skipSessionHandling: true });
    } catch (error) {
      if (error.status !== 403) throw error;
      clearCsrf(); // stale token: fetch a new one and try once more
      await request("/api/auth/logout", { method: "POST", skipSessionHandling: true });
    }
    showLogin("You have been signed out.", "success");
  } catch (error) {
    if (error.status === 401) showLogin("You have been signed out.", "success"); // the session was already gone
    else setStatus($("#pets-flash"), `Could not sign out: ${error.message}`, "error"); // still signed in: say so
  } finally {
    button.disabled = false;
  }
}

$("#login-form").addEventListener("submit", submitLogin);
$("#logout-btn").addEventListener("click", logout);
