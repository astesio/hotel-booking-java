package dev.astesio.hotelbooking.inventory;

import dev.astesio.hotelbooking.hotel.HotelRepository;
import dev.astesio.hotelbooking.shared.NotFoundException;
import dev.astesio.hotelbooking.shared.Stay;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AvailabilityService {

    private final HotelRepository hotels;
    private final InventoryRepository inventory;

    AvailabilityService(HotelRepository hotels, InventoryRepository inventory) {
        this.hotels = hotels;
        this.inventory = inventory;
    }

    /**
     * Read-only and not locked: what the customer sees can change before they book. The booking
     * itself re-checks availability atomically. In production this is the call you cache (short TTL).
     */
    @Transactional(readOnly = true)
    public AvailabilityResponse find(Long hotelId, LocalDate checkIn, LocalDate checkOut) {
        Stay stay = new Stay(checkIn, checkOut);
        if (!hotels.existsById(hotelId)) {
            throw new NotFoundException("hotel %d not found".formatted(hotelId));
        }
        List<AvailabilityResponse.RoomOption> rooms = inventory.availability(hotelId, checkIn, checkOut).stream()
                .map(row -> new AvailabilityResponse.RoomOption(
                        row.roomTypeId(),
                        row.name(),
                        row.capacity(),
                        // A night without an inventory row is not for sale.
                        row.nightsWithInventory() == stay.nights() ? row.available() : 0))
                .toList();
        return new AvailabilityResponse(hotelId, checkIn, checkOut, stay.nights(), rooms);
    }
}
