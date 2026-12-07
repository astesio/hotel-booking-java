# Hotel booking API (Java 21 + Spring Boot 3.5)

A small booking service focused on the parts that break in production: duplicate requests,
two guests racing for the last room, and publishing events without losing them.

Guia em português: [README.pt-BR.md](README.pt-BR.md)

## Start the API

Requirements: JDK 21 and Docker. Maven is not needed (`./mvnw` downloads it).

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21   # macOS + Homebrew; adjust to your JDK 21
docker compose up -d --wait                     # Postgres on localhost:5433
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

| What | Where |
|---|---|
| API | http://localhost:8089 |
| Swagger UI | http://localhost:8089/swagger-ui.html |
| Health | http://localhost:8089/actuator/health |
| Database | `localhost:5433`, database, user and password `hotel` |

Stop the API with `Ctrl+C` and the database with `docker compose stop`.
`docker compose down -v` also **deletes the data**; the next start recreates the tables and the demo hotel.

## Debug

Start the API with the debug port open:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local \
  -Dspring-boot.run.jvmArguments="-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=localhost:5005"
```

In VS Code, open this folder, install the *Extension Pack for Java* (`vscjava.vscode-java-pack`), set a
breakpoint and run **Attach to API (port 5005)**. Good first breakpoint: `BookingCreation.create`.
The `local` profile prints every SQL statement.

## Test

```bash
./mvnw test                              # unit tests, no Docker
./mvnw verify                            # everything; starts its own Postgres (Testcontainers)
./mvnw test -Dtest=BookingCreationTest   # one unit test class
./mvnw verify -Dtest=NONE -Dsurefire.failIfNoSpecifiedTests=false -Dit.test=DeadlockIT   # one integration test class
```

- **By hand, over HTTP:** Swagger UI, or open the `bruno/` folder in [Bruno](https://www.usebruno.com),
  pick the `local` environment and run the collection in order.
- **By hand, in the database:** [`manual-tests/`](manual-tests/) has SQL exercises for two terminals that
  reproduce the locks, the deadlock and the outbox (comments in Portuguese).

## API

| Method | Path | Notes |
|---|---|---|
| GET | `/hotels/{id}/availability?checkIn&checkOut` | Lowest availability across the nights, per room type |
| POST | `/bookings` | Requires `Idempotency-Key`. 201 created, 200 replay, 409 sold out, 422 key reused with another body, 503 lock failure |
| GET | `/bookings/{id}` | |
| POST | `/bookings/{id}/confirm` | `PENDING → CONFIRMED`, writes `BookingConfirmed` to the outbox |
| POST | `/bookings/{id}/cancel` | `PENDING/CONFIRMED → CANCELLED`, gives the nights back |

Errors are RFC 9457 `application/problem+json`.

## Design decisions

**Last room (inventory).** One row per room type per night. A booking takes its nights with one statement:
`UPDATE inventory SET available = available - 1 WHERE ... AND available > 0`. Postgres row locks serialize
concurrent requests; if fewer rows than nights were updated, the service throws and the transaction rolls back
the nights it took. A `CHECK (available BETWEEN 0 AND total)` is the safety net.
Test: `ConcurrencyIT` (20 virtual threads, 1 room, exactly 1 booking).

**Deadlocks.** A stay locks several rows, and a plain `UPDATE` does not guarantee the order. Two overlapping
stays could each hold a night the other needs. So `hold` and `release` first run
`SELECT ... ORDER BY stay_date FOR UPDATE`: everyone queues on the earliest night. If the database still aborts
a booking, it is retried up to 3 times, then answers 503. Test: `DeadlockIT` forces the exact interleaving and
shows that the plain `UPDATE` deadlocks and `hold` does not.

**Idempotency.** The key is a unique column on `booking`, stored with a SHA-256 of the request body.
The INSERT happens *before* taking inventory, so a concurrent request with the same key waits on the unique
index and then fails; `BookingService` catches that *outside* the rolled-back transaction and returns the winner.
That is why the transactional part lives in a separate bean (`BookingCreation`): `@Transactional` works through
a proxy, and a self-call would bypass it.

**Status changes.** `@Version` on `Booking` (optimistic lock): a stale copy cannot overwrite a concurrent
confirm/cancel → 409. Test: `ConcurrencyIT.staleCopyCannotOverwriteAConcurrentChange`.

**Events.** Transactional outbox: the event row is written in the same transaction as the status change. A
scheduled relay reads batches with `FOR UPDATE SKIP LOCKED` (safe with many instances) and marks them published.
Delivery is at-least-once; consumers deduplicate by event id.

**Java 21.** Records for DTOs and projections, sealed `DomainException` + exhaustive `switch` in the error
handler, record patterns in the controller, virtual threads (`spring.threads.virtual.enabled`).

**Schema.** Flyway owns it; Hibernate runs with `ddl-auto: validate`. `open-in-view` is off.

## Next steps (not built)

- Expire `PENDING` bookings that are never confirmed (scheduled job releasing the hold).
- Points ledger and a saga with the external supplier (reserve points → confirm with supplier → debit),
  with a `PENDING_CONFIRMATION` state and a reconciliation job for supplier timeouts.
- Resilience4j (timeout + circuit breaker) around supplier calls; cache for availability search.
