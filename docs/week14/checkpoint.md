# Week 14 (F2) – Checkpoint

**Student:** Stephanie Mhay D. De Leon (2510576)
**Course:** WEBDEV2
**Branch:** `week14` (I created it with `git switch week13`, then `git switch -c week14`)
**Repository:** https://github.com/stepanotchie/webdev2/tree/week14
**My app is at:** the repository root

**In one sentence:** my Pet Clinic page now creates, edits and deletes **pets** and **owners** in MySQL, and it records a **vaccination** through one transactional endpoint that lowers the vaccine stock and adds the record together, or not at all.

---

## 1. Versions I used

| Item | Version |
|---|---|
| JDK | 17 (set in my `pom.xml`) |
| Spring Boot | 4.1.2 |
| MySQL | 26.7  |
| Browser | Chrome (Incognito, DevTools open) |
| Database for week 14 | `webdev2_clinic_w14` (the setup steps below use `webdev2_clinic`; any empty database name works) |

---

## 2. How I run it

```bash
git clone https://github.com/stepanotchie/webdev2.git
cd webdev2
git switch week14

# 1. private settings (never committed): set DB_URL, DB_USERNAME and DB_PASSWORD
cp .env.example .env          # PowerShell: Copy-Item .env.example .env

# 2. database: the same three scripts as week 13 (week 14 needs NO schema change)
mysql -u <user> -p -e "CREATE DATABASE webdev2_clinic CHARACTER SET utf8mb4"
mysql -u <user> -p webdev2_clinic < db/schema.sql
mysql -u <user> -p webdev2_clinic < db/seed.sql
mysql -u <user> -p webdev2_clinic < db/views.sql

# 3. start the app, then open http://localhost:8080/
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run

# 4. MySQL evidence queries (run before AND after each workflow test)
mysql -u <user> -p webdev2_clinic < db/week14_evidence.sql
```

**Only for the rollback test:** I add `FAIL_AFTER_WRITE=true` to my `.env`, restart the app, run case W3, then **remove the line and restart again**. The app only reads `.env` when it starts, so I have to restart both times. Normally this switch stays off.

---

## 3. My requirements and where the proof is

| ID | What it should do | Where it lives | Cases |
|---|---|---|---|
| R1 | Pet create, edit and delete are saved in MySQL | `pets.js`, `PetController`, `PetService` | C1, C2, C3 |
| R2 | Owner create, edit and delete are saved in MySQL | `owners.js`, `OwnerController`, `OwnerService` | C4, C5, C6 |
| R3 | The owner dropdown comes from the API, and the form sends the owner **id** | `fillOwnerOptions`, `readPetForm` | C1, C2 |
| R4 | A failed form keeps my input. Double submits and accidental deletes are controlled | `setPending`, `petState.saving`, `confirmDialog` | C7a, C9, C11, C12 |
| R5 | `204`, `400`, `404`, `409` and a dead server are handled safely | `request()` in `api.js`, `showFormError` | C3, C7a–C12 |
| R6 | One all-or-nothing workflow: stock − 1 and a new record, or nothing | `VaccinationService.vaccinate`, `vaccines.js` | W1–W4 |
| R7 | The delete policy is written down and enforced | `lecture.md` §6, `PetService.delete`, `OwnerService.delete` | C10, C11 |
| R8 | My earlier features still work | week 13 list, sort, pager | C13 |

---

## 4. My executed cases

I used DevTools → Network for the method and status code, and the MySQL command line for the rows. "Postman" means the result comes from my Postman runs (`pet_api_run_01.png` and `pet_api_run_02.png`), where every item listed passed.

### Resource CRUD, validation, missing record, conflict, network

