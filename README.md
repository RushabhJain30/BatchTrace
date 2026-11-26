# BatchTrace

BatchTrace is a small warehouse traceability demo. It follows supplier-batch stock into packed orders, blocks dispatch after a supplier recall, and separates shipped orders that need follow-up from packed orders that must stay put.

The demo data is synthetic: one warehouse, one bracelet SKU, two supplier batches, and three orders.

## Run it on Windows

Requirements: Docker Desktop with the Linux container engine enabled, and Docker Compose v2. The database, backend, and dashboard start together; no local Java or Node install is needed for the demo.

In PowerShell, from the project folder:

```powershell
Set-Location D:\BatchTrace
docker compose up --build
```

Wait for the `app` service to finish starting, then open <http://localhost:8080>. Compose stores PostgreSQL data in a named volume, so stopping and restarting preserves the demo state. To reset the seeded scenario:

```powershell
docker compose down -v
docker compose up --build
```

`down -v` removes the local demo database volume and resets its data.

The app listens on port 8080 and PostgreSQL stays on the Compose network. For local Java development, use Java 21 and Maven 3.9+ with a PostgreSQL database matching the defaults in `src/main/resources/application.properties`. The Maven build installs its pinned Node runtime and builds the React dashboard into the Spring Boot jar:

```powershell
mvn test
mvn package
java -jar target\batchtrace-1.0.0.jar
```

For integration tests, Docker must be running because Testcontainers starts a real PostgreSQL 16 container. The tests are skipped when Docker is unavailable.

## Architecture

```text
Browser (React + TypeScript)
       │ same-origin JSON / static assets
       ▼
Spring Boot REST controllers ── service transactions
       │                            │
       │                            ├─ pessimistic row lock on supplier batch
       ▼                            ▼
   Flyway schema  ◄──────────── PostgreSQL
   + synthetic seed           orders / stock / recalls / events
```

The browser uses Spring Boot for both the compiled static dashboard and `/api/**`. Flyway owns the schema and sample data. JPA repositories provide the PostgreSQL row lock used by both recall activation and dispatch confirmation.

## Two-minute demo

1. Open <http://localhost:8080>. The table has `BT-1001` shipped from `BATCH-A-2401`, `BT-1002` packed from the same batch, and `BT-1003` packed from `BATCH-B-2402`.
2. Click **Open recall** on `BATCH-A-2401`. The recall panel should list `BT-1001` under **Follow up** and `BT-1002` under **Stopped before dispatch**.
3. Click **Try dispatch** for `BT-1002`. The API responds with a clear recall conflict; its state remains packed.
4. Click **Try dispatch** for `BT-1003`. It ships successfully because its supplier batch is unaffected.
5. Click **Refresh**. `BT-1003` is now shipped; the recalled batch's two orders retain their separate follow-up and stop-dispatch classifications.

Use the **Receive stock** and **Pack an order** panels to try the other workflow endpoints. Invalid stock, repeated order numbers, recalled inventory, and duplicate dispatches are validated by the backend.

## API at a glance

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/dashboard` | Batches, orders, and warehouse overview |
| `GET` | `/api/batches` | List supplier batches and available stock |
| `POST` | `/api/batches/receipts` | Receive units into a supplier batch |
| `GET` | `/api/orders` | List orders and dispatch/recall classifications |
| `POST` | `/api/orders` | Assign stock from one batch to a packed order |
| `POST` | `/api/orders/{id}/dispatch` | Confirm dispatch (idempotent for shipped orders) |
| `POST` | `/api/recalls` | Activate a recall for a supplier batch |
| `GET` | `/api/recalls/{id}` | View recall impact |
| `GET` | `/api/recalls/batch/{batchCode}` | Find an active recall by batch code |

Validation errors return HTTP 400. Invalid state transitions and stock conflicts return HTTP 409 with a JSON `code`, `message`, and `timestamp`.

## Project map

- `src/main/resources/db/migration` — schema and seeded workflow
- `src/main/java/com/batchtrace/service` — inventory, dispatch, and recall transactions
- `src/main/java/com/batchtrace/repository/SupplierBatchRepository.java` — PostgreSQL `PESSIMISTIC_WRITE` batch lock
- `src/test/java/com/batchtrace/RecallDispatchConcurrencyTest.java` — PostgreSQL/Testcontainers scenarios for both lock orderings
- `frontend/src/App.tsx` — warehouse console and working actions
