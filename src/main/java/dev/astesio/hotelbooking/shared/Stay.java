package dev.astesio.hotelbooking.shared;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** A stay is the nights in [checkIn, checkOut): check-out day is not a night. */
public record Stay(LocalDate checkIn, LocalDate checkOut) {

    public static final int MAX_NIGHTS = 30;

    // Compact constructor: validation runs on every "new Stay(...)", so an invalid Stay cannot exist.
    public Stay {
        if (checkIn == null || checkOut == null) {
            throw new InvalidStayException("checkIn and checkOut are required");
        }
        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        if (nights < 1 || nights > MAX_NIGHTS) {
            throw new InvalidStayException("a stay must have between 1 and %d nights".formatted(MAX_NIGHTS));
        }
    }

    public int nights() {
        return (int) ChronoUnit.DAYS.between(checkIn, checkOut);
    }
}
