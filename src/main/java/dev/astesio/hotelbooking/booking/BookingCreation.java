package dev.astesio.hotelbooking.booking;

import dev.astesio.hotelbooking.hotel.RoomType;
import dev.astesio.hotelbooking.hotel.RoomTypeRepository;
import dev.astesio.hotelbooking.inventory.InventoryRepository;
import dev.astesio.hotelbooking.shared.IdempotencyKeyReusedException;
import dev.astesio.hotelbooking.shared.NoAvailabilityException;
import dev.astesio.hotelbooking.shared.NotFoundException;
import dev.astesio.hotelbooking.shared.Stay;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The transactional part of creating a booking. It is a separate bean on purpose: @Transactional
 * works through a Spring proxy, and BookingService.create() must catch the unique-key error
 * <em>after</em> this transaction has rolled back. A call to this.create() inside BookingService
 * would skip the proxy and run without a transaction.
 */
@Component
class BookingCreation {

    private final BookingRepository bookings;
    private final RoomTypeRepository roomTypes;
    private final InventoryRepository inventory;

    // Constructor injection: dependencies are final and the class is testable with plain "new".
    BookingCreation(BookingRepository bookings, RoomTypeRepository roomTypes, InventoryRepository inventory) {
        this.bookings = bookings;
        this.roomTypes = roomTypes;
        this.inventory = inventory;
    }

    @Transactional
    public BookingResult create(String idempotencyKey, CreateBookingRequest request) {
        String hash = request.fingerprint();

        Optional<BookingResult> replay = replay(idempotencyKey, hash);
        if (replay.isPresent()) {
            return replay.get();
        }

        RoomType roomType = roomTypes.findById(request.roomTypeId())
                .orElseThrow(() -> new NotFoundException("room type %d not found".formatted(request.roomTypeId())));
        Stay stay = request.stay();

        // 1) Claim the idempotency key first. saveAndFlush sends the INSERT now: if a concurrent request
        //    with the same key is in flight, Postgres makes this INSERT wait for it, then fails with a
        //    unique violation (it committed) or goes on (it rolled back).
        Booking booking = bookings.saveAndFlush(
                Booking.pending(idempotencyKey, hash, roomType, request.guestName().strip(), stay));

        // 2) Take one room on each night, atomically. Fewer rows than nights = some night is sold out.
        int nightsHeld = inventory.hold(roomType.getId(), stay.checkIn(), stay.checkOut());
        if (nightsHeld != stay.nights()) {
            // Unchecked exception -> rollback: the INSERT above and any night already taken are undone.
            throw new NoAvailabilityException("room type %d is not available for every night from %s to %s"
                    .formatted(roomType.getId(), stay.checkIn(), stay.checkOut()));
        }

        return new BookingResult.Created(BookingResponse.from(booking));
    }

    @Transactional(readOnly = true)
    public Optional<BookingResult> replay(String idempotencyKey, String requestHash) {
        return bookings.findByIdempotencyKey(idempotencyKey).map(existing -> {
            if (!existing.matchesRequest(requestHash)) {
                throw new IdempotencyKeyReusedException(
                        "Idempotency-Key '%s' was used for a different booking request".formatted(idempotencyKey));
            }
            return new BookingResult.Replayed(BookingResponse.from(existing));
        });
    }
}
