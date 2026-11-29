"use strict";

const PAGE_SIZE = 5;          // rows per page in the tables
const OPTION_PAGE_SIZE = 100; // the API's maximum page size; used to fill <select> lists
const $ = (selector) => document.querySelector(selector);

/* ---------- small DOM helpers (all user/API text goes through textContent, never innerHTML) ---------- */

function cell(text, tag = "td") {
  const node = document.createElement(tag);
  node.textContent = text ?? "—";
  return node;
}

function setStatus(node, message, kind = "") {
  node.textContent = message;
  node.dataset.kind = kind;
  node.hidden = !message;
  // Make sure a result message is on screen, so I never have to scroll to find out what happened.
  if (message && (kind === "success" || kind === "error") && typeof node.scrollIntoView === "function") {
    node.scrollIntoView({ block: "nearest", behavior: "smooth" });
  }
}

function fillRows(tbody, rows, makeCells) {
  tbody.replaceChildren();
  for (const row of rows) {
    const tr = document.createElement("tr");
    tr.append(...makeCells(row));
    tbody.append(tr);
  }
}

function makeButton(text, { className = "secondary", label, onClick }) {
  const button = document.createElement("button");
  button.type = "button"; // never a submit button, so a row action can't submit a form by accident
  button.className = className;
  button.textContent = text;
  if (label) button.setAttribute("aria-label", label);
  button.addEventListener("click", () => onClick(button));
  return button;
}

function actionsCell(...buttons) {
  const td = document.createElement("td");
  td.className = "actions";
  td.append(...buttons);
  return td;
}

function renderPager(container, page, goTo) {
  container.replaceChildren();
  const meta = pageMeta(page);
  if (meta.totalPages <= 1) return;

  const prev = makeButton("Previous", { onClick: () => goTo(meta.number - 1) });
  prev.disabled = meta.first;

  const label = document.createElement("span");
  label.textContent = `Page ${meta.number + 1} of ${meta.totalPages} (${meta.totalElements} total)`;

  const next = makeButton("Next", { onClick: () => goTo(meta.number + 1) });
  next.disabled = meta.last;

  container.append(prev, label, next);
}

/*
 * Shared loader for the list views: loading -> empty / error / rows.
 * Week 14: if I delete the last row of the last page, the requested page no longer exists and the API
 * answers 200 with an empty `content`. Instead of showing a confusing blank table I jump to the last valid page.
 */
async function loadList({ path, body, status, pager, emptyMessage, makeCells, goTo }) {
  body.replaceChildren();
  pager.replaceChildren();
  setStatus(status, "Loading…", "info");
  try {
    const page = await getJson(path);
    const rows = page.content;
    if (!Array.isArray(rows)) throw new Error("Unexpected list response");

    const meta = pageMeta(page);
    if (rows.length === 0 && meta.number > 0) {
      goTo(Math.max(meta.totalPages - 1, 0));
      return;
    }

    fillRows(body, rows, makeCells);
    setStatus(status, rows.length ? "" : emptyMessage, rows.length ? "" : "empty");
    renderPager(pager, page, goTo);
  } catch (error) {
    setStatus(status, error.message, "error");
  }
}

/* ---------- form helpers ---------- */

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+$/; // same leniency as the server: one "@" with text on both sides

function clearFieldErrors(form) {
  form.querySelectorAll("[data-error-for]").forEach((node) => {
    node.textContent = "";
    node.hidden = true;
  });
  for (const control of form.elements) {
    control.removeAttribute("aria-invalid");
  }
}

/*
 * errors = [{ field, message }]. Shows each message under its own input.
 * Returns the messages of fields that have no input in this form, so the caller can show them at form level.
 */
function showFieldErrors(form, errors) {
  const unmatched = [];
  let firstInvalid = null;
  for (const { field, message } of errors) {
    const holder = /^\w+$/.test(field) ? form.querySelector(`[data-error-for="${field}"]`) : null;
    const control = /^\w+$/.test(field) ? form.elements[field] : null;
    if (!holder || !control) {
      unmatched.push(message);
      continue;
    }
    holder.textContent = message;
    holder.hidden = false;
    control.setAttribute("aria-invalid", "true");
    if (!firstInvalid) firstInvalid = control;
  }
  if (firstInvalid) firstInvalid.focus();
  return unmatched;
}

/*
 * Pending state: while a request is running the submit button is disabled, so a double click or an
 * impatient Enter key cannot send the same POST twice. The caller restores it in `finally`.
 */
function setPending(form, submitButton, pending, pendingLabel = "Saving…") {
  if (pending) {
    submitButton.dataset.label = submitButton.textContent;
    submitButton.textContent = pendingLabel;
  } else if (submitButton.dataset.label) {
    submitButton.textContent = submitButton.dataset.label;
  }
  submitButton.disabled = pending;
  form.setAttribute("aria-busy", String(pending));
}

/*
 * One place that turns an ApiError into what the user sees:
 *   400 + errors[]  -> a message under each field (the user's input stays in the form)
 *   404 / 409 / 5xx -> a message above the buttons (the user's input stays in the form)
 *   status 0        -> the server could not be reached; the input stays so the user can try again
 */
function showFormError(form, statusNode, error) {
  const fieldErrors = error.details && Array.isArray(error.details.errors) ? error.details.errors : [];
  if (error.status === 400 && fieldErrors.length > 0) {
    const unmatched = showFieldErrors(form, fieldErrors);
    const text = unmatched.length ? `Please fix the highlighted fields. ${unmatched.join(" ")}` : "Please fix the highlighted fields.";
    setStatus(statusNode, text, "error");
    return;
  }
  let message = error.message || "Something went wrong.";
  if (error.status === 0) {
    message += " Your input is still here. If you were saving, check the list before you try again.";
  } else if (error.status === 404) {
    message += " It may have been deleted. You can cancel and refresh the list.";
  }
  setStatus(statusNode, message, "error");
}

/* ---------- confirmation dialog for destructive actions ---------- */

function confirmDialog({ title, message, confirmLabel = "Delete" }) {
  const dialog = $("#confirm-dialog");
  if (typeof dialog.showModal !== "function") {
    return Promise.resolve(window.confirm(`${title}\n\n${message}`)); // very old browsers
  }
  $("#confirm-title").textContent = title;
  $("#confirm-message").textContent = message; // record name comes from the API -> textContent only
  $("#confirm-ok").textContent = confirmLabel;
  dialog.returnValue = "cancel"; // Esc or Cancel both count as "no"
  return new Promise((resolve) => {
    const onClose = () => {
      dialog.removeEventListener("close", onClose);
      resolve(dialog.returnValue === "confirm");
    };
    dialog.addEventListener("close", onClose);
    dialog.showModal();
    $("#confirm-cancel").focus(); // the safe choice has focus, so Enter does not delete
  });
}

/* ---------- misc ---------- */

function todayIso() {
  const now = new Date();
  const month = String(now.getMonth() + 1).padStart(2, "0");
  const day = String(now.getDate()).padStart(2, "0");
  return `${now.getFullYear()}-${month}-${day}`;
}

// Fill a <select> from API data. The option VALUE is the record id; the visible text is only for display.
function fillSelect(select, placeholder, items, labelOf, selectedId) {
  select.replaceChildren();
  const first = document.createElement("option");
  first.value = "";
  first.textContent = placeholder;
  select.append(first);
  for (const item of items) {
    const option = document.createElement("option");
    option.value = String(item.id);
    option.textContent = labelOf(item);
    select.append(option);
  }
  select.value = selectedId != null && items.some((i) => String(i.id) === String(selectedId)) ? String(selectedId) : "";
}
