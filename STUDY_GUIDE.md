# BatchTrace study guide

This guide follows the real dispatch path and calls out the files that enforce the recall rule. Read it alongside the running app and the seeded database.

## Follow a dispatch request

When you click **Try dispatch** for an order, the browser sends `POST /api/orders/{orderId}/dispatch`.

1. **Browser action and API client** — `frontend/src/App.tsx` calls `tryDispatch(order)`, and `frontend/src/api.ts` sends the JSON request.
2. **HTTP boundary** — `src/main/java/com/batchtrace/api/WarehouseController.java` maps the path variable to `WarehouseService.confirmDispatch`.
3. **Transaction and lock order** — `src/main/java/com/batchtrace/service/WarehouseService.java` runs `confirmDispatch` in a Spring transaction. It reads the order's batch ID, then locks that supplier-batch row before locking or changing the order.
4. **Database lock** — `src/main/java/com/batchtrace/repository/SupplierBatchRepository.java` declares `findByIdForUpdate` with `PESSIMISTIC_WRITE`. On PostgreSQL, this is a row-level `SELECT ... FOR UPDATE`, held until the service transaction commits or rolls back.
5. **Recall gate** — after obtaining the lock, `WarehouseService.confirmDispatch` returns idempotently if the order is already shipped; otherwise it rejects a recalled batch or `STOP_DISPATCH` order with HTTP 409. If allowed, it changes only fulfillment status to `SHIPPED` and inserts one `DispatchEvent`.
6. **Response and UI** — `src/main/java/com/batchtrace/api/ApiExceptionHandler.java` turns domain conflicts into a clear JSON error. The dashboard displays that message and refreshes the order table.

The order’s **fulfillment status** (`PACKED` / `SHIPPED`) and **recall classification** (`CLEAR` / `STOP_DISPATCH` / `FOLLOW_UP`) are separate persisted fields on `CustomerOrder`, defined in `src/main/java/com/batchtrace/domain/CustomerOrder.java` and constrained in `src/main/resources/db/migration/V1__warehouse_schema.sql`. The original `batch_id` stays on a shipped order.

## Why the transaction and shared lock matter

Dispatch and recall both lock the *same supplier-batch row* before making their decision. This gives them one PostgreSQL serialization point:

- If recall gets the lock first, it marks the batch recalled and classifies its packed orders as `STOP_DISPATCH`. Dispatch waits for that transaction, then observes the recall and returns a conflict.
- If dispatch gets the lock first, it records the shipment and its event. Recall waits, then sees the committed `SHIPPED` status and classifies that order as `FOLLOW_UP`.
- An order from a different batch uses a different lock row, so an unrelated batch remains dispatchable.

Without a shared row lock, dispatch might read “not recalled” while a concurrent recall is still updating the batch, then commit a shipment after the recall. A transaction makes the state check and its write atomic; the lock makes the competing state transitions observe a consistent order. `src/test/java/com/batchtrace/RecallDispatchConcurrencyTest.java` uses latches to hold the first operation after it acquires the PostgreSQL lock, start the competing operation, and only then release the first. It does not depend on sleeps to choose the winner.

## Try these three exercises

1. **Stock guard:** use **Receive stock** to add five units to a new batch, then assign orders until stock reaches zero. Try one more unit and inspect the HTTP 409 response. Trace the check in `WarehouseService.assignOrder`.
2. **Recall classification:** activate a recall for `BATCH-B-2402` before dispatching `BT-1003`. Observe how its classification changes, then compare the API response with the impact panel.
3. **Idempotency:** dispatch an unaffected packed order twice through `POST /api/orders/{id}/dispatch`. Check `alreadyDispatched` on the second response and verify the database has only one `dispatch_events` row for that order.

## Interview-sized résumé bullet

> Built a Java 21 Spring Boot and PostgreSQL warehouse traceability app with a React dashboard, batch-level recall holds, and separate shipped-order follow-up; packaged the production app successfully and added deterministic Testcontainers scenarios for both recall/dispatch lock orderings.

The production package and TypeScript dashboard build were verified in this environment. The Testcontainers cases compiled but were skipped because Docker is unavailable, so describe their execution as pending until `mvn test` passes with Docker running. A production package build does not replace running the two PostgreSQL-backed race tests.
