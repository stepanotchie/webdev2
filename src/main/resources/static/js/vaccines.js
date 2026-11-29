"use strict";

const vaccineState = { page: 0 };
const vaccinateState = { saving: false };

/* ---------- vaccine list (read-only; the stock changes only through the workflow) ---------- */

function loadVaccines() {
  return loadList({
    path: `/api/vaccines?page=${vaccineState.page}&size=${PAGE_SIZE}`,
    body: $("#vaccines-body"),
    status: $("#vaccines-status"),
    pager: $("#vaccines-pager"),
    emptyMessage: "No vaccines yet.",
    makeCells: (v) => [cell(v.id), cell(v.name), cell(v.stockDoses === 0 ? "0 (out of stock)" : v.stockDoses)],
    goTo: (page) => { vaccineState.page = page; loadVaccines(); },
  });
}

/* ---------- the business workflow: record a vaccination ---------- */

const vaccinateForm = () => $("#vaccinate-form");

// Both lists come from the backend every time this tab opens, so the stock shown is the current stock.
async function loadVaccinateOptions() {
  const form = vaccinateForm();
  const petSelect = $("#vac-pet");
  const vaccineSelect = $("#vac-vaccine");
  const keepPet = petSelect.value;
  const keepVaccine = vaccineSelect.value;
  $("#vac-date").max = todayIso();
  try {
    const [pets, vaccines] = await Promise.all([
      getJson(`/api/pets?page=0&size=${OPTION_PAGE_SIZE}&sort=name&direction=asc`),
      getJson(`/api/vaccines?page=0&size=${OPTION_PAGE_SIZE}`),
    ]);
    fillSelect(petSelect, pets.content.length ? "Select a pet…" : "No pets yet", pets.content,
      (p) => `${p.name} (${p.species}, ID ${p.id})`, keepPet);
    // Keep the plain pet name on each option (display text only; the option VALUE stays the id).
    for (const p of pets.content) {
      const option = petSelect.querySelector(`option[value="${p.id}"]`);
      if (option) option.dataset.name = p.name;
    }
    fillSelect(vaccineSelect, vaccines.content.length ? "Select a vaccine…" : "No vaccines yet", vaccines.content,
      (v) => (v.stockDoses === 0 ? `${v.name} — out of stock` : `${v.name} — ${v.stockDoses} dose(s) in stock`), keepVaccine);
  } catch (error) {
    setStatus($("#vaccinate-form-status"), `Could not load pets and vaccines. ${error.message}`, "error");
  }
  return form;
}

function readVaccinateForm() {
  const form = vaccinateForm();
  const petValue = form.elements.petId.value;
  const vaccineValue = form.elements.vaccineId.value;
  const payload = {
    petId: petValue === "" ? null : Number(petValue),
    vaccineId: vaccineValue === "" ? null : Number(vaccineValue),
  };
  // Only petId, vaccineId and (optionally) the date are sent. The dose number and the stock are the server's job.
  if (form.elements.dateGiven.value) payload.dateGiven = form.elements.dateGiven.value;
  return payload;
}

function validateVaccination(p) {
  const errors = [];
  if (p.petId === null) errors.push({ field: "petId", message: "Please choose a pet" });
  if (p.vaccineId === null) errors.push({ field: "vaccineId", message: "Please choose a vaccine" });
  if (p.dateGiven && p.dateGiven > todayIso()) errors.push({ field: "dateGiven", message: "Date given cannot be in the future" });
  return errors;
}

async function submitVaccination(event) {
  event.preventDefault();
  if (vaccinateState.saving) return;

  const form = vaccinateForm();
  const statusNode = $("#vaccinate-form-status");
  const flash = $("#vaccinate-flash");
  const submit = $("#vaccinate-submit");
  clearFieldErrors(form);
  setStatus(statusNode, "", "");
  setStatus(flash, "", "");

  const payload = readVaccinateForm();
  const clientErrors = validateVaccination(payload);
  if (clientErrors.length > 0) {
    showFieldErrors(form, clientErrors);
    setStatus(statusNode, "Please fix the highlighted fields.", "error");
    return;
  }

  // The pet's name is read from the chosen option BEFORE the request, so the success message can use it.
  const petOption = form.elements.petId.selectedOptions[0];
  const petName = petOption && petOption.dataset.name ? petOption.dataset.name : `Pet #${payload.petId}`;

  vaccinateState.saving = true;
  setPending(form, submit, true, "Recording…");
  try {
    // ONE request. The server writes the record and uses up a dose in one transaction.
    const result = await sendJson("POST", "/api/vaccinations", payload);
    const r = result.record;
    setStatus(flash,
      `${petName} has been vaccinated with ${r.vaccineName} (dose ${r.doseNumber}, ${r.dateGiven}). ${result.remainingStock} dose(s) left in stock.`,
      "success");
    form.elements.vaccineId.value = "";
    form.elements.dateGiven.value = "";
    await loadVaccinateOptions(); // refresh the stock numbers shown in the list
  } catch (error) {
    showFormError(form, statusNode, error);
    // A 409 (out of stock) or 404 usually means my lists are stale, so I refresh them. The input stays.
    if (error.status === 409 || error.status === 404) await loadVaccinateOptions();
  } finally {
    vaccinateState.saving = false;
    setPending(form, submit, false);
  }
}

$("#vaccinate-form").addEventListener("submit", submitVaccination);