| # | What I did | What I expected | What I saw | Evidence |
|---|---|---|---|---|
| C1 | **Create pet.** Pets → Add pet: `Jumbo`, `Cat`, `MC-2005`, owner 3, email left empty | `POST /api/pets` → `201`, success message, new row | **201 Created**, `Location: /api/pets/13`. Message "Jumbo has been added." MySQL row `13 / 3 / Jumbo / Cat / MC-2005 / NULL` | `01_create_pet.png` |
| C2 | **Update pet.** Edit pet 13, change the name to `Orange`, Save | `PUT /api/pets/13` → `200`, MySQL shows the new name | **200 OK**. Message "Orange has been updated." MySQL shows `Orange` | `02_update_pet.png` |
| C3 | **Delete pet.** Delete `Orange`, confirm | `DELETE` → `204`, no JSON error, row gone in MySQL | **204 No Content**. Message "Orange has been deleted." `SELECT … MC-2005` → **Empty set** | `03_delete_pet.png` |
| C4 | **Create owner.** Owners → Add owner (`stephanie.deleon`) | `POST /api/owners` → `201` | **201 Created**, `Location: /api/owners/4`. The new row is in the table and in `app_user` | `04_add_owner.png` |
| C5 | **Update owner.** Edit owner 4, change the email, Save | `PUT /api/owners/4` → `200` | **200 OK**. MySQL shows the new email | `05_edit_owner.png` |
| C6 | **Delete owner without pets.** Delete owner 4 | `DELETE` → `204`, row gone | **204 No Content**. `SELECT` → **Empty set**. The table is back to 3 owners | `06_delete_owner.png` |
| C7a | **Invalid input (browser).** Add pet with name `X`, species `Rabbit`, no microchip, no owner | A message under each bad field and **no request** sent | Red messages under Name, Microchip and Owner, plus "Please fix the highlighted fields." No new `POST` in the Network list | `07_invalid_fields.png` |
| C7b | **Invalid input (API).** Postman items 7, 8, 16 | `400` with `errors[]` | All passed | `pet_api_run_01.png` |
| C8 | **Missing record in the browser.** Open Edit on pet 16, delete pet 16 from the terminal (`curl.exe`, `204`), then press Save | `PUT` → `404`, a clear message, my input kept | The form showed "Pet not found with id: 16 It may have been deleted. You can cancel and refresh the list." The values `Temp / Dog / MC-TMP-1` stayed in the form | `08_missing_404.png` |
| C8b | **Missing record (API).** Postman items 10, 19, 22, 27 | `404` | All passed | `pet_api_run_01.png`, `pet_api_run_02.png` |
| C9 | **Duplicate microchip in the browser.** Add a pet with microchip `MC-1001` | `409`, form stays open with my input | **409 Conflict**. Message "A pet with microchip number MC-1001 already exists". The form still had `Rex / Cat / MC-1001`, and the Save button was usable again. (Postman items 6 and 17 also passed) | `09_duplicate_409.png` |
| C10 | **Delete an owner who has pets.** Delete `maria.santos`, confirm | `409`, owner still in MySQL | Message "Owner 'maria.santos' (ID 1) still has 3 pet(s) and cannot be deleted. Move or delete those pets first." `SELECT * FROM app_user WHERE id=1` still returns her row. (Postman item 20 also passed) | `10_owner_has_pets_409.png` |
| C11 | **Delete a pet that has records.** Delete Buddy (ID 1), confirm | A popup naming the pet, then `409`, records still in MySQL | The popup said "Pet "Buddy" (ID 1, microchip MC-1001) will be permanently deleted." After I confirmed: "Pet 'Buddy' (ID 1) has 3 vaccination record(s) and cannot be deleted. Vaccination history is kept as medical history." `SELECT COUNT(*) … WHERE pet_id=1` → **3**. (Postman item 23 also passed) | `11_confirm_popup.png`, `11_pet_has_records_409.png` |
| C12 | **Network recovery.** Fill the pet form (`Rexy / Dog / MC-3001`), stop the backend, press Save, start the backend, press Save again | Safe message, input kept, then `201` after the restart | With the backend stopped: "Can't connect to the server. Please make sure it is running, then try again. Your input is still here." After the restart, the same Save gave **201 Created**, `Location: /api/pets/20`, and "Rexy has been added." | `12_network_down.png`, `12_network_recovered.png` |
| C13 | **Delete the last row of the last page.** With 11 pets (5 per page), delete the only pet on page 3 | The list moves to a page that exists, with no blank table | **204 No Content** for `DELETE /api/pets/19`. Message "test3 has been deleted." The list shows **Page 2 of 2 (10 total)** with 5 rows, sorted by ID ascending. The Network list shows the request for page index 2, then page index 1 | `13_last_page_delete.png` |

### Business workflow (record a vaccination)

