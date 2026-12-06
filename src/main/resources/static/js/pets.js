"use strict";

const petState = { page: 0, species: "", sort: "id", direction: "asc", editingId: null, saving: false };

/* ---------- list ---------- */

function loadPets() {
  const s = petState;
  const params = new URLSearchParams({ page: s.page, size: PAGE_SIZE, sort: s.sort, direction: s.direction });
  if (s.species) params.set("species", s.species);

  return loadList({
    path: `/api/pets?${params}`,
    body: $("#pets-body"),
    status: $("#pets-status"),
    pager: $("#pets-pager"),
    emptyMessage: s.species ? `No pets found for species "${s.species}".` : "No pets yet.",
    makeCells: (pet) => [
      cell(pet.id), cell(pet.name), cell(pet.species), cell(pet.microChipNumber), cell(pet.ownerId),
      actionsCell(
        makeButton("Details", { label: `Show details for ${pet.name}`, onClick: () => showPet(pet.id) }),
        // Week 15: Edit/Delete are shown only to a MANAGER. The server enforces this too (403 for a READER).
        ...(auth.isManager() ? [
          makeButton("Edit", { label: `Edit ${pet.name}`, onClick: () => startEditPet(pet.id) }),
          makeButton("Delete", { className: "secondary danger-outline", label: `Delete ${pet.name}`, onClick: (btn) => deletePet(pet, btn) }),
        ] : []),
      ),
    ],
    goTo: (page) => { petState.page = page; loadPets(); },
  });
}

/* ---------- details popup (read-only) ---------- */

async function showPet(rawId) {
  const status = $("#detail-status");
  const id = String(rawId).trim();
  if (!/^[1-9][0-9]*$/.test(id)) {
    setStatus(status, "Enter a whole number greater than 0.", "error");
    return;
  }

  setStatus(status, "Loading pet…", "info");
  try {
    const pet = await getJson(`/api/pets/${id}`);
    // Related data: the owner record and this pet's vaccination history.
    const [owner, history] = await Promise.all([
      getJson(`/api/owners/${pet.ownerId}`),
      getJson(`/api/pets/${pet.id}/vaccinations`),
    ]);

    const fields = [
      ["ID", pet.id],
      ["Name", pet.name],
      ["Species", pet.species],
      ["Microchip", pet.microChipNumber],
      ["Contact email", pet.contactEmail],
      ["Owner", `${owner.username} (ID ${owner.id})`],
      ["Owner email", owner.email],
    ];
    const dl = $("#detail-fields");
    dl.replaceChildren();
    for (const [label, value] of fields) {
      const wrap = document.createElement("div");
      const dt = document.createElement("dt");
      dt.textContent = label;
      const dd = document.createElement("dd");
      dd.textContent = value ?? "—";
      wrap.append(dt, dd);
      dl.append(wrap);
    }

    const table = $("#history-table");
    const historyStatus = $("#history-status");
    fillRows($("#history-body"), history, (r) => [cell(r.vaccineName), cell(r.doseNumber), cell(r.dateGiven)]);
    table.hidden = history.length === 0;
    setStatus(historyStatus, history.length ? "" : "No vaccinations recorded for this pet.", history.length ? "" : "empty");

    setStatus(status, "", "");
    const dialog = $("#detail-dialog");
    if (!dialog.open) {
      if (typeof dialog.showModal === "function") dialog.showModal();
      else dialog.setAttribute("open", "");
    }
  } catch (error) {
    const message = error.status === 404 ? `Pet #${id} was not found.` : error.message;
    setStatus(status, message, "error");
  }
}

/* ---------- create / edit form ---------- */

const petForm = () => $("#pet-form");

async function fillOwnerOptions(selectedId) {
  const select = $("#pet-owner");
  select.disabled = true;
  try {
    // Options come from the CURRENT backend data, never from a hard-coded list.
    const page = await getJson(`/api/owners?page=0&size=${OPTION_PAGE_SIZE}`);
    if (page.content.length === 0) {
      fillSelect(select, "No owners yet — add an owner first", [], () => "", null);
    } else {
      fillSelect(select, "Select an owner…", page.content, (o) => `${o.username} (ID ${o.id})`, selectedId);
    }
  } finally {
    select.disabled = false;
  }
}

function resetPetForm() {
  petForm().reset();
  clearFieldErrors(petForm());
  setStatus($("#pet-form-status"), "", "");
}

function closePetForm() {
  petState.editingId = null;
  resetPetForm();
  $("#pet-form-section").hidden = true;
}

async function openPetForm(pet) {
  resetPetForm();
  petState.editingId = pet ? pet.id : null; // the record id is kept in state, separate from anything displayed
  $("#pet-form-title").textContent = pet ? `Edit pet #${pet.id}` : "Add pet";
  $("#pet-submit").textContent = pet ? "Save changes" : "Save pet";
  $("#pet-name").value = pet ? pet.name : "";
  $("#pet-species").value = pet ? pet.species ?? "" : "";
  $("#pet-microchip").value = pet ? pet.microChipNumber ?? "" : "";
  $("#pet-email").value = pet ? pet.contactEmail ?? "" : "";
  $("#pet-form-section").hidden = false;
  $("#pet-name").focus();
  try {
    await fillOwnerOptions(pet ? pet.ownerId : null);
  } catch (error) {
    setStatus($("#pet-form-status"), `Could not load the owner list. ${error.message}`, "error");
  }
}

