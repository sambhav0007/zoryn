# Finance Data Processing and Access Control Backend

This repository contains a small backend I assembled specifically around the assignment brief: finance record management, dashboard summaries, role-based permissions, validation, and durable local storage. The goal was to keep the solution easy to review and easy to run, while still showing clear separation between transport, business rules, and persistence.

## Why this shape

I chose a dependency-light Java 17 implementation so the project can run in constrained environments without asking the reviewer to install a database, framework CLI, or a long dependency chain. The app uses the JDK HTTP server, stores data in JSON files, and keeps the important logic in focused service classes.

## Feature set

- User management with role assignment and active or inactive status
- Finance record CRUD operations
- Record filters for date range, category, and type
- Dashboard summary endpoint with totals, category rollups, recent activity, and monthly trends
- Access control enforced on the backend for viewer, analyst, and admin roles
- Validation with clear JSON error payloads and appropriate HTTP status codes
- File-based persistence that survives restarts
- Seed data so the API can be explored immediately after boot

## Roles and permissions

- `VIEWER`: may read dashboard summary data
- `ANALYST`: may read dashboard summary data and financial records
- `ADMIN`: may manage users and perform full record CRUD

Authentication is intentionally mocked for the assessment. Protected requests use the `X-User-Id` request header.

Seed identities:

- `usr_admin_seed`
- `usr_analyst_seed`
- `usr_viewer_seed`

## Stack

- Java 17
- Built-in `HttpServer`
- Local JSON persistence in `data/`
- Maven file included for project metadata, though the codebase can be built directly with `javac`

## Layout

- `src/main/java/com/zoryn/finance/App.java`: bootstraps the server and environment configuration
- `src/main/java/com/zoryn/finance/http`: request routing, envelopes, and HTTP helpers
- `src/main/java/com/zoryn/finance/auth`: header-based actor resolution and role checks
- `src/main/java/com/zoryn/finance/service`: business logic for users, records, and summaries
- `src/main/java/com/zoryn/finance/store`: JSON-backed persistence
- `src/main/java/com/zoryn/finance/model`: entities and enums
- `src/main/java/com/zoryn/finance/util`: validation, JSON parsing, and ID generation

## Local run

Compile:

```powershell
New-Item -ItemType Directory -Force -Path .\out | Out-Null
$files = Get-ChildItem -Recurse -Filter *.java .\src\main\java | ForEach-Object { $_.FullName }
javac -d .\out $files
```

Start:

```powershell
$env:PORT = '8091'
$env:DATA_DIR = (Resolve-Path '.\data').Path
java -cp .\out com.zoryn.finance.App
```

## API summary

Public routes:

- `GET /`
- `GET /health`

Authenticated helper route:

- `GET /me`

User routes, `ADMIN` only:

- `GET /users`
- `POST /users`
- `GET /users/{id}`
- `PATCH /users/{id}`

Record routes:

- `GET /records` for `ANALYST` and `ADMIN`
- `POST /records` for `ADMIN`
- `GET /records/{id}` for `ANALYST` and `ADMIN`
- `PATCH /records/{id}` for `ADMIN`
- `DELETE /records/{id}` for `ADMIN`

Supported filters on `GET /records`:

- `dateFrom=YYYY-MM-DD`
- `dateTo=YYYY-MM-DD`
- `category=...`
- `type=income|expense`

Dashboard route:

- `GET /dashboard/summary` for all three roles

## Sample payloads

Create a user:

```json
{
  "name": "Nina Shah",
  "email": "nina@example.com",
  "role": "ANALYST",
  "status": "ACTIVE"
}
```

Create a finance record:

```json
{
  "amount": 1250,
  "type": "INCOME",
  "category": "Consulting",
  "date": "2026-04-01",
  "description": "Client invoice"
}
```

## Testing

There are two helper scripts in `scripts/`:

- `smoke-test.ps1`: lightweight quick check
- `integration-test.ps1`: broader end-to-end verification

Run the full test suite with:

```powershell
.\scripts\integration-test.ps1
```

The integration script recompiles the project, boots the API on an isolated port with an isolated `DATA_DIR`, exercises the key endpoints, and then tears everything down.

## Error handling

The API returns JSON errors with these common statuses:

- `400` invalid payload or malformed JSON
- `401` missing or invalid authentication header
- `403` forbidden for the current role
- `404` missing route or missing resource
- `409` duplicate user email

## Assumptions and tradeoffs

- Token auth was intentionally skipped so the submission stays centered on API structure and backend logic.
- JSON files are used instead of a full database to reduce setup time for reviewers.
- The app is synchronous and intentionally small; the emphasis is readability and correctness rather than framework complexity.
- I added `DATA_DIR` support so automated tests can run against disposable storage without mutating the default seed files.

## What was verified

The current version was validated locally by compiling the project and running the end-to-end PowerShell integration suite, including checks for:

- unauthenticated request rejection
- role-based access restrictions
- user creation, duplicate email conflict, and inactive user blocking
- record creation, filtering, update, lookup, and deletion
- dashboard aggregation responses
- validation errors for malformed business inputs
