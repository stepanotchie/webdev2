# Week 14 (F2) – Lecture Notes: Full Browser CRUD and a Business Workflow

**Student:** Stephanie Mhay D. De Leon (2510576)
**Course:** WEBDEV2
**Repo:** https://github.com/stepanotchie/webdev2
**Branch:** `week14` (I created it from `week13` and kept everything from before)

Last week my page could only *read* data. This week I can **create, edit and delete** pets and owners from the browser, and I added one real business action: **recording a vaccination**. These notes explain how it works and why I made each choice, in my own words. My test results are in [checkpoint.md](checkpoint.md), and the screenshots are in [evidence/](evidence/).

---

## 1. What I added

| Area | Week 13 | Week 14 |
|---|---|---|
| Pets | List and details | **Create, edit, delete** with a form, an owner dropdown and error messages under each field |
| Owners | List only | **Create, edit, delete** (`POST`, `PUT`, `DELETE /api/owners`) |
| Vaccines | List with stock | Same list. The stock now changes **only** through the vaccination workflow |
| Workflow | none | **`POST /api/vaccinations`**: saves the vaccination and uses up one dose of stock, in one transaction |
| Request helper | `getJson` only | One `request()` function that handles JSON, an empty `204`, and error bodies |
| Pet details | A panel at the bottom of the page (a layout problem in week 13) | A popup, so I no longer have to scroll |
| Errors | `404` and `409` for duplicates | I added `ConflictException` and a safety net for database errors. Both answer `409` |

My two main resources are **Pet** and **Owner** (`AppUser` in the code). A pet belongs to an owner, so the pet form has an **owner dropdown**.

---

## 2. How one form works (editing a pet)

```mermaid
sequenceDiagram
  participant U as Me in the browser
  participant JS as pets.js
  participant API as PetController
  participant S as PetService
  participant DB as MySQL
  U->>JS: click Edit on a row
  JS->>API: GET /api/pets/{id} (fresh values)
  API-->>JS: 200 PetDTO
  JS->>API: GET /api/owners?size=100 (dropdown options)
  JS->>U: form is filled, owner is selected by id
  U->>JS: change the name, press Save
  JS->>JS: preventDefault, validate, disable the button
  JS->>API: PUT /api/pets/{id} with all 5 fields
  API->>S: @Valid UpdatePetRequest, then update()
  S->>DB: UPDATE pet (inside a transaction)
  DB-->>S: ok
  S-->>API: PetDTO
  API-->>JS: 200 PetDTO
  JS->>U: close the form, show success, reload the list from the server
```

What I did on purpose:

- When I press **Edit**, I load the pet **from the server** again. I do not trust the table row, because it could be old.
- The **record id is kept in `petState.editingId`**, not in anything I show on screen. In the owner `<select>`, the option's `value` is the owner **id**, and the visible text is just `username (ID n)`. I send `ownerId` as a number, never the text.
- **Cancel is `type="button"`**, so it can never submit the form. The row buttons are `type="button"` too.
- On submit I call `event.preventDefault()`, then validate, then send. I show "success" **only after** I check the response. Then I reload the list from the server, so the table shows what is really saved.
- While a request is running, the **Save button is disabled** and `petState.saving` blocks a second submit. I turn the button back on in `finally`. If the request fails, the form stays open and keeps what I typed.
- Text that comes from the API is written with `textContent`, never `innerHTML`.

---

## 3. POST, PUT and PATCH in my own code

| | `POST /api/pets` | `PUT /api/pets/{id}` | `PATCH /api/pets/{id}` |
|---|---|---|---|
| What it means | Create a new pet | **Replace** the whole editable record | Change **only the fields I send** |
| DTO | `CreatePetRequest` | `UpdatePetRequest` | `PatchPetRequest` |
| Required fields | name, species, microChipNumber, ownerId | the same four | none, but every field I do send must be valid |
| If `contactEmail` is missing | saved as `null` | saved as `null` (this **removes** the old email) | the old email is **kept** |
| If I send the same request twice | makes a second pet (then my unique microchip rule answers `409`) | same result every time (idempotent) | same result if the values are the same |
| Success code | `201` and a `Location` header | `200` | `200` |

My edit form always shows **all** the fields of the pet, so it sends **PUT with the complete record**. That is why `readPetForm()` returns every field. An empty email box becomes `contactEmail: null`, which is how a PUT removes an email.

I kept PATCH in the API for clients that only want to change one field (for example only the owner). I test it in Postman (item 5), but my page does not call it. Owners only have PUT because they have only two fields.

**Payload rules I follow:**

- A create payload never has an `id`. MySQL makes it.
- The owner request has no `createdAt`. The server sets it.
- For a vaccination, the browser sends only `petId`, `vaccineId` and an optional date. It **cannot** send the dose number or the stock, because the server owns those.

