package dev.astesio.hotelbooking.booking;

public enum BookingStatus {
    PENDING,
    CONFIRMED,
    CANCELLED;

    /** PENDING -> CONFIRMED | CANCELLED, CONFIRMED -> CANCELLED. CANCELLED is final. */
    boolean canMoveTo(BookingStatus next) {
        return switch (this) {
            case PENDING -> next == CONFIRMED || next == CANCELLED;
            case CONFIRMED -> next == CANCELLED;
            case CANCELLED -> false;
        };
    }
}