| # | What I did | What I expected | What I saw | Evidence |
|---|---|---|---|---|
| W1 | **Success.** Vaccinate Milo (ID 5) with FVRCP in the Vaccinate tab | **One** `POST /api/vaccinations` → `201`. Stock goes down by 1 | **201 Created**. Message "Milo has been vaccinated with FVRCP (dose 1, 2026-11-29). 11 dose(s) left in stock." MySQL `SELECT id, name, stock_doses FROM vaccine`: FVRCP **12 → 11**, the other vaccines unchanged. (Postman items 24 and 29 also passed) | `vaccine_stock_before.png`, `vaccine_used.png`, `vaccine_stock_after.png` |
| W2 | **No stock.** Vaccinate Coco (ID 3) with Bordetella (0 doses) | `409`, nothing written | **409 Conflict**. Message "Vaccine 'Bordetella' is out of stock. No vaccination was recorded." The form stayed on screen. Bordetella is 0 in my stock screenshots. (Postman item 26 also passed) | `vaccine_out_of_stock.png` |
| W3 | **Rollback after both writes.** I started the app with `FAIL_AFTER_WRITE=true`. I ran the two MySQL queries (DHPP stock and record count), vaccinated Max (ID 4) with DHPP, then ran the queries again | `500` with a safe message (no stack trace). **Stock and record count unchanged** | **Before:** DHPP stock **16**, **11** records, highest id **11**. The API answered **500 Internal Server Error** and the page showed only "An unexpected error occurred". **After:** DHPP stock **16**, **11** records, highest id **11** (`SELECT NOW()` = 14:44:38). Nothing changed, so both writes were rolled back | `w3_before.png`, `w3_500.png`, `w3_after.png` |
| W4 | **The server owns the dose number.** Postman item 25 (vaccinate the same pet and vaccine again) | The server picks the next dose number, stock goes down by 1 again | Passed. The browser never sent a dose number | `pet_api_run_02.png` |

**Why item 30 in Postman is red:** it only passes when the app runs with `FAIL_AFTER_WRITE=true`. I ran that Postman run with the switch off, so the request succeeded instead of failing. I did the rollback proof in the browser and MySQL (W3).

**Where I stand:** I have 19 executed cases across both resources and the workflow. Create, update and delete work for pets and owners and are saved in MySQL. The invalid input, missing record, conflict, network recovery, success and rollback cases all gave the codes and messages I expected.

---

## 5. Collection and contract

- **API contract:** [API.md](../../API.md), sections 7–10 and the "409 in week 14" table.
- **Postman:** [docs/api/pet-clinic.postman_collection.json](../api/pet-clinic.postman_collection.json). Items 15–30 are new this week (owners, delete policies, the workflow, validation).
  - Item 30 only passes when the app runs with `FAIL_AFTER_WRITE=true`.
  - Items 24 and 25 only pass on a **fresh seed** (they expect pet 3 to get dose number 1 and 2 for Rabies). If I run them twice on the same data, the dose numbers are higher and the test fails.
- **INFOMAN1:** my database scripts are copies of my INFOMAN1 work (https://github.com/stepanotchie/infoman1/tree/main/week13). The vaccination workflow itself is written in this project's `VaccinationService`.

---

## 6. My known problems and limits

- I still connect to MySQL as `root` and there is no login. I will fix both in week 15.
- `FAIL_AFTER_WRITE` is a test switch. It must stay off. I will limit it to a test profile in week 16.
- My page never calls PATCH. I test PATCH in Postman only.
- I have no automated tests yet (week 16).
- I cannot cancel a vaccination, so a wrongly recorded dose has to be fixed in MySQL by hand.
- Postman items 24 and 25 are not repeatable on the same data (see section 5).
- I explained the row lock on the vaccine by reasoning. I did not test it with two clients at the same time.


---

## 7. What I changed since week 13

- **Backend:** owner `POST/PUT/DELETE`, `POST /api/vaccinations`, `ConflictException`, a `409` safety net for database errors, delete policies for pets and owners, `SELECT ... FOR UPDATE` on the vaccine row, and the `app.workflow.fail-after-write` test switch.
- **Frontend:** a new `request()` helper (`204`, JSON, errors), create/edit forms for pets and owners, relationship dropdowns, field-level errors, a delete confirmation popup, the Vaccinate tab, and a pet-details popup (this fixes my week 13 layout problem).
- **Docs:** `API.md`, Postman items 15–30, `db/week14_evidence.sql`, and these week 14 notes.
- **Not changed:** `db/schema.sql`, `db/seed.sql`, `db/views.sql`, and all week 13 endpoints, except the new `409` when I delete a pet that has records.

---

## 8. My evidence

All screenshots are in [`evidence/`](evidence/). [evidence/README.md](evidence/README.md) says what each file shows.

---

## 9. My reflection

The part that taught me the most this week was the rollback test. The page said "An unexpected error occurred", but that only tells me what the browser saw. When I compared the MySQL numbers before and after the `500` (DHPP stock 16 and 11 records both times), it became clear to me that the page and the database are two different things. The page can say "failed" while the database quietly kept half the work, and only the database can show whether it did.

The second thing I learned is how many places have to agree on small details. An empty email box was a tiny problem, but the browser, the server rules and the MySQL `CHECK` each had their own idea of what "no email" means. Sending `null` for an empty box fixed it, and the `409` safety net means a mistake like that now shows a clear message and not a stack trace.

If I had more time, I would test the row lock with two browsers vaccinating at the same moment, and I would add automated tests so I do not have to repeat these cases by hand.
