# Pet Clinic REST API Documentation
 
Base URL: `http://localhost:8080`  
Content type: `application/json`
 
## Standard Error Response
 
Every error (400, 401, 403, 404, 405, 409, 500) uses the same shape, and every response includes an `X-Request-Id` header for log correlation (no stack traces or secrets are ever returned).

Public liveness endpoint: `GET /actuator/health` returns `200 {"status":"UP"}` without exposing database URLs or internals (`show-details=never`). It proves the application and database pool are reachable; it does not verify business workflows.
 
```json
{
  "status": 400,
  "message": "Validation failed",
  "timestamp": 1795255200000,
  "errors": [
    { "field": "name", "message": "Name is required" }
  ]
}
```
 
| Field | Description |
|---|---|
| `status` | HTTP status code |
| `message` | Human-readable summary |
| `timestamp` | Time of the error in epoch milliseconds |
| `errors` | List of `{ field, message }` for validation failures; `null` for all other errors |
 
## Security (Week 15)

Every `/api/**` endpoint except `/api/auth/csrf` and `/api/auth/login` (plus `/api/auth/logout` with a valid CSRF token) needs a login. The server uses a session (HttpOnly cookie `JSESSIONID`) and CSRF tokens.

| Endpoint | Anonymous | READER | MANAGER | Notes |
|---|:---:|:---:|:---:|---|
| `GET /api/auth/csrf` | 200 | 200 | 200 | Returns `{ "headerName": "X-CSRF-TOKEN", "parameterName": "_csrf", "token": "..." }` |
| `POST /api/auth/login` | 200 / 401 | – | – | Form fields `username`, `password`. 200 returns `{ "username", "role" }`. Needs the CSRF header |
| `GET /api/auth/me` | 401 | 200 | 200 | `{ "username", "role" }` |
| `POST /api/auth/logout` | needs token | 204 | 204 | Destroys the session |
| Every `GET /api/pets`, `/api/owners`, `/api/vaccines`, `/api/pets/{id}/vaccinations` | **401** | 200 | 200 | |
| Every `POST`, `PUT`, `PATCH`, `DELETE` under `/api` (pets, owners, `/api/vaccinations`) | **401** | **403** | 2xx | Also needs a valid CSRF header, otherwise **403** |

Anonymous writes: with a valid CSRF token they get **401**; without one they get **403**, because the CSRF check runs before the login check.

How to tell the two 403 apart: the `message` is `"You do not have permission to do this."` for a role problem and `"Security token missing or expired. Please try again."` for a CSRF problem. Both use the standard error shape below. 401 has `"Authentication required. Please sign in."` (or `"Invalid username or password."` for a failed login).

A write from a script: fetch a token with the same cookie file, then send it:

```bash
curl -c jar -b jar http://localhost:8080/api/auth/csrf            # copy "token"
curl -c jar -b jar -X POST http://localhost:8080/api/auth/login -H "X-CSRF-TOKEN: <token>" --data-urlencode "username=..." --data-urlencode "password=..."
curl -c jar -b jar http://localhost:8080/api/auth/csrf            # the token is rotated after login: fetch the new one
curl -c jar -b jar -X POST http://localhost:8080/api/owners -H "X-CSRF-TOKEN: <new token>" -H "Content-Type: application/json" -d '{"username":"demo","email":"demo@example.com"}'
```

## CORS
 
All `/api/**` endpoints accept cross-origin requests only from the origins listed in the `app.cors.allowed-origins` property (environment variable `CORS_ALLOWED_ORIGINS`, default `http://localhost:3000`). Methods `GET, POST, PUT, PATCH, DELETE, OPTIONS`, headers `Content-Type, Accept, X-CSRF-TOKEN`, credentials allowed. The bundled frontend is served by Spring Boot from the same origin as the API, so it needs no CORS entry.
 
## Pet Object (`PetDTO`)
 
