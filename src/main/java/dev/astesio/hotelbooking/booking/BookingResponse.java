package dev.astesio.hotelbooking.booking;

import java.time.Instant;
import java.time.LocalDate;

public record BookingResponse(
        Long id,
        Long roomTypeId,
        String guestName,
        LocalDate checkIn,
        LocalDate checkOut,
        int nights,
        BookingStatus status,
        Instant createdAt) {

    static BookingResponse from(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                // Reading the id of a lazy proxy does not hit the database.
                booking.getRoomType().getId(),
                booking.getGuestName(),
                booking.getCheckIn(),
                booking.getCheckOut(),
                booking.getStay().nights(),
                booking.getStatus(),
                booking.getCreatedAt());
    }
}
