# Wiremit Transfers Service — Kotlin (Android + Ktor API + PostgreSQL)

First version of Wiremit's USD transfers service built for the **Graduate Trainee (Engineering)** take-home practical.

## Play to Your Strengths — Where I Focused and Why

I chose to focus on **Mobile (Native Kotlin Android App)** paired with a **Kotlin Backend (Ktor + PostgreSQL)** so the entire application stack shares one language and domain model:

- **Mobile (Android — Kotlin, Material 3, MVVM, Retrofit, Coroutines):** A native Android app (`android/`) that connects to the live REST API so users can switch customers, add new customers and recipients, filter transfers by status (`PENDING`, `PAID`, `FAILED`, `CANCELLED`), inspect transfer details, cancel `PENDING` transfers, and create new transfers with an instant client-side fee preview matching the server's rules. The UI follows Material 3 with dark mode support, a per-customer summary card, and per-transfer avatars showing the recipient's initials.
- **Backend & Data (Kotlin Ktor + PostgreSQL):** Clean layered Ktor API (`backend/`) using HikariCP + JDBC on top of a normalized PostgreSQL schema (`schema.sql`) with database-level `CHECK` constraints and composite foreign keys ensuring a recipient belongs to the sending customer.

---

## Project Structure

```text
wiremit-transfers/
├── schema.sql                  # Task 1: PostgreSQL tables, constraints, and indexes
├── seed.sql                    # Task 1: Sample data (4 customers, 5 recipients, 12 transfers)
├── queries.sql                 # Task 1: Operational & reporting SQL queries (a, b, c)
├── docker-compose.yml          # Task 4: Starts PostgreSQL + Kotlin API in one command
├── .env.example                # Task 4: Environment variable template (no real secrets)
├── .github/workflows/ci.yml    # Task 4: CI workflow for SQL, Backend tests, Android build/tests
├── backend/                    # Task 2 & 3: Kotlin Ktor API + FeeCalculator + JUnit 5 tests
│   ├── Dockerfile
│   └── src/
└── android/                    # Mobile: Native Kotlin Android app + JUnit 4 tests
    └── app/src/
```

---

## Prerequisites

- **Docker & Docker Compose** (to start the PostgreSQL database and Ktor API in one command)
- **Android Studio** (or Android SDK + JDK 21) to build and run the Android app on an Android Emulator or physical Android device

---

## Quick Start (Backend + PostgreSQL via Docker)

1. Copy the example environment file (optional — `docker-compose.yml` also provides matching local dev defaults):

   ```bash
   cp .env.example .env
   ```

2. Start PostgreSQL (automatically loading `schema.sql` and `seed.sql`) and the Kotlin Ktor API:

   ```bash
   docker compose up --build
   ```

3. Verify the API is healthy:

   ```bash
   curl http://localhost:8080/health
   # {"status":"ok"}
   ```

4. Run the three Task 1 SQL queries against the running PostgreSQL container:

   ```bash
   docker exec -i wiremit-postgres psql -U wiremit -d wiremit_transfers -f - < queries.sql
   ```

---

## Local Development — Windows PowerShell (PostgreSQL already installed)

If you already have PostgreSQL 16 running locally (or prefer to run the API via Gradle for faster iteration), you can bypass Docker entirely.

### Prerequisites

