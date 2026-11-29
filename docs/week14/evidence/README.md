# My Week 14 evidence

These are the screenshots I took while testing. Each browser screenshot shows my page, Chrome DevTools → Network (the **method** and the **status code**), and, where it matters, the MySQL command line with the real rows. None of the files show passwords, tokens or cookies.

My starting point was a database built from `db/schema.sql`, `db/seed.sql` and `db/views.sql`. Seed counts: 3 owners, 8 pets, 4 vaccines, 6 vaccination records. Because I also ran Postman against this database, some numbers in later screenshots are not the seed numbers (for example, Rabies stock is 23 and DHPP is 17 in `vaccine_stock_before.png`).

| File | What it shows | Case |
|---|---|---|
| `01_create_pet.png` | Pet `Jumbo` added. `POST /api/pets` → **201 Created**, `Location: /api/pets/13`. MySQL row has `contact_email = NULL` | C1 |
| `02_update_pet.png` | Renamed to `Orange`. `PUT /api/pets/13` → **200 OK**. MySQL shows the new name | C2 |
| `03_delete_pet.png` | `DELETE /api/pets/13` → **204 No Content**. MySQL `SELECT` → **Empty set** | C3 |
| `04_add_owner.png` | Owner added. `POST /api/owners` → **201 Created**, `Location: /api/owners/4`. Row is in `app_user` | C4 |
| `05_edit_owner.png` | Owner email changed. `PUT /api/owners/4` → **200 OK**. MySQL shows the new email | C5 |
| `06_delete_owner.png` | `DELETE /api/owners/4` → **204 No Content**. MySQL `SELECT` → **Empty set** | C6 |
| `07_invalid_fields.png` | Pet form with name `X`, no microchip, no owner. Messages under each field and **no request sent** | C7a |
| `08_missing_404.png` | Edit form for pet 16 after I deleted the pet from the terminal (`curl.exe` → `204`). Save shows "Pet not found with id: 16 It may have been deleted…" and my input stays | C8 |
| `09_duplicate_409.png` | Adding microchip `MC-1001` → **409 Conflict**. Message under the form, input kept, form still open | C9 |
| `10_owner_has_pets_409.png` | Deleting `maria.santos` refused: "still has 3 pet(s)". MySQL still has her row | C10 |
| `11_confirm_popup.png` | The delete confirmation popup naming Buddy (ID 1, MC-1001) | C11 |
| `11_pet_has_records_409.png` | Deleting Buddy refused: "has 3 vaccination record(s)". MySQL `COUNT(*)` is still 3 | C11 |
| `12_network_down.png` | Backend stopped. "Can't connect to the server…" and my input (`Rexy / Dog / MC-3001`) is still in the form | C12 |
| `12_network_recovered.png` | After restarting the backend, the same Save → **201 Created**, `Location: /api/pets/20` | C12 |
| `13_last_page_delete.png` | `DELETE /api/pets/19` → **204**. The list moved to "Page 2 of 2 (10 total)" with no blank table | C13 |
| `vaccine_stock_before.png` | MySQL vaccine stock before the vaccination: FVRCP 12 | W1 |
| `vaccine_used.png` | One `POST /api/vaccinations` → **201 Created**. "Milo has been vaccinated with FVRCP (dose 1…). 11 dose(s) left in stock." | W1 |
| `vaccine_stock_after.png` | MySQL vaccine stock after: FVRCP 11 | W1 |
| `vaccine_out_of_stock.png` | Bordetella (0 doses) → **409 Conflict**. "…is out of stock. No vaccination was recorded." | W2 |
| `w3_before.png` | MySQL before the failure: DHPP stock 16, 11 records, highest id 11 | W3 |
| `w3_500.png` | `POST /api/vaccinations` → **500 Internal Server Error**. The page shows only "An unexpected error occurred" | W3 |
| `w3_after.png` | MySQL after the failure: the same numbers (16, 11, 11), with `SELECT NOW()` | W3 |
| `pet_api_run_01.png` | Postman run, items 1–19 (pets CRUD, validation, owner create/update/not found). All passed | C7b, C8b, C9 |
| `pet_api_run_02.png` | Postman run, items 20–30 (delete policies, workflow). Items 20–29 passed. Item 30 is red because I ran it with `FAIL_AFTER_WRITE` off | C10, C11, W1, W2, W4 |