| Field | Type | Description |
|---|---|---|
| `id` | Long | Database ID |
| `name` | String | Pet name |
| `species` | String | e.g. `Dog`, `Cat` |
| `microChipNumber` | String | Unique microchip number |
| `ownerId` | Long | ID of the owner (`AppUser`) |
| `contactEmail` | String | Optional contact email for the pet's owner (`null` if not set) |
 
---
 
## 1. `GET /api/pets`
 
Returns a paginated, sortable and optionally filtered list of pets.
 
### Query Parameters
 
| Parameter | Type | Default | Description |
|---|---|---|---|
| `page` | integer | `0` | Page number (0-based). Negative values are treated as `0`. |
| `size` | integer | `20` | Items per page. Capped at **100** (values below 1 become 1). |
| `sort` | string | `id` | Sort field: `id`, `name`, `species`, `microChipNumber`. Also accepts `field,direction` (e.g. `name,asc`). |
| `direction` | string | `asc` | `asc` or `desc` |
| `species` | string | optional | Case-insensitive filter by species (e.g. `Dog`) |
 
### Response Codes
 
| Code | Meaning |
|---|---|
| `200 OK` | A `Page` of pets: `content`, `totalElements`, `totalPages`, `size`, `number`, `first`, `last`, `numberOfElements`, `empty` |
| `400 Bad Request` | Invalid `sort` field, invalid `direction`, or non-numeric `page`/`size` |
| `500 Internal Server Error` | Unexpected server error |
 
### Example Request
 
```bash
curl "http://localhost:8080/api/pets?page=0&size=5&sort=name,asc"
curl "http://localhost:8080/api/pets?species=Dog"
```
 
### Example Response (`200 OK`)
 
```json
{
  "content": [
    { "id": 1, "name": "Buddy", "species": "Dog", "microChipNumber": "MC-1001", "ownerId": 1, "contactEmail": null },
    { "id": 2, "name": "Luna", "species": "Cat", "microChipNumber": "MC-1002", "ownerId": 1, "contactEmail": null }
  ],
  "pageable": {
    "pageNumber": 0,
    "pageSize": 5,
    "sort": { "empty": false, "sorted": true, "unsorted": false },
    "offset": 0,
    "paged": true,
    "unpaged": false
  },
  "last": true,
  "totalElements": 2,
  "totalPages": 1,
  "first": true,
  "size": 5,
  "number": 0,
  "sort": { "empty": false, "sorted": true, "unsorted": false },
  "numberOfElements": 2,
  "empty": false
}
```
 
### Example Error (`400 Bad Request`) — `GET /api/pets?sort=bogus`
 
```json
{
  "status": 400,
  "message": "Invalid sort field 'bogus'. Allowed: [id, name, species, microChipNumber]",
  "timestamp": 1795255200000,
  "errors": null
}
```
 
---
 
## 2. `GET /api/pets/{id}`
 
Returns a single pet.
 
| Path parameter | Type | Required | Description |
|---|---|---|---|
| `id` | Long | Yes | Database ID of the pet |
 
### Response Codes
 
| Code | Meaning |
|---|---|
| `200 OK` | The matching `PetDTO` |
| `400 Bad Request` | `id` is not a number |
| `404 Not Found` | No pet with that `id` |
| `500 Internal Server Error` | Unexpected server error |
 
### Example Request
 
```bash
curl -i "http://localhost:8080/api/pets/1"
```
 
### Example Response (`200 OK`)
 
```json
{ "id": 1, "name": "Buddy", "species": "Dog", "microChipNumber": "MC-1001", "ownerId": 1, "contactEmail": null }
```
 
### Example Error (`404 Not Found`)
 
```json
{
  "status": 404,
  "message": "Pet not found with id: 999",
  "timestamp": 1795255200000,
  "errors": null
}
```
 
---
 
## 3. `POST /api/pets`
 
Creates a new pet for an existing owner.
 
### Request Body (`CreatePetRequest`)
 
