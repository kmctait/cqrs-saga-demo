# CQRS Pattern Demo (Java / Spring Boot)

A self-contained Java application that demonstrates the
[Azure Architecture Center: CQRS design pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/cqrs)
using an e-commerce order domain. The write side is event-sourced; the read side is a
set of independently shaped materialized views fed by an asynchronous projection.

The demo is intentionally in-memory and single-process so it starts with one command, but it
keeps the important boundaries real:

- **Commands** go through a command bus to an `Order` aggregate. They never return query data.
- **Events** are appended to an event store with optimistic concurrency and are the single
  source of truth.
- **Queries** read only from the projection. There is no repository call or domain logic on the
  query path.
- **The projection is asynchronous**, so after a command the read model can briefly lag behind
  the write model. The dashboard makes that eventual consistency visible.

Spring Boot 3.2 · Java 21 · no database or broker required.

---

## The pattern in one minute

| Concept | In this demo |
|---|---|
| **Command** | `PlaceOrder`, `ConfirmOrder`, `ShipOrder`, `CompleteOrder`, `CancelOrder` |
| **Write model** | Event-sourced `Order` aggregate with business rules and version checks |
| **Event store** | Append-only stream per order plus a global ordered log |
| **Read models** | Orders by id, orders by customer, and aggregate statistics |
| **Projection** | Async event handler that updates the materialized views |
| **Query** | Read-only endpoints returning DTOs from the views |
| **Eventual consistency** | Configurable projection delay, pause/resume, pending-event counter |
| **Rebuild** | Replay every stored event to regenerate the read models |

A command expresses intent ("ship this order"), not a data update. The write model decides
whether the intent is legal and records the resulting facts. The read side never makes that
decision; it only presents a convenient projection of the facts it has consumed.

---

## Architecture

```mermaid
flowchart LR
    UI["Dashboard<br/>http://localhost:8094"] --> CMD["Command endpoints<br/>/api/commands/*"]
    UI --> QRY["Query endpoints<br/>/api/queries/*"]

    CMD --> BUS["CommandBus"]
    BUS --> HANDLER["OrderCommandHandler"]
    HANDLER --> AGG["Order aggregate<br/>business rules"]
    AGG --> STORE[("Write model<br/>InMemoryEventStore")]

    STORE -->|events| PROJ["OrderProjection<br/>asynchronous consumer"]
    PROJ --> VIEWS[("Read models<br/>orders by id<br/>orders by customer")]
    QRY --> VIEWS

    STORE -. diagnostics .-> EVENTS["/api/write/events"]
    STORE -. replay .-> PROJ
```

In production the event store and read model would usually be separate databases, with a
durable broker or transactional outbox between them. This demo keeps those responsibilities
split in code while running everything in one JVM.

---

## Write side: event-sourced orders

The [`Order`](src/main/java/com/example/cqrs/domain/order/Order.java) aggregate has a small,
explicit state machine:

```
PENDING ──confirm──▶ CONFIRMED ──ship──▶ SHIPPED ──complete──▶ COMPLETED
   │                     │
   └────cancel───────────┴──▶ CANCELLED
```

Rules are enforced by the aggregate, not by the UI:

- An order needs a customer and at least one line item.
- Only a pending order can be confirmed.
- Only a confirmed order can be shipped, and shipping requires a tracking number.
- Only a shipped order can be completed.
- A shipped or completed order cannot be cancelled.
- Two writers cannot append to the same stream version.

Each command is handled by loading the aggregate, invoking one business method, and saving the
new events. The repository appends with the expected stream version, so a stale writer gets an
`OptimisticConcurrencyException` (HTTP `409`).

The event store also keeps a global ordered log, which powers the dashboard event stream and
the read-model rebuild.

---

## Read side: projections and queries

The projection is a separate component:

- It subscribes to the event bus and queues events.
- A dedicated worker applies each event to the read model after a configurable delay.
- Applied event ids are tracked, so duplicate delivery is harmless (idempotent consumer).
- Queries read only from the resulting views.

There are two distinct materialized views:

1. **Orders by id** — full denormalized rows for the order table and single-order lookup.
2. **Orders by customer** — a customer index with order count and lifetime value.

They answer different questions, which is the point of separating read models rather than
sharing one write-shaped representation.

### Eventual consistency in the demo

`cqrs.projection-delay-ms` adds artificial latency per event (default `250`). After a command,
the order list may not show the change immediately. The dashboard shows:
`processed / stored events`, `pending events`, and a `Caught up` / `Catching up` / `Paused` badge.

Pausing the projection stops the worker between events. Commands still succeed on the write
side, but queries stay stale until the projection resumes. This is the same trade-off described
in the article, made visible instead of hidden.

### Rebuilding the view

Because events are the source of truth, the read model is disposable. `Rebuild view` clears the
projection and replays the complete event log. The resulting view must be identical to the
original.

---

## Quick start

Requirements: **JDK 21** and **curl** (used by the script for its health check). The Gradle
wrapper is included.

```bash
cd cqrs-saga-demo
./run-demo.sh
```