async function startEditPet(id) {
  const flash = $("#pets-flash");
  setStatus(flash, "", "");
  try {
    // Load the CURRENT values from the server, not from the (possibly stale) table row.
    const pet = await getJson(`/api/pets/${id}`);
    await openPetForm(pet);
  } catch (error) {
    if (error.status === 404) {
      setStatus(flash, `Pet #${id} no longer exists. The list was refreshed.`, "error");
      loadPets();
    } else {
      setStatus(flash, error.message, "error");
    }
  }
}

function readPetForm() {
  const form = petForm();
  const email = form.elements.contactEmail.value.trim();
  const ownerValue = form.elements.ownerId.value;
  // Exactly the fields of CreatePetRequest / UpdatePetRequest. No id, no generated or internal fields.
  return {
    name: form.elements.name.value.trim(),
    species: form.elements.species.value.trim(),
    microChipNumber: form.elements.microChipNumber.value.trim(),
    ownerId: ownerValue === "" ? null : Number(ownerValue),
    contactEmail: email === "" ? null : email, // "" would break the database CHECK, so an empty box means null
  };
}

function validatePet(p) {
  const errors = [];
  if (p.name.length < 2 || p.name.length > 100) errors.push({ field: "name", message: "Name must be between 2 and 100 characters" });
  if (p.species.length < 1) errors.push({ field: "species", message: "Species is required" });
  else if (p.species.length > 50) errors.push({ field: "species", message: "Species must not exceed 50 characters" });
  if (p.microChipNumber.length < 1) errors.push({ field: "microChipNumber", message: "Microchip number is required" });
  else if (p.microChipNumber.length > 50) errors.push({ field: "microChipNumber", message: "Microchip number must not exceed 50 characters" });
  if (p.ownerId === null) errors.push({ field: "ownerId", message: "Please choose an owner" });
  if (p.contactEmail !== null && !EMAIL_PATTERN.test(p.contactEmail)) errors.push({ field: "contactEmail", message: "Invalid email format" });
  return errors;
}

async function submitPetForm(event) {
  event.preventDefault();
  if (petState.saving) return; // second line of defence against duplicate submits

  const form = petForm();
  const statusNode = $("#pet-form-status");
  const submit = $("#pet-submit");
  clearFieldErrors(form);
  setStatus(statusNode, "", "");

  const payload = readPetForm();
  const clientErrors = validatePet(payload);
  if (clientErrors.length > 0) {
    // Browser/client checks are only a convenience; the server's Bean Validation and MySQL constraints stay authoritative.
    showFieldErrors(form, clientErrors);
    setStatus(statusNode, "Please fix the highlighted fields.", "error");
    return;
  }

  const editingId = petState.editingId;
  petState.saving = true;
  setPending(form, submit, true);
  try {
    // PUT = replace with the COMPLETE updatable representation; POST = create (no id in the payload).
    const saved = editingId === null
      ? await sendJson("POST", "/api/pets", payload)
      : await sendJson("PUT", `/api/pets/${editingId}`, payload);

    // Only now, after a successful response, do I report success and close the form.
    closePetForm();
    setStatus($("#pets-flash"),
      editingId === null ? `${saved.name} has been added.` : `${saved.name} has been updated.`,
      "success");
    await loadPets(); // reload from the server; same page, sort and filter
  } catch (error) {
    showFormError(form, statusNode, error); // the form stays open and keeps what the user typed
  } finally {
    petState.saving = false;
    setPending(form, submit, false);
  }
}

/* ---------- delete ---------- */

async function deletePet(pet, button) {
  const flash = $("#pets-flash");
  setStatus(flash, "", "");
  const confirmed = await confirmDialog({
    title: "Delete this pet?",
    message: `Pet "${pet.name}" (ID ${pet.id}, microchip ${pet.microChipNumber}) will be permanently deleted. This cannot be undone.`,
    confirmLabel: "Delete pet",
  });
  if (!confirmed) return;

  button.disabled = true; // no second DELETE while the first one is running
  try {
    await deleteResource(`/api/pets/${pet.id}`); // 204: there is no body to parse
    if (petState.editingId === pet.id) closePetForm();
    setStatus(flash, `${pet.name} has been deleted.`, "success");
  } catch (error) {
    if (error.status === 404) {
      setStatus(flash, `Pet #${pet.id} was already deleted. The list was refreshed.`, "error");
    } else if (error.status === 409) {
      setStatus(flash, error.message, "error"); // policy: a pet with vaccination history is kept
    } else {
      setStatus(flash, error.message, "error");
    }
  } finally {
    button.disabled = false;
    await loadPets(); // always re-read the truth from the server (also moves to a valid page)
  }
}

/* ---------- wiring ---------- */

$("#pet-add").addEventListener("click", () => openPetForm(null));
$("#pet-cancel").addEventListener("click", closePetForm); // type="button": cancelling never submits
$("#pet-form").addEventListener("submit", submitPetForm);
$("#detail-close").addEventListener("click", () => $("#detail-dialog").close());
