# Hotel booking API (Java 21 + Spring Boot 3.5)

A small booking service focused on the parts that break in production: duplicate requests,
two guests racing for the last room, and publishing events without losing them.

## Run

Requirements: JDK 21 and Docker (tests and local run use a throwaway Postgres via Testcontainers).

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21
./mvnw verify                                   # 19 unit + 16 integration tests
./mvnw spring-boot:test-run -Dspring-boot.run.arguments=--server.port=8089
```

```bash
IN=$(date -v+7d +%F); OUT=$(date -v+9d +%F)
curl "localhost:8089/hotels/1/availability?checkIn=$IN&checkOut=$OUT"
curl -i -X POST localhost:8089/bookings -H 'Content-Type: application/json' -H 'Idempotency-Key: abc-1' \
  -d "{\"roomTypeId\":2,\"guestName\":\"Ana\",\"checkIn\":\"$IN\",\"checkOut\":\"$OUT\"}"
curl -X POST localhost:8089/bookings/1/confirm
```

## API

| Method | Path | Notes |
|---|---|---|
| GET | `/hotels/{id}/availability?checkIn&checkOut` | Lowest availability across the nights, per room type |
| POST | `/bookings` | Requires `Idempotency-Key`. 201 created, 200 replay, 409 sold out, 422 key reused with another body |
| GET | `/bookings/{id}` | |
| POST | `/bookings/{id}/confirm` | `PENDING → CONFIRMED`, writes `BookingConfirmed` to the outbox |
| POST | `/bookings/{id}/cancel` | `PENDING/CONFIRMED → CANCELLED`, gives the nights back |

Errors are RFC 9457 `application/problem+json`.

## Design decisions

**Last room (inventory).** One row per room type per night. A booking takes its nights with one statement:
`UPDATE inventory SET available = available - 1 WHERE ... AND available > 0`. Postgres row locks serialize
concurrent requests; if fewer rows than nights were updated, the service throws and the transaction rolls back
the nights it took. A `CHECK (available BETWEEN 0 AND total)` is the safety net.
Test: `ConcurrencyIT` — 20 virtual threads, 1 room, exactly 1 booking.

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