---

## 4. Who checks what

| Layer | What it checks | Why it is there | Can I trust it? |
|---|---|---|---|
| **Browser** (`validatePet`, `validateOwner`, `validateVaccination`) | required fields, lengths, email shape, owner chosen, date not in the future | quick feedback without a network call | **No.** Anyone can skip my JavaScript with Postman or curl. |
| **Server** (Bean Validation in the request DTOs, then service rules) | the same rules, plus: owner exists, microchip and username not already used | the **real** rules of my API | Yes, for the rules it can see |
| **MySQL** (`UNIQUE`, `CHECK`, `NOT NULL`, `FOREIGN KEY ... RESTRICT`) | uniqueness, email shape, `stock_doses >= 0`, no orphan rows | the last guard, even when two requests arrive at the same time | Yes, always |

The server and the database repeat the browser's rules on purpose.

- When the server answers `400`, my JavaScript reads `errors[]` (`{field, message}`) and shows each message under its own input (`showFieldErrors`).
- If two requests race for the same microchip, the database `UNIQUE` rule wins. Spring throws `DataIntegrityViolationException`, and my handler turns it into a `409` with a safe message. The SQL detail goes only to the server log, so the page never sees a stack trace.

---

## 5. What my page does in each situation

| Situation | What my page does | Where in the code |
|---|---|---|
| Waiting for a list | Shows "Loading…" | `loadList` |
| Empty result | Shows a friendly message (the API sent `200` with `content: []`) | `loadList` |
| Request is running | Button is disabled and says "Saving…". It is restored in `finally` | `setPending` |
| `400` | A message under each bad field. My input stays | `showFieldErrors` |
| `404` | "…may have been deleted" and the list refreshes | `showFormError`, `deletePet` |
| `409` | Shows the server's message (duplicate, has records, has pets, out of stock) | `showFormError`, flash messages |
| `204` after DELETE | Counts as success. **No** `response.json()` call | `request()` |
| Server is down | "Can't connect to the server…" and my input is **kept** | `request()` catch |
| HTML error page or broken body | Never printed. I show `Request failed (status)` | `request()` |
| I delete the last row of the last page | The list moves to the last page that still exists | `loadList` |

`request()` is the one place that knows about `204`, JSON, text and errors. If it called `response.json()` on a `204`, a successful delete would throw an error, and I would think the delete failed even though MySQL already deleted the row. In week 15 I will add the session/CSRF header in this same function.

---

## 6. Delete policy: I never delete history by accident

| Delete | Rule | Response | Who enforces it |
|---|---|---|---|
| A pet **with** vaccination records | Not allowed. The records are medical history | `409` with the number of records | `PetService.delete`, and `fk_vr_pet ... ON DELETE RESTRICT` in MySQL |
| An owner who **still has pets** | Not allowed. I do not delete the pets for them | `409` with the number of pets | `OwnerService.delete`, and `fk_pet_owner ... ON DELETE RESTRICT` |
| A pet with no records, or an owner with no pets | Allowed | `204` | – |
| Something that does not exist | – | `404` | – |

Before every delete, my page shows a confirmation popup that names the record. For example, it says `Pet "Buddy" (ID 1, microchip MC-1001) will be permanently deleted` (`11_confirm_popup.png`). **Cancel has the focus**, so pressing Enter does not delete.

After a delete I **reload the list from the server**. A row disappearing from the page does not prove it is gone from MySQL. My proof is a `SELECT` in MySQL that returns *Empty set* (`03_delete_pet.png` and `06_delete_owner.png`).

For the refused deletes, the same kind of proof works the other way round. After the `409` for Buddy, MySQL still shows his 3 vaccination records (`11_pet_has_records_409.png`). After the `409` for `maria.santos`, MySQL still shows her row (`10_owner_has_pets_409.png`).

**Why I check before deleting.** `Pet.vaccinationRecords` has `orphanRemoval = true`. In JPA, that setting can also remove the child rows when the parent is removed. I did not want to depend on that, because it could wipe a pet's medical history silently. So `PetService.delete` counts the records **first** and answers `409` before JPA gets the chance. The database foreign key (`ON DELETE RESTRICT`) is a second line of defence behind it.

---

## 7. The business workflow and its transaction

**Workflow: record a vaccination.** The browser sends **one** request: `POST /api/vaccinations` with `{ petId, vaccineId, dateGiven? }`.

A **transaction** means "all or nothing": either every write is saved, or none of them is. `VaccinationService.vaccinate` runs inside **one** `@Transactional` method:

