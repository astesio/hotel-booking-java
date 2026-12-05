package dev.astesio.hotelbooking.booking;

/** Created -> 201. Replayed (same Idempotency-Key, same body) -> 200 with the original booking. */
public sealed interface BookingResult {

    BookingResponse booking();

    record Created(BookingResponse booking) implements BookingResult {
    }

    record Replayed(BookingResponse booking) implements BookingResult {
    }
}
