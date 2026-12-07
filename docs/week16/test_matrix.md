# Week 16 (F4) – Test Matrix

**Student:** Stephanie Mhay D. De Leon (2510576)  
**Course:** WEBDEV2  
**Branch:** `week16`

Every scoped requirement is mapped to a test, an expected result, the actual result and the evidence file. Required minimums: **3 service, 5 API/security, 2 MySQL, 8 browser**. Implemented: **10 service, 8 API/security, 3 MySQL, 8 browser**.

**Which run the "Actual" column comes from.** SU, AS, MY1 and MY2 results are from **run 1** (6 Dec 2026, unfiltered `.\mvnw.cmd test`, `evidence/mysql_run1_before_fix.txt`). Run 1 had one failure, **MY3**, caused by a wrong exception-type assumption in the test (defect D2, `defects.md`). After fixing MY3 the whole suite was run again (**run 2**, `evidence/full_suite_run2.txt`); the run-2 counts are in `test_report.md` §2.

---

## 1. Service unit tests (Mockito, no Spring, no database)

| ID | Requirement | Test | Expected | Actual | Evidence |
|---|---|---|---|---|---|
| SU1 | Vaccination decrements stock, computes the next dose number, defaults the date | `VaccinationServiceTest#vaccinatesPetAndDecrementsStockWithComputedDoseNumber` | stock 5→4, dose = 3, date = today, `saveAndFlush` once | PASS | run 1 |
| SU2 | No vaccination when stock is 0 | `VaccinationServiceTest#rejectsVaccinationWhenNoDosesRemain` | `ConflictException` "out of stock", stock stays 0, nothing saved | PASS | run 1 |
| SU3 | No vaccination for an unknown pet | `VaccinationServiceTest#rejectsVaccinationWhenPetDoesNotExist` | `ResourceNotFoundException`, vaccine never locked, nothing saved | PASS | run 1 |
| SU4 | Pet fields trimmed, blank contact email becomes `null` | `PetServiceTest#createTrimsFieldsAndNormalizesBlankContactEmailToNull` | trimmed strings, `contactEmail == null` | PASS | run 1 |
| SU5 | Trimmed pet name shorter than 2 rejected | `PetServiceTest#rejectsCreateWhenTrimmedNameIsTooShort` | `InvalidRequestException`, `save` never called | PASS | run 1 |
| SU6 | Microchip uniqueness ignores case | `PetServiceTest#rejectsCreateWhenMicrochipAlreadyExistsIgnoringCase` | `DuplicateResourceException` for `mc-1001` | PASS | run 1 |
| SU7 | Pet with vaccination history cannot be deleted | `PetServiceTest#rejectsDeleteWhenPetHasVaccinationHistory` | `ConflictException`, `delete` never called | PASS | run 1 |
| SU8 | Owner username/email trimmed | `OwnerServiceTest#createsOwnerWithTrimmedUsernameAndEmail` | trimmed values returned | PASS | run 1 |
| SU9 | Duplicate owner username rejected | `OwnerServiceTest#rejectsCreateWhenUsernameAlreadyExists` | `DuplicateResourceException`, nothing saved | PASS | run 1 |
| SU10 | Owner with pets cannot be deleted | `OwnerServiceTest#rejectsDeleteWhenOwnerStillHasPets` | `ConflictException`, `delete` never called | PASS | run 1 |

## 2. API / security tests (`@SpringBootTest` + MockMvc, real `SecurityConfig` filter chain, H2 `test` profile)

The five required categories are covered: anonymous denial (AS1), insufficient role (AS3), authorized success (AS5), validation failure (AS6), missing/conflicting resource (AS7). AS4 proves CSRF denial separately from role denial.

| ID | Requirement | Test (`SecurityAndApiIntegrationTest#…`) | Expected | Actual | Evidence |
|---|---|---|---|---|---|
| AS1 | Anonymous read denied | `anonymousReadToProtectedEndpointIsDeniedWith401Json` | 401 JSON, `X-Request-Id` header | PASS | run 1 |
| AS2 | Reader can list and read | `permittedReaderCanListPetsAndViewDetails` | 200 on list and detail | PASS | run 1 |
| AS3 | Reader cannot write **with a valid CSRF token** (so the 403 is the role, not CSRF) | `readerCannotMutateEvenWithValidCsrfTokenReturns403` | 403 "You do not have permission…", pet count unchanged | PASS | run 1 |
| AS4 | Manager **without** CSRF token is blocked | `managerWithoutCsrfTokenIsRejectedWith403SecurityTokenMessage` | 403 "Security token missing or expired…", count unchanged | PASS | run 1 |
| AS5 | Manager with CSRF creates a pet; empty email becomes `null` | `managerWithValidCsrfCreatesPetAndNormalizesEmptyEmail` | 201, `Location` header, `contactEmail` null | PASS | run 1 |
| AS6 | Invalid payload | `invalidPetPayloadReturns400WithFieldErrors` | 400 "Validation failed" with field errors; `" A "` → 400 | PASS | run 1 |
| AS7 | Duplicate microchip and missing pet | `duplicateMicrochipReturns409AndMissingPetReturns404` | 409 for `mc-1001`; 404 for `/api/pets/999999` | PASS | run 1 |
| AS8 | Real session: csrf → login → me → logout → replay | `fullSessionLoginAndLogoutInvalidatesSessionOnSubsequentRead` | 200, 200, 204, then 401 | PASS | run 1 |
| REG1 | Live regression of the running app (supplementary, not counted in the minimum) | `scripts/security-matrix.ps1` | 10/10 cases as expected | PASS (10/10; see `test_report.md` §5 for the final run) | `evidence/security_matrix_run.txt` |