| Field | Type | Required | Validation |
|---|---|---|---|
| `name` | String | Yes | `@NotBlank`, trimmed length 2–100 (`@Size(min = 2, max = 100)`) |
| `species` | String | Yes | `@NotBlank`, trimmed, `@Size(max = 50)` |
| `microChipNumber` | String | Yes | `@NotBlank`, trimmed, `@Size(max = 50)`, unique (case-insensitive) |
| `ownerId` | Long | Yes | `@NotNull`, `@Min(1)`, owner must exist |
| `contactEmail` | String | No | `@Email`, `@Size(max = 100)`; blank string normalized to `null` |
 
### Response Codes
 
| Code | Meaning |
|---|---|
| `201 Created` | Pet created; body is the `PetDTO`; `Location` header is `/api/pets/{id}` |
| `400 Bad Request` | Validation failed (all failing fields in `errors`), malformed JSON, or the owner does not exist |
| `409 Conflict` | A pet with the same `microChipNumber` already exists |
| `500 Internal Server Error` | Unexpected server error |
 
### Example Request
 
```bash
curl -i -X POST http://localhost:8080/api/pets \
  -H "Content-Type: application/json" \
  -d '{"name":"Bella","species":"Dog","microChipNumber":"MC-2001","ownerId":1,"contactEmail":"owner@example.com"}'
```
 
### Example Response (`201 Created`)
 
```json
{ "id": 7, "name": "Bella", "species": "Dog", "microChipNumber": "MC-2001", "ownerId": 1, "contactEmail": "owner@example.com" }
```
 
### Example Error (`400 Bad Request`)
 
Request body: `{ "name": "", "microChipNumber": "", "contactEmail": "not-an-email" }`
 
```json
{
  "status": 400,
  "message": "Validation failed",
  "timestamp": 1795255200000,
  "errors": [
    { "field": "name", "message": "Name is required" },
    { "field": "name", "message": "Name must be between 2 and 100 characters" },
    { "field": "species", "message": "Species is required" },
    { "field": "microChipNumber", "message": "Microchip number is required" },
    { "field": "ownerId", "message": "Owner id is required" },
    { "field": "contactEmail", "message": "Invalid email format" }
  ]
}
```
 
### Example Error (`409 Conflict`)
 
```json
{
  "status": 409,
  "message": "A pet with microchip number MC-2001 already exists",
  "timestamp": 1795255200000,
  "errors": null
}
```
 
---
 
## 4. `PUT /api/pets/{id}`
 
Replaces all fields of an existing pet (and can move it to another owner).
 
### Request Body (`UpdatePetRequest`)
 
Same fields and validation as `POST /api/pets`: `name`, `species`, `microChipNumber` and `ownerId` are required; `contactEmail` is optional.
 
### Response Codes
 
| Code | Meaning |
|---|---|
| `200 OK` | The updated `PetDTO` |
| `400 Bad Request` | Validation failed, malformed JSON, or the owner does not exist |
| `404 Not Found` | No pet with that `id` |
| `409 Conflict` | `microChipNumber` belongs to a different pet |
| `500 Internal Server Error` | Unexpected server error |
 
### Example Request
 
```bash
curl -X PUT http://localhost:8080/api/pets/7 \
  -H "Content-Type: application/json" \
  -d '{"name":"Bella Jr","species":"Dog","microChipNumber":"MC-2001","ownerId":1,"contactEmail":"owner@example.com"}'
```
 
### Example Response (`200 OK`)
 
```json
{ "id": 7, "name": "Bella Jr", "species": "Dog", "microChipNumber": "MC-2001", "ownerId": 1, "contactEmail": "owner@example.com" }
```
 
---
 
## 5. `PATCH /api/pets/{id}`
 
Partially updates a pet: only the fields sent in the body are changed.
 
### Request Body (`PatchPetRequest`)
 