- **Java 17** (Android Studio's bundled JDK works)
- **PostgreSQL 16** running on `localhost:5432`
- A `wiremit_transfers` database owned by user `wiremit`

If you need to create the database for the first time:

```powershell
psql -U postgres -c "CREATE USER wiremit WITH PASSWORD 'wiremit_local_dev_password';"
psql -U postgres -c "CREATE DATABASE wiremit_transfers OWNER wiremit;"

# Apply schema + seed (from the repository root)
$env:PGPASSWORD = "wiremit_local_dev_password"
psql -U wiremit -h localhost -d wiremit_transfers -f schema.sql
psql -U wiremit -h localhost -d wiremit_transfers -f seed.sql
```

### Connect to the database and start the API

Open PowerShell, **set the repository root once**(adjust to your actual path):

```powershell
$repo = "C:\Users\GFL\Documents\My Documents\WENZHOU UNIVERSITY\Job Applications\IT\IT Graduate Trainee\wiremit IT Graduate Trainee Job Application\Tasks\wiremit-transfers"
```

Then every time you want to run the backend, use this block:

```powershell
Set-Location "$repo\backend"

$env:JAVA_HOME   = "C:\Program Files\Android\Android Studio\jbr"
$env:DB_HOST     = "localhost"
$env:DB_PORT     = "5432"
$env:DB_NAME     = "wiremit_transfers"
$env:DB_USER     = "wiremit"
$env:DB_PASSWORD = "wiremit_local_dev_password"
$env:PORT        = "8080"

.\gradlew.bat clean run
```

**What each variable does:**

| Variable | Purpose | Default if unset |
|---|---|---|
| `JAVA_HOME` | Points Gradle at a JDK 17 | must be set |
| `DB_HOST` | PostgreSQL hostname | `localhost` |
| `DB_PORT` | PostgreSQL port | `5432` |
| `DB_NAME` | Database name | `wiremit_transfers` |
| `DB_USER` | Database user | `wiremit` |
| `DB_PASSWORD` | Database password | `wiremit_local_dev_password` |
| `PORT` | API HTTP port | `8080` |

Alternatively, set `DATABASE_URL=jdbc:postgresql://host:port/db` and skip the `DB_*` variables.

Wait for:

```
INFO  Application - Responding at http://0.0.0.0:8080
```

**Verify** (new PowerShell window):

```powershell
Invoke-RestMethod http://localhost:8080/health
# status: ok

Invoke-RestMethod http://localhost:8080/customers
# 4 customer objects from seed.sql
```

> **Why `clean run` and not just `run`?** If you've changed any Kotlin source, `clean` ensures stale classes aren't served. On first run it also downloads Gradle + dependencies, so expect ~1–2 minutes.

---

## Running the Android App

1. Make sure the backend is running (`http://localhost:8080` — either via Docker or via the PowerShell block above).
2. Open the `android/` folder in **Android Studio** and let Gradle sync.
3. Run the `app` configuration on an **Android Emulator** (API 24+).
   - By default, the app points to `http://10.0.2.2:8080/`, which routes from the Android Emulator to `localhost:8080` on your host machine.
   - If running on a **physical Android phone**, tap **Server** in the top-right toolbar and enter your computer's local Wi-Fi IP (e.g., `http://192.168.1.50:8080/`).

From the command line (optional):

```powershell
Set-Location "$repo\android"
.\gradlew.bat clean assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

> **Note:** `android:usesCleartextTraffic="true"` is enabled in `AndroidManifest.xml` solely for local HTTP development against the Docker container. Production builds should use HTTPS.

---

## Running the Tests

### Backend Tests (Fee Calculation + All API Endpoints)

```bash
cd backend
./gradlew test          # Linux/macOS
.\gradlew.bat test      # Windows
```

Or in PowerShell with `JAVA_HOME` set as above:

```powershell
Set-Location "$repo\backend"
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat test
```

**Coverage:**

- **`FeeCalculatorTest`** — all five cases from the brief, boundary values (10.00, 1000.00), rounding edge (66.67 → 2.00, 67.00 → 2.01), rejection of `<10` / `>1000` / `>2` decimal places.
- **`TransferApiTest`** — every endpoint, every failure mode (400 for each validation rule, 404 for missing resources, 409 for state conflicts), status-filter behaviour, list ordering, plus the customer-creation and recipient-creation endpoints.

Tests use **H2 in PostgreSQL-compatibility mode** — no Docker required to run them.

### Verify the SQL against real PostgreSQL

The CI workflow runs `schema.sql`, `seed.sql`, and `queries.sql` against **real PostgreSQL 16** with `ON_ERROR_STOP=1`, so syntax errors and constraint violations fail the build. To reproduce locally:

```powershell
$env:PGPASSWORD = "wiremit_local_dev_password"
psql -U wiremit -h localhost -d wiremit_transfers -v ON_ERROR_STOP=1 -f schema.sql
psql -U wiremit -h localhost -d wiremit_transfers -v ON_ERROR_STOP=1 -f seed.sql
psql -U wiremit -h localhost -d wiremit_transfers -v ON_ERROR_STOP=1 -f queries.sql
```

### Android Unit Tests & Debug APK Build

```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```

---

## Task 2: Fee Calculation Fixes

The original Python snippet had four issues:

1. **Wrong rate:** Used `0.3` (30%) instead of `0.03` (3%).
2. **Comparison instead of assignment:** `fee == 2` never updated `fee` when it was below `$2.00`.
3. **Whole-dollar rounding:** `round(fee)` rounded to 0 decimal places instead of 2 decimal places (`$0.01` precision).
4. **Floating-point arithmetic & missing range check:** Binary floats can introduce rounding drift for currency, and amounts outside `$10.00`–`$1,000.00` were not rejected.

In `FeeCalculator.kt` (used by both the backend API and Android live preview), fees are calculated using `BigDecimal` with `RoundingMode.HALF_UP` to 2 decimal places and a `$2.00` minimum.

---

## API Endpoints

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/health` | Returns `{"status": "ok"}` (200) or `{"status": "error"}` (503) if DB is unreachable |
| `POST` | `/transfers` | Validates `customerId`, `recipientId`, `amount` (10–1,000), computes fee & total, creates `PENDING` transfer (201) or returns `400` |
| `GET` | `/transfers/{id}` | Returns a single transfer (200) or `404` |
| `PATCH` | `/transfers/{id}/cancel` | Cancels a `PENDING` transfer (200) or returns `409` if not `PENDING` (`404` if missing) |
| `GET` | `/customers/{id}/transfers` | Lists a customer's transfers newest first; supports optional `?status=` filter |
| `GET` | `/customers` | *(Helper for Android UI)* Lists customers |
| `POST` | `/customers` | *(Helper for Android UI)* Creates a customer — returns `201` on success, `400` for invalid input, `409` if email already exists |
| `GET` | `/customers/{id}/recipients` | *(Helper for Android UI)* Lists a customer's saved recipients |
| `POST` | `/customers/{id}/recipients` | *(Helper for Android UI)* Adds a recipient to a customer — returns `201`, `400` for invalid input, `404` if customer not found |

**Business rules (enforced server-side):**

- Amount ∈ [10.00, 1000.00] USD, at most 2 decimal places
- Fee = `max(3% × amount, 2.00)`, rounded half-up to the cent
- Total = amount + fee
- Only `PENDING` transfers can be cancelled (atomic `UPDATE ... WHERE status='PENDING'`)
- A recipient must belong to the sending customer (API **and** composite FK)

**Example requests:**

```bash
# Create a transfer
curl -X POST http://localhost:8080/transfers \
  -H "Content-Type: application/json" \
  -d '{"customerId":1,"recipientId":1,"amount":100.00}'

# Invalid amount — 400 with clear message
curl -X POST http://localhost:8080/transfers \
  -H "Content-Type: application/json" \
  -d '{"customerId":1,"recipientId":1,"amount":5.00}'
# {"error":"Amount must be between 10.00 and 1000.00 USD"}

# Cancel a PENDING transfer
curl -X PATCH http://localhost:8080/transfers/13/cancel

# Cancel the same transfer again — 409
curl -X PATCH http://localhost:8080/transfers/13/cancel
# {"error":"Transfer 13 cannot be cancelled because its status is CANCELLED"}

# Filter customer transfers by status
curl "http://localhost:8080/customers/1/transfers?status=PAID"

# Add a new customer
curl -X POST http://localhost:8080/customers \
  -H "Content-Type: application/json" \
  -d '{"fullName":"Tanaka Zhou","email":"tanaka@example.com","phone":"+263771111111"}'

# Add a recipient to that customer
curl -X POST http://localhost:8080/customers/5/recipients \
  -H "Content-Type: application/json" \
  -d '{"fullName":"Grace Lee","phoneOrAccount":"+26377888888","country":"Zimbabwe"}'
```

---

## Assumptions & Design Decisions

- **Monetary precision:** Stored as `NUMERIC(10, 2)` in PostgreSQL and processed with `BigDecimal` in Kotlin to avoid floating-point errors.
- **Database integrity:** A composite unique constraint `UNIQUE (id, customer_id)` on `recipients` plus a composite foreign key on `transfers(recipient_id, customer_id)` enforces recipient ownership at the database level in addition to API validation. This makes it structurally impossible for the DB to accept a transfer whose recipient belongs to a different customer — even if the API is bypassed.
- **Monthly totals (`queries.sql` query b):** Aggregates all transfers created in the current calendar month ordered by `total_amount DESC, total_fees DESC` (documented in SQL comments if filtering strictly to `PAID` transfers is preferred).
- **Concurrency on cancel:** `PATCH /transfers/{id}/cancel` uses an atomic `UPDATE transfers SET status = 'CANCELLED' WHERE id = ? AND status = 'PENDING'` so two concurrent cancel requests cannot both succeed.
- **Client-side fee preview mirrors the server, but the server is the source of truth.** `FeeCalculator` exists in both `backend/` and `android/` so the UI preview matches exactly. Any disagreement is resolved by the server — the Android preview is a UX nicety, not a business rule.

---

## What I Did Not Finish

Everything the brief explicitly requires is complete and tested. Here is what I chose not to build, and why:

- **PENDING → PAID/FAILED transitions.** The brief stops at creation with `PENDING`
  status, so I didn't build a payment processor. In production this would be a worker
  polling the payment gateway and updating `transfers.status` — the atomic-cancel
  pattern (`UPDATE ... WHERE status = 'PENDING'`) is already in place, so a similar
  guarded UPDATE would handle the transition safely.

- **Idempotency keys on `POST /transfers`.** A retry currently creates a second transfer. An `Idempotency-Key` header plus a short-lived dedup table would close this.

- **Authentication / authorization.** The API is currently open; production needs per-customer auth (JWT or API key). The composite FK already prevents the most dangerous class of "wrong recipient" bugs, but doesn't prevent unauthorized reads.

- **Database migrations.** I apply `schema.sql` via Docker's init scripts. A proper tool (Flyway or Liquibase) would version-control schema changes across environments.

- **Pagination on `GET /customers/{id}/transfers`.** Returns all rows for now.

- **Android instrumentation tests.** ViewModel + repository are unit-tested; UI is not.

- **Structured logging / request IDs.** `CallLogging` is enabled but output is plain text.

---

## What I Would Do Next

1. **PENDING → PAID/FAILED worker** — a background job that polls the payment gateway and flips status using the same guarded-UPDATE pattern as cancellation.
2. **Idempotency keys** on `POST /transfers` (`Idempotency-Key` header) so mobile retries on flaky networks never create duplicate transfers.
3. **Authentication & authorization** (JWT / OAuth2) so customers can only view and initiate transfers for their own accounts, plus HTTPS/TLS enforcement in the Android app.
4. **Database migrations** with Flyway or Liquibase instead of static init scripts for production schema evolution.
5. **Instrumented UI tests** (Espresso / Compose UI tests) and Testcontainers in CI for end-to-end PostgreSQL integration tests in addition to H2.
6. **Pagination** on list endpoints for customers with long histories.
7. **OpenAPI spec** generated from the Ktor routes, with contract tests.

---

## CI

Every push to `main` / `master` (and every pull request) runs three jobs on GitHub Actions:

1. **Backend tests** — spins up a PostgreSQL 16 service container, loads `schema.sql` + `seed.sql` + `queries.sql` against it with `ON_ERROR_STOP=1`, then runs `./gradlew test` in `backend/`.
2. **PostgreSQL SQL check** — same service container, proves the schema, seed, and queries are valid against the real database engine (not just H2).
3. **Android** — `./gradlew testDebugUnitTest assembleDebug` to prove the client compiles and its unit tests pass.