## 3. Real MySQL integration tests (`@ActiveProfiles("mysql-test")`, database `webdev2_clinic_test`, no `@Transactional`)

| ID | Requirement | Test (`VaccinationMySqlIntegrationTest#…`) | Expected | Actual | Evidence |
|---|---|---|---|---|---|
| MY1 | Multi-record **commit** across `vaccine` + `vaccination_record` | `vaccinateCommitsBothTablesAcrossRealServiceTransaction` | read by an independent JDBC connection: Rabies stock 25→24, records 6→7, Coco dose 1 | PASS | run 1 |
| MY2 | Post-write failure **rollback** of both tables | `vaccinateRollsBackBothTablesWhenPostWriteFailureOccurs` | hook throws after both writes are flushed; independent read: DHPP stock 18, records 6, `MAX(id)` 6 (before = after) | PASS | run 1 |
| MY3 | MySQL itself enforces FK RESTRICT and CHECK constraints (extra) | `mysqlEnforcesForeignKeyRestrictAndCheckConstraints` | FK delete → `DataIntegrityViolationException`; negative stock and plaintext password hash → MySQL error 3819; rows unchanged | **FAIL in run 1** (D2) → fixed; **PASS in run 2** (21/21, `test_report.md` §2) | `evidence/mysql_run1_before_fix.txt`, `evidence/full_suite_run2.txt` |

## 4. Browser acceptance cases (manual, `http://localhost:8080/`, app connected to `webdev2_clinic_test`)

Result column: write **PASS** or **FAIL** after running the case (a FAIL goes into `defects.md` with a retest).

| ID | Workflow | Steps | Expected | Actual | Evidence |
|---|---|---|---|---|---|
| UAT1 | Login, invalid login | Open `/`; sign in as `clinic.manager` with a wrong password; then with the right one | Wrong password: generic error, stays on sign-in. Right password: user bar "clinic.manager (Manager)" and 4 tabs | **PASS** (`401` generic error; `200` Manager bar + 4 tabs) | `uat1_login.png` |
| UAT2 | List, empty state, detail, persistence | Pets list; filter by species `NoSuchSpecies` (Apply), then Clear; click **Details** on Buddy; press F5 | Empty-state message for the bogus filter; Buddy shows 3 vaccinations; after reload the list is still loaded from the database | **PASS** (empty banner; F5 reload kept session & 8 pets; Buddy showed 3 doses) | `uat2_detail.png` |
| UAT3 | Create + reload | **Add pet**: `UAT-Pip`, `Cat`, `MC-UAT-1601`, owner `maria.santos`, email empty → Save; reload; go to the last page | "UAT-Pip has been added."; the pet is still listed after reload | **PASS** (`201`, ID 10 persisted on Page 2 after reload) | `uat3_create.png` |
| UAT4 | Update + reload | Edit `UAT-Pip` → `UAT-Pip-Edited` → Save; reload | "UAT-Pip-Edited has been updated."; new name persists | **PASS** (`200`, `UAT-Pip-Edited` persisted on Page 2 after reload) | `uat4_update.png` |
| UAT5 | Delete policy | Delete Buddy (has records); then delete `UAT-Pip-Edited`, confirm; reload | Buddy: 409 message, still listed. UAT pet: "has been deleted.", gone after reload | **PASS** (`204` deleted ID 10; `409` kept Buddy & 3 records) | `uat5_delete_policy.png` |
| UAT6 | Invalid form + conflict | Add pet with name `X`, empty microchip, email `bad`; fix those and use microchip `MC-1001` | Inline field errors and no request for the first submit; then 409 duplicate message with the form values kept | **PASS** (4 inline field errors with 0 POSTs sent; `MC-1001` returned `409` keeping inputs) | `uat6_validation_conflict.png` |
| UAT7 | Forbidden action + session expiry | Sign out; sign in as `clinic.reader`; confirm Add/Edit/Delete/Vaccinate are hidden. Invalidate the session in a second tab (`Sign out` → `204`) and click the **Owners** tab on the stale tab | Hidden write controls for reader (`403` server enforcement also proved by `AS3` & `S5`); after session invalidation, `GET /api/owners` returns `401` and the sign-in screen shows `"Your session has expired. Please sign in again."` | **PASS** (Reader UI verified `Add pet`/`Edit`/`Delete`/`Vaccinate` hidden; `403` role denial proved by `AS3` & `S5`; stale-tab `GET /api/owners` returned `401` with `"Your session has expired. Please sign in again."`) | `uat7_reader_403.png`, `uat7_session_expired.png` |
| UAT8 | Main transaction flow, keyboard, small viewport | As manager open **Vaccines** and note Rabies stock; **Vaccinate** Coco with Rabies; reopen Vaccines. Vaccinate with Bordetella. Focus a tab and press ArrowRight/ArrowLeft. DevTools device toolbar at 375 px width | Rabies stock decreases by exactly 1 and a record appears in Coco's details; Bordetella → 409 "out of stock", stock unchanged; arrow keys move between tabs; no horizontal page scroll at 375 px | **PASS** (Rabies `25→24`, Coco dose 1 in details; Bordetella `409`; `ArrowRight`/`ArrowLeft` switched tabs; `375px` max control right edge `325.41px`, 0 horizontal scroll) | `uat8_vaccinate_mobile.png` |

Loading/empty/error states are covered by UAT2 (empty), UAT6 and UAT8 (error banners) and UAT7 (expired session); database persistence after reload by UAT2–UAT5.
