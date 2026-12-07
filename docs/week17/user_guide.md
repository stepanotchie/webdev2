# Pet Clinic – User Guide (Week 17 / F5 Release)

**Application:** Pet Clinic (WEBDEV2 / INFOMAN1 Final Project)  
**URL:** `http://localhost:8080/` (same-origin vanilla JS UI served by Spring Boot)

---

## 1. Signing In and Roles

1. Open the application URL. You will see the **Sign in** screen (`Username`, `Password`, **Sign in**). Clinic records remain hidden until you authenticate.
2. Enter your staff username and password:
   - Wrong username, wrong password, or disabled account shows `"Invalid username or password."` (`401`).
   - Idle sessions time out after **30 minutes**. If your session expires or you sign out in another tab, your next action shows `"Your session has expired. Please sign in again."` and returns you to the sign-in screen.
3. Click **Sign out** in the top-right user bar at any time to end your session immediately (`204`).

### Staff Roles

| Role | Example fictional account | What you can see and do |
|---|---|---|
| **Reader** | `clinic.reader` | View **Pets**, **Owners**, and **Vaccines** tabs; filter, sort, paginate, look up by ID, and open **Details** (including vaccination history). Write controls are hidden and rejected by the server (`403`). |
| **Manager** | `clinic.manager` | Everything a Reader can do, plus **Add pet**, **Edit**, **Delete**, **Add owner**, and the **Vaccinate** tab. |

---

## 2. Screens and Supported Workflows

### A. Pets Tab
- **List, Filter & Sort:** Displays 5 pets per page. Filter by **Species** (case-insensitive, e.g. `Dog`) and sort by `ID`, `Name`, `Species`, or `Microchip` (`Ascending`/`Descending`), then press **Apply** (or **Clear** to reset). If no rows match, an empty-state banner appears.
- **Look up & Details:** Enter a positive whole number in **Look up by ID** and click **Show pet**, or click **Details** on any row to open the **Pet details** popup showing owner contact info and chronological vaccination history.
- **Create / Edit Pet (`MANAGER`):** Click **Add pet** (or **Edit** on a row).
  - **Validation rules:** Name (2–100 trimmed characters), Species (1–50 characters), Microchip number (unique, 1–50 characters), Owner (must choose an existing owner), Contact email (optional, valid email up to 100 characters; leaving it blank clears it to `null`).
  - If validation fails, red messages appear under each invalid field and your typed values stay in the form. Duplicate microchip returns `409 Conflict` without closing the form.
- **Delete Pet (`MANAGER`):** Click **Delete**, then confirm in the dialog (**Cancel** receives initial focus for safety).
  - **Medical history policy:** Pets with 1 or more vaccination records **cannot** be deleted (`409` error banner); only pets with zero vaccination records are removed (`204`).

### B. Owners Tab
- Lists registered pet owners (5 per page, sorted by username).
- **Add / Edit Owner (`MANAGER`):** Username (unique, 3–50 characters), Email (required, valid email up to 100 characters).
- **Delete Owner Policy (`MANAGER`):** An owner who still owns 1 or more pets **cannot** be deleted (`409` banner). Move or delete their pets first.

### C. Vaccines Tab
- Read-only view of available vaccines and remaining `Doses in stock` (e.g. `0 (out of stock)` for depleted items). Stock changes only through the **Vaccinate** workflow.

### D. Vaccinate Tab (`MANAGER` only)
- Select a **Pet**, select a **Vaccine**, and optionally choose a **Date given** (defaults to today; future dates are rejected).
- Click **Record vaccination**: one request records the dose (the server assigns the next dose number) and decrements vaccine stock by `1` in a single atomic transaction (`201`).
- If the chosen vaccine has `0` doses left, the server returns `409 Conflict` (`"Vaccine '...' is out of stock. No vaccination was recorded."`) and leaves stock and history untouched.

---

## 3. Keyboard Navigation & Mobile View

- **Tab bar:** Use `Tab` to move to the tabs, and **`ArrowLeft`**, **`ArrowRight`**, **`Home`**, or **`End`** to switch between visible tabs.
- **Dialogs:** Press **`Esc`** (or **Close** / **Cancel**) to dismiss popups.
- **Small screens:** Tabs and form grids wrap cleanly down to `375px` mobile widths without horizontal page overflow.