1. Load the pet (`404` if it does not exist).
2. Load the vaccine with `SELECT ... FOR UPDATE` (`findByIdForUpdate`). This locks the row. `404` if it does not exist.
3. If `stock_doses` is 0, throw `ConflictException`, which becomes `409`. Nothing has been written yet.
4. Work out the next dose number for this pet and vaccine (`max(dose_number) + 1`), and the date (today if none was sent).
5. **Write 1:** `stock_doses = stock_doses - 1` on `vaccine`.
6. **Write 2:** insert the `vaccination_record` row. `saveAndFlush` sends both SQL statements to MySQL right now.
7. Return the new record and the remaining stock.

```mermaid
flowchart LR
  B["Browser: ONE request"] --> C["Controller @Valid"]
  C --> T{"Service @Transactional begins"}
  T --> L["lock vaccine row FOR UPDATE"]
  L --> K{"stock > 0?"}
  K -- no --> X["409, nothing written"]
  K -- yes --> W1["UPDATE vaccine stock - 1"] --> W2["INSERT vaccination_record"] --> OK["COMMIT, 201"]
  W2 -. "any RuntimeException" .-> RB["ROLLBACK both writes"]
```

**Why the transaction is in the service and not in the browser.** If the browser sent two requests (one to lower the stock, one to add the record), a crash between them could leave a dose used up with no record, or a record with no dose used. A transaction in the service makes the two writes one unit. The service is the only place that knows both writes belong together.

**Why I lock the vaccine row.** Without the lock, two requests could both read `stock_doses = 1`, both pass the check, and both write `0`. That gives two records for one dose (a "lost update"). With `FOR UPDATE`, the second request waits until the first one finishes, then reads `0` and gets `409`. The same lock also protects the "next dose number" calculation. The `UNIQUE (pet_id, vaccine_id, dose_number)` rule is the backup. I explained this lock by reasoning. I did not test it with two clients at the same time.

**Why rollback works.** Spring rolls back when the method throws a `RuntimeException`. I made sure that:

- nothing in the method catches and hides an exception, and
- I flush **before** the failure, so the rollback has real SQL to undo.

A *checked* exception would **not** roll back by default. That is why all my own exceptions extend `RuntimeException`.

**Server authority.** The browser cannot send a dose number, a stock value or a role. The server decides them, and the response only reports what the server decided.

### What I saw when it worked (W1)

I vaccinated Milo (ID 5) with FVRCP in the Vaccinate tab. The Network tab showed **one** `POST /api/vaccinations` that answered **201 Created**. The page said "Milo has been vaccinated with FVRCP (dose 1, 2026-11-29). 11 dose(s) left in stock." (`vaccine_used.png`). In MySQL, `SELECT id, name, stock_doses FROM vaccine` showed FVRCP at **12** before (`vaccine_stock_before.png`) and **11** after (`vaccine_stock_after.png`). I did not type the dose number or the stock. The server chose both.

### What I saw when stock ran out (W2)

I tried to vaccinate Coco (ID 3) with Bordetella, which has 0 doses. The API answered **409 Conflict**. The page said "Vaccine 'Bordetella' is out of stock. No vaccination was recorded." and the form stayed on screen (`vaccine_out_of_stock.png`). Bordetella stayed at 0 in my MySQL stock screenshots.

### How I proved the rollback (W3)

A failure message in the browser proves nothing about MySQL. So I added a test switch, `app.workflow.fail-after-write` (environment variable `FAIL_AFTER_WRITE`, **off by default**). When it is `true`, the service throws **after** both writes were flushed. I started the app with the switch on and compared MySQL **before and after** one vaccination:

| | DHPP stock | Vaccination records | Highest record id |
|---|---|---|---|
| Before (`w3_before.png`) | 16 | 11 | 11 |
| After the failed request (`w3_after.png`) | 16 | 11 | 11 |

Between the two screenshots I vaccinated Max (ID 4) with DHPP in the browser. The API answered **500 Internal Server Error** (`w3_500.png`). The page only said "An unexpected error occurred", with no stack trace and no SQL. The "after" screenshot also shows `SELECT NOW()` (14:44:38), so it was clearly taken after the failed request.

The numbers are the same before and after. That means both writes (stock − 1 and the new record) were undone together. I did not just trust the error message on the page. I checked the real rows in MySQL.

One thing I keep in mind: after a rollback, the next `AUTO_INCREMENT` id of `vaccination_record` still goes up, because MySQL does not give ids back. That is normal and is not a partial write.

---

## 8. What my tests showed

**Browser tests, CRUD (screenshots `01`–`07`):**

- **Create** (pet and owner): the API answered `201 Created` with a `Location` header. The success message appeared, and MySQL had the new row. For the pet I left the email empty, and MySQL shows `contact_email = NULL`. That is what I wanted.
- **Update:** `PUT` answered `200`, and MySQL showed the new name or email.
- **Delete:** `DELETE` answered `204`, there was no JSON error in the page, and the `SELECT` in MySQL returned *Empty set*. This is the proof that `request()` handles an empty `204` correctly.
- **Invalid input:** with name `X`, no microchip and no owner, I saw a red message under each bad field and no new request in the Network tab. So the browser stopped it before sending.