The script builds the jar, starts it on port **8094**, waits for `/actuator/health`, and prints
the dashboard URL. Open:

**http://localhost:8094**

Press `Ctrl+C` to stop. Logs go to `logs/app.log`.

### Manual start

```bash
./gradlew build
java -jar build/libs/cqrs-saga-demo.jar
```

To make the read side catch up instantly while developing:

```bash
java -jar build/libs/cqrs-saga-demo.jar --cqrs.projection-delay-ms=0
```

The application seeds one sample order in each state on startup. Disable that with:

```bash
java -jar build/libs/cqrs-saga-demo.jar --cqrs.seed-on-startup=false
```

---

## What to try

1. **Watch the read-model lag.** Place an order and watch the pending-event counter before the
   new row appears in the table.
2. **Pause the projection.** Click `Pause`, place an order, then filter or refresh the order
   table. The command is accepted and visible in Recent commands / Event stream, but the query
   side does not show the order yet. Click `Resume` and watch it appear.
3. **Run `Observe eventual consistency`.** The scenario pauses the projection, places an order,
   records the stale read, resumes, and reports both observations.
4. **Run `Two writers race`.** The scenario loads the same version twice and shows the event
   store rejecting the second write.
5. **Run `Rebuild a materialized view`.** Compare the read model before and after replaying the
   event log.
6. **Try an illegal transition.** Ship a pending order from the API or dashboard. The aggregate
   rejects it with `409 Conflict`, and the rejection appears in Recent commands.

### curl examples

```bash
# Place an order
curl -s -X POST http://localhost:8094/api/commands/orders \
  -H 'Content-Type: application/json' \
  -d '{
        "customerId": "C-3001",
        "customerName": "Ada Lovelace",
        "lines": [
          {"sku": "KB-01", "description": "Mechanical keyboard", "quantity": 1, "unitPrice": 89.50}
        ]
      }' | python3 -m json.tool

# Read the projected order (use the aggregateId from the command response)
curl -s http://localhost:8094/api/queries/orders/<order-id> | python3 -m json.tool

# Send lifecycle commands
curl -s -X POST http://localhost:8094/api/commands/orders/<order-id>/confirm
curl -s -X POST http://localhost:8094/api/commands/orders/<order-id>/ship \
  -H 'Content-Type: application/json' -d '{"trackingNumber":"TRK-123"}'
curl -s -X POST http://localhost:8094/api/commands/orders/<order-id>/complete

# Read models and stats
curl -s http://localhost:8094/api/queries/orders | python3 -m json.tool
curl -s http://localhost:8094/api/queries/customers/C-3001/orders | python3 -m json.tool
curl -s http://localhost:8094/api/queries/stats | python3 -m json.tool
curl -s http://localhost:8094/api/queries/read-model | python3 -m json.tool

# Projection controls and one-click scenarios
curl -s -X POST http://localhost:8094/api/admin/read-model/pause
curl -s -X POST http://localhost:8094/api/admin/read-model/resume
curl -s -X POST http://localhost:8094/api/admin/read-model/rebuild
curl -s -X POST http://localhost:8094/api/demo/scenarios/stale-read | python3 -m json.tool

# Write-side diagnostics
curl -s http://localhost:8094/api/write/events | python3 -m json.tool
curl -s http://localhost:8094/api/write/commands | python3 -m json.tool

# Clear everything
curl -s -X POST http://localhost:8094/api/admin/reset
```

A ready-to-run IntelliJ HTTP Client file is included at [`requests.http`](requests.http).

---

## API

### Commands (write side)

| Endpoint | Description |
|---|---|
| `POST /api/commands/orders` | Place an order |
| `POST /api/commands/orders/{id}/confirm` | Confirm a pending order |
| `POST /api/commands/orders/{id}/ship` | Ship a confirmed order; body may include `trackingNumber` |
| `POST /api/commands/orders/{id}/complete` | Complete a shipped order |
| `POST /api/commands/orders/{id}/cancel` | Cancel before shipping; body may include `reason` |

Commands return an acknowledgement, not the projected entity:

```json
{
  "commandId": "…",
  "commandType": "PlaceOrder",
  "aggregateId": "…",
  "accepted": true,
  "durationMs": 1,
  "occurredAt": "…",
  "message": "Accepted by the write model"
}
```

### Queries (read side)

| Endpoint | Description |
|---|---|
| `GET /api/queries/orders?status=&customerId=` | List projected orders |
| `GET /api/queries/orders/{id}` | One projected order, or `404` while not projected |
| `GET /api/queries/customers/{customerId}/orders` | Customer-indexed materialized view |
| `GET /api/queries/stats` | Counts, revenue, customers, items |
| `GET /api/queries/read-model` | Projection status, processed/pending events |

### Diagnostics and controls

| Endpoint | Description |
|---|---|
| `GET /api/write/events?limit=50` | Global event stream, newest first |
| `GET /api/write/orders/{id}/events` | Stored event history for one aggregate |
| `GET /api/write/commands?limit=50` | Command log, including rejected commands |
| `POST /api/admin/read-model/pause` | Pause the projection |
| `POST /api/admin/read-model/resume` | Resume the projection |
| `POST /api/admin/read-model/rebuild` | Replay the event store into fresh views |
| `POST /api/admin/reset` | Clear the event store, views, and command log |
| `GET /api/demo/scenarios` | Scenario catalogue |
| `POST /api/demo/scenarios/{id}` | Run one scenario |
| `POST /api/demo/seed` | Add another set of sample orders |

