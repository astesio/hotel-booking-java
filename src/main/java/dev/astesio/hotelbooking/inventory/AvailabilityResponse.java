package dev.astesio.hotelbooking.inventory;

import java.time.LocalDate;
import java.util.List;

public record AvailabilityResponse(Long hotelId, LocalDate checkIn, LocalDate checkOut, int nights,
                                   List<RoomOption> rooms) {

    public record RoomOption(Long roomTypeId, String name, int capacity, int available) {
    }
}