**Browser tests, the other error paths (screenshots `08`–`13`):**

- **404 (`08_missing_404.png`):** I opened Edit on pet 16 and then deleted that pet from the terminal with `curl.exe` (it answered `204`). When I pressed Save, the form showed "Pet not found with id: 16 It may have been deleted. You can cancel and refresh the list." My typed values stayed in the form.
- **409, duplicate (`09_duplicate_409.png`):** adding a pet with microchip `MC-1001` returned `409 Conflict`. The message was "A pet with microchip number MC-1001 already exists". The form stayed open with my input, and Save was usable again.
- **409, owner has pets (`10_owner_has_pets_409.png`):** "Owner 'maria.santos' (ID 1) still has 3 pet(s) and cannot be deleted." She was still in MySQL.
- **409, pet has records (`11_pet_has_records_409.png`):** "Pet 'Buddy' (ID 1) has 3 vaccination record(s) and cannot be deleted." MySQL still counted 3 records.
- **Network down (`12_network_down.png`, `12_network_recovered.png`):** I filled in the form (Rexy, Dog, MC-3001) and stopped the backend. Save showed "Can't connect to the server. Please make sure it is running, then try again. Your input is still here." After I started the backend again, I pressed Save and got `201 Created` with `Location: /api/pets/20`. The page said "Rexy has been added."
- **Last page (`13_last_page_delete.png`):** I had 11 pets, so page 3 held one pet. I deleted it. The API answered `204`, and the list moved to "Page 2 of 2 (10 total)" with no blank table. The Network tab shows the request for page index 2 followed by the request for page index 1.

**Postman tests (`pet_api_run_01.png` and `pet_api_run_02.png`):**

- Items 1–29 passed. That includes the `409` for a duplicate microchip (6), for an owner who has pets (20) and for a pet with vaccination records (23), the `404`s (10, 19, 22, 27), the `400`s (7, 8, 16, 28), and the workflow items (24–26).
- Item 30 is red (`Status is 500` failed). **That is expected**, because I ran that Postman run with `FAIL_AFTER_WRITE` off, so the request worked normally and did not return `500`. I proved the rollback in the browser and MySQL instead (section 7).

**What the codes mean to me:**

- `400` = my input is wrong, so I fix the form.
- `404` = the record is gone, so I refresh the list.
- `409` = my input is fine, but the **current data** blocks it (duplicate, has children, out of stock).

### One integration problem I fixed

- **The problem:** my pet form has an optional email box. When it is empty, the browser value is `""` (an empty string), not "nothing". Bean Validation accepts an empty string, but my database rule `chk_pet_contact` only allows `NULL` or a value that looks like an address (`LIKE '%_@_%'`). So the browser, the server validation and MySQL did not agree about what "no email" means. MySQL would refuse the row.
- **The fix:** `readPetForm()` in `pets.js` now sends `contactEmail: null` when the box is empty, and the same function trims spaces first. I also added a handler in `GlobalExceptionHandler` that turns any `DataIntegrityViolationException` into a safe `409`, and writes the SQL detail only to the server log. So even if I miss a case like this, the page gets a clear message and not a stack trace.
- **How I checked it:** in `01_create_pet.png` I created `Jumbo` with the email box empty. The API answered `201`, and MySQL shows `contact_email = NULL`.

---

## 9. What I learned

- A form is not just inputs. It is a small state machine: idle, editing, pending, failed (input kept), succeeded.
- The browser can only be *helpful*. Only the server and MySQL can *enforce*.
- A row disappearing from the table proves nothing until I reload and check MySQL.
- An error message on the page does not prove that MySQL is clean. In my rollback test the page said "An unexpected error occurred", and only the MySQL numbers (DHPP stock 16 and 11 records, before and after) showed that nothing was kept.
- A transaction only protects me when both writes are in the same service method and nothing hides the exception.
- To test a failure, I need a way to cause it on purpose. My `FAIL_AFTER_WRITE` switch let me fail **after** the writes, which is the only moment where a rollback has something to undo. It also reminded me to restart the app after changing `.env`, because the app reads it only at startup.
- I now read `409` and `400` as different messages. A `400` tells me to fix my input, while a `409` tells me the data in the database is blocking it.

## 10. Known problems and limits

The full list is in [checkpoint.md](checkpoint.md), section 6. The main ones:

- My page never calls PATCH. It is tested in Postman only.
- The app still connects as `root` and every endpoint is public. I will fix this in week 15.
- `FAIL_AFTER_WRITE` must stay off outside my rollback test. I will limit it to a test profile in week 16.
- I explained the concurrency lock by reasoning, not with two parallel clients.