### Demo scenarios

| Id | What it shows |
|---|---|
| `full-lifecycle` | Place → confirm → ship → complete, read back from the view |
| `cancellation` | Confirmed order cancelled before shipping |
| `stale-read` | Command accepted while the projection is paused; stale then fresh read |
| `optimistic-conflict` | Stale writer rejected by event-store version check |
| `rebuild-read-model` | Replay all events and compare the regenerated view |

---

## Configuration

Defaults live in [`src/main/resources/application.yml`](src/main/resources/application.yml):

| Property | Default | Meaning |
|---|---|---|
| `server.port` | `8094` | HTTP port |
| `cqrs.projection-delay-ms` | `250` | Artificial delay per event in the projection |
| `cqrs.seed-on-startup` | `true` | Create sample orders if the event store is empty |

Tests set the delay to `0` and disable seeding in
[`src/test/resources/application.yml`](src/test/resources/application.yml).

---

## Tests

```bash
./gradlew test
```

Included tests:

- `OrderAggregateTest` — initial state, lifecycle rules, cancellation after shipping, validation.
- `OptimisticConcurrencyTest` — stale writer is rejected and the first write survives.
- `CqrsApiIntegrationTest` — command acknowledgement, eventual read, full lifecycle, invalid
  transition, `404` before projection, paused projection, rebuild, reset, scenario execution,
  and the customer-indexed view.

---

## Project structure

```
cqrs-saga-demo/
├── build.gradle
├── settings.gradle
├── gradlew, gradlew.bat
├── run-demo.sh                     # build + start on :8094 + health check
├── requests.http                   # IntelliJ HTTP Client examples
└── src/
    ├── main/
    │   ├── java/com/example/cqrs/
    │   │   ├── CqrsDemoApplication.java
    │   │   ├── config/             # Spring wiring, configuration properties
    │   │   ├── core/               # reusable event-sourced CQRS primitives
    │   │   ├── domain/order/       # aggregate, events, commands, status
    │   │   ├── write/              # command handler, bus, gateway, command log
    │   │   ├── read/               # materialized views and async projection
    │   │   ├── query/              # read-only query service
    │   │   ├── demo/               # scenarios and admin controls
    │   │   ├── model/              # API DTOs and view models
    │   │   └── web/                # command, query, diagnostics controllers
    │   └── resources/
    │       ├── application.yml
    │       └── static/index.html   # dashboard
    └── test/java/com/example/cqrs/
```

---

## Mapping to the Microsoft article

| Article guidance | Where it appears in this demo |
|---|---|
| Separate commands from queries | `/api/commands/*` versus `/api/queries/*`; separate handlers and services |
| Commands represent business tasks | `PlaceOrder`, `ConfirmOrder`, `ShipOrder`, `CompleteOrder`, `CancelOrder` |
| Queries return DTOs with no domain logic | `OrderView`, `CustomerOrdersView`, `OrderStats`; `OrderQueryService` |
| Separate read and write models | Event-sourced aggregate versus projection-owned materialized views |
| Independent storage/schema | Different in-memory structures; no shared entity model |
| Combine CQRS with Event Sourcing | Write model is the event store; views are rebuilt from events |
| Eventual consistency | Async projection with delay, pending counter, pause/resume |
| Materialized views can be regenerated | `POST /api/admin/read-model/rebuild` replays the event log |
| Read models can be optimized independently | Full order view plus customer-indexed view |
| Messaging may duplicate or fail | Idempotent projection keyed by event id; event bus isolates consumer failures |
| Performance and scalability | Read side can be scaled/rebuilt without changing the write model |

---

## Production caveats

This demo is deliberately in-memory, single-instance, and synchronous at the HTTP boundary.
Before using the ideas for real:

- **Persist the event store.** Use a database, EventStoreDB, or Kafka with per-stream versioning
  and durable ordering.
- **Use a durable broker or outbox** between the write model and projections. The in-process
  event bus cannot survive a crash.
- **Make projections idempotent.** At-least-once delivery means duplicates; this demo tracks
  event ids as a simple example.
- **Handle poison messages and retries.** A projection that repeatedly fails must not block the
  whole read side forever; define retry, dead-letter, and replay procedures.
- **Know your consistency contract.** Decide which reads require read-your-writes behavior.
  Options include waiting for a projection checkpoint, returning the accepted command id, or
  reading the write model for that specific screen.
- **Snapshot long streams** if aggregates accumulate many events, and archive old events with a
  replay strategy for rebuilding views.
- **Secure the two sides independently.** Commands and queries often need different permissions;
  CQRS makes that separation explicit.
- **Monitor projection lag** and alert when it grows. The status endpoint here is a minimal
  version of that operational signal.
- **Version events before you need to.** Historical events must remain replayable as the read
  model evolves.