| Field | Type | Required | Validation |
|---|---|---|---|
| `name` | String | No | Trimmed length 2–100 (`@Size(min = 2, max = 100)`) |
| `species` | String | No | Trimmed, `@Size(min = 1, max = 50)` |
| `microChipNumber` | String | No | Trimmed, `@Size(min = 1, max = 50)`, unique (case-insensitive) |
| `ownerId` | Long | No | `@Min(1)`, owner must exist |
| `contactEmail` | String | No | `@Email`, `@Size(max = 100)`; blank string clears to `null` |
 
### Response Codes
 
| Code | Meaning |
|---|---|
| `200 OK` | The patched `PetDTO` |
| `400 Bad Request` | A supplied field failed validation, malformed JSON, or the owner does not exist |
| `404 Not Found` | No pet with that `id` |
| `409 Conflict` | `microChipNumber` belongs to a different pet |
| `500 Internal Server Error` | Unexpected server error |
 
### Example Request
 
```bash
curl -X PATCH http://localhost:8080/api/pets/7 \
  -H "Content-Type: application/json" \
  -d '{"species":"Cat"}'
```
 
### Example Response (`200 OK`)
 
```json
{ "id": 7, "name": "Bella Jr", "species": "Cat", "microChipNumber": "MC-2001", "ownerId": 1, "contactEmail": "owner@example.com" }
```
 
---
 
## 6. `DELETE /api/pets/{id}`
 
Deletes a pet.
 
### Response Codes
 
| Code | Meaning |
|---|---|
| `204 No Content` | Pet deleted; empty body |
| `404 Not Found` | No pet with that `id` |
| `500 Internal Server Error` | Unexpected server error |
 
### Example Request
 
```bash
curl -i -X DELETE http://localhost:8080/api/pets/7
```
 
### Example Response
 
```
HTTP/1.1 204
```

---

# Week 13 (F1) additions

## Contract table (read endpoints used by the frontend)

| Method & path | Query params | Success (200) | Errors |
|---|---|---|---|
| `GET /api/pets` | `page`, `size`, `sort`, `direction`, `species` | Page of `PetDTO` (`content[]`) | 400 invalid sort/direction/type |
| `GET /api/pets/{id}` | - | `PetDTO` | 400 non-numeric id, 404 |
| `GET /api/pets/{petId}/vaccinations` | - | JSON array of `VaccinationRecordDTO` (empty array if none) | 404 unknown pet |
| `GET /api/owners` | `page`, `size` (max 100) | Page of `OwnerDTO`, sorted by username | 400 non-numeric param |
| `GET /api/owners/{id}` | - | `OwnerDTO` | 400, 404 |
| `GET /api/vaccines` | `page`, `size` (max 100) | Page of `VaccineDTO`, sorted by name | 400 non-numeric param |
| `GET /api/vaccines/{id}` | - | `VaccineDTO` | 400, 404 |

All errors use the standard `ErrorResponse` shape described above. A list with no matching records is `200` with `"content": []`, never 404.

## `OwnerDTO`
`{ "id": 1, "username": "maria.santos", "email": "maria.santos@example.com", "createdAt": "2026-11-25" }`

## `VaccineDTO`
`{ "id": 1, "name": "Rabies", "stockDoses": 25 }`

## `VaccinationRecordDTO`
`{ "id": 1, "petId": 1, "vaccineId": 1, "vaccineName": "Rabies", "dateGiven": "2026-01-10", "doseNumber": 1 }`

---

# Week 14 (F2) additions

## Owner object (`OwnerDTO`) and owner request (`OwnerRequest`)

| Field | In `OwnerRequest` (POST/PUT body) | In `OwnerDTO` (response) | Rule |
|---|---|---|---|
| `id` | never sent | yes | generated by MySQL |
| `username` | required | yes | 3–50 characters, unique (case-insensitive) |
| `email` | required | yes | valid email, max 100 characters |
| `createdAt` | never sent | yes | set by the server |

## 7. `POST /api/owners`

Creates an owner. Body: `{ "username": "new.owner", "email": "new.owner@example.com" }`.

