"use strict";

const ownerState = { page: 0, editingId: null, saving: false };

/* ---------- list ---------- */

function loadOwners() {
  return loadList({
    path: `/api/owners?page=${ownerState.page}&size=${PAGE_SIZE}`,
    body: $("#owners-body"),
    status: $("#owners-status"),
    pager: $("#owners-pager"),
    emptyMessage: "No owners yet.",
    makeCells: (o) => [
      cell(o.id), cell(o.username), cell(o.email), cell(o.createdAt),
      // Week 15: row actions are shown only to a MANAGER. The server enforces this too (403 for a READER).
      actionsCell(
        ...(auth.isManager() ? [
          makeButton("Edit", { label: `Edit ${o.username}`, onClick: () => startEditOwner(o.id) }),
          makeButton("Delete", { className: "secondary danger-outline", label: `Delete ${o.username}`, onClick: (btn) => deleteOwner(o, btn) }),
        ] : []),
      ),
    ],
    goTo: (page) => { ownerState.page = page; loadOwners(); },
  });
}

/* ---------- create / edit form ---------- */

const ownerForm = () => $("#owner-form");

function resetOwnerForm() {
  ownerForm().reset();
  clearFieldErrors(ownerForm());
  setStatus($("#owner-form-status"), "", "");
}

function closeOwnerForm() {
  ownerState.editingId = null;
  resetOwnerForm();
  $("#owner-form-section").hidden = true;
}

function openOwnerForm(owner) {
  resetOwnerForm();
  ownerState.editingId = owner ? owner.id : null;
  $("#owner-form-title").textContent = owner ? `Edit owner #${owner.id}` : "Add owner";
  $("#owner-submit").textContent = owner ? "Save changes" : "Save owner";
  $("#owner-username").value = owner ? owner.username : "";
  $("#owner-email").value = owner ? owner.email : "";
  $("#owner-form-section").hidden = false;
  $("#owner-username").focus();
}

async function startEditOwner(id) {
  const flash = $("#owners-flash");
  setStatus(flash, "", "");
  try {
    const owner = await getJson(`/api/owners/${id}`); // current values from the server
    openOwnerForm(owner);
  } catch (error) {
    if (error.status === 404) {
      setStatus(flash, `Owner #${id} no longer exists. The list was refreshed.`, "error");
      loadOwners();
    } else {
      setStatus(flash, error.message, "error");
    }
  }
}

function readOwnerForm() {
  const form = ownerForm();
  return {
    username: form.elements.username.value.trim(),
    email: form.elements.email.value.trim(),
  };
}

function validateOwner(o) {
  const errors = [];
  if (o.username.length < 3 || o.username.length > 50) errors.push({ field: "username", message: "Username must be between 3 and 50 characters" });
  if (o.email.length === 0) errors.push({ field: "email", message: "Email is required" });
  else if (o.email.length > 100) errors.push({ field: "email", message: "Email must not exceed 100 characters" });
  else if (!EMAIL_PATTERN.test(o.email)) errors.push({ field: "email", message: "Invalid email format" });
  return errors;
}

async function submitOwnerForm(event) {
  event.preventDefault();
  if (ownerState.saving) return;

  const form = ownerForm();
  const statusNode = $("#owner-form-status");
  const submit = $("#owner-submit");
  clearFieldErrors(form);
  setStatus(statusNode, "", "");

  const payload = readOwnerForm();
  const clientErrors = validateOwner(payload);
  if (clientErrors.length > 0) {
    showFieldErrors(form, clientErrors);
    setStatus(statusNode, "Please fix the highlighted fields.", "error");
    return;
  }

  const editingId = ownerState.editingId;
  ownerState.saving = true;
  setPending(form, submit, true);
  try {
    const saved = editingId === null
      ? await sendJson("POST", "/api/owners", payload)
      : await sendJson("PUT", `/api/owners/${editingId}`, payload);

    closeOwnerForm();
    setStatus($("#owners-flash"),
      editingId === null ? `${saved.username} has been added.` : `${saved.username} has been updated.`,
      "success");
    await loadOwners();
  } catch (error) {
    showFormError(form, statusNode, error);
  } finally {
    ownerState.saving = false;
    setPending(form, submit, false);
  }
}

/* ---------- delete ---------- */

async function deleteOwner(owner, button) {
  const flash = $("#owners-flash");
  setStatus(flash, "", "");
  const confirmed = await confirmDialog({
    title: "Delete this owner?",
    message: `Owner "${owner.username}" (ID ${owner.id}, ${owner.email}) will be permanently deleted. This cannot be undone.`,
    confirmLabel: "Delete owner",
  });
  if (!confirmed) return;

  button.disabled = true;
  try {
    await deleteResource(`/api/owners/${owner.id}`); // 204
    if (ownerState.editingId === owner.id) closeOwnerForm();
    setStatus(flash, `${owner.username} has been deleted.`, "success");
  } catch (error) {
    if (error.status === 404) {
      setStatus(flash, `Owner #${owner.id} was already deleted. The list was refreshed.`, "error");
    } else {
      // 409: the owner still has pets (policy: no cascade delete). The server's message says how many.
      setStatus(flash, error.message, "error");
    }
  } finally {
    button.disabled = false;
    await loadOwners();
  }
}

/* ---------- wiring ---------- */

$("#owner-add").addEventListener("click", () => openOwnerForm(null));
$("#owner-cancel").addEventListener("click", closeOwnerForm);
$("#owner-form").addEventListener("submit", submitOwnerForm);
