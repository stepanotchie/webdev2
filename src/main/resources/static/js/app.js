"use strict";

/* ---------- Tabs & wiring (each resource's own code lives in pets.js, owners.js, vaccines.js) ---------- */

const loaders = {
  pets: loadPets,
  owners: loadOwners,
  vaccines: loadVaccines,
  vaccinate: loadVaccinateOptions,
};

function selectTab(name) {
  for (const key of Object.keys(loaders)) {
    const active = key === name;
    $(`#tab-${key}`).setAttribute("aria-selected", String(active));
    $(`#panel-${key}`).hidden = !active;
  }
  loaders[name]();
}

document.querySelectorAll(".tab").forEach((tab) => {
  tab.addEventListener("click", () => selectTab(tab.id.replace("tab-", "")));
});

$("#pet-filter").addEventListener("submit", (event) => {
  event.preventDefault();
  petState.species = $("#filter-species").value.trim();
  petState.sort = $("#filter-sort").value;
  petState.direction = $("#filter-direction").value;
  petState.page = 0; // a new filter always starts from the first page
  loadPets();
});

$("#filter-clear").addEventListener("click", () => {
  $("#pet-filter").reset();
  petState.species = "";
  petState.sort = "id";
  petState.direction = "asc";
  petState.page = 0;
  loadPets();
});

$("#lookup-form").addEventListener("submit", (event) => {
  event.preventDefault();
  showPet($("#lookup-id").value);
});

$("#api-info").textContent = `API: ${API_BASE || "same origin (" + location.origin + ")"}`;
initAuth(); // week 15: nothing loads until I know who is signed in