| Code | Meaning |
|---|---|
| `201 Created` | `OwnerDTO` in the body and a `Location` header |
| `400 Bad Request` | Validation failed (`errors[]` has `{field, message}` for each bad field) or malformed JSON |
| `409 Conflict` | Username already exists |

## 8. `PUT /api/owners/{id}`

Replaces the complete updatable representation (`username` and `email`). Same body as POST. There is no PATCH for owners.

| Code | Meaning |
|---|---|
| `200 OK` | Updated `OwnerDTO` |
| `400 Bad Request` | Validation failed |
| `404 Not Found` | No owner with that id |
| `409 Conflict` | Another owner already has that username |

## 9. `DELETE /api/owners/{id}`

**Delete policy:** an owner that still has pets is **not** deleted and the pets are **not** cascade-deleted.

| Code | Meaning |
|---|---|
| `204 No Content` | Deleted (empty body) |
| `404 Not Found` | No owner with that id |
| `409 Conflict` | Owner still has pets, e.g. `Owner 'maria.santos' (ID 1) still has 3 pet(s) and cannot be deleted. Move or delete those pets first.` |

## Changed behaviour: `DELETE /api/pets/{id}` (policy added in week 14)

| Code | Meaning |
|---|---|
| `204 No Content` | Pet deleted (it had no vaccination records) |
| `404 Not Found` | No pet with that id |
| `409 Conflict` | The pet has vaccination records, which are kept as medical history, e.g. `Pet 'Buddy' (ID 1) has 3 vaccination record(s) and cannot be deleted. ...` |

In week 13 this case ended in a database foreign-key error. Now the service checks first and answers 409; the database rule `fk_vr_pet ... ON DELETE RESTRICT` stays as the last line of defence.

## 10. `POST /api/vaccinations` — the business workflow

Gives one dose of a vaccine to a pet. In **one database transaction** it (1) decreases `vaccine.stock_doses` by 1 and (2) inserts a `vaccination_record`. Either both happen or neither does.

### Request body (`CreateVaccinationRequest`)

| Field | Type | Required | Rule |
|---|---|---|---|
| `petId` | Long | yes | must exist, ≥ 1 |
| `vaccineId` | Long | yes | must exist, ≥ 1 |
| `dateGiven` | `yyyy-MM-dd` | no | not in the future; the server uses today when it is missing |

The client **cannot** send `doseNumber`, a stock value, or an id. The server calculates the next dose number for that pet and vaccine, and it reads the vaccine with `SELECT ... FOR UPDATE` so two requests cannot use the same last dose.

### Response `201 Created` (`VaccinationResultDTO`)

```json
{
  "record": { "id": 7, "petId": 3, "vaccineId": 1, "vaccineName": "Rabies", "dateGiven": "2026-11-14", "doseNumber": 1 },
  "remainingStock": 24
}
```

### Error codes

| Code | Meaning | Database after the request |
|---|---|---|
| `400 Bad Request` | Missing id, id < 1, future date, malformed JSON | unchanged |
| `404 Not Found` | Pet or vaccine does not exist | unchanged |
| `409 Conflict` | Vaccine is out of stock (`stock_doses = 0`) | unchanged |
| `500 Internal Server Error` | Unexpected failure **after** the writes (in tests via `TestVaccinationPostWriteHook`; disabled in production builds) | **rolled back**: stock and record count are unchanged |

## `409` in week 14 (summary)

| Situation | Message starts with |
|---|---|
| Duplicate microchip / username | `A pet with microchip number ...` / `An owner with username ...` |
| Delete a pet that has vaccination records | `Pet '...' (ID n) has k vaccination record(s) ...` |
| Delete an owner that still has pets | `Owner '...' (ID n) still has k pet(s) ...` |
| Vaccinate with no stock | `Vaccine '...' is out of stock ...` |
| A database constraint rejected a racing request | `The request conflicts with existing data ...` |