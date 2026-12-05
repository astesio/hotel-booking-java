package dev.astesio.hotelbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.astesio.hotelbooking.hotel.RoomType;
import dev.astesio.hotelbooking.hotel.RoomTypeRepository;
import dev.astesio.hotelbooking.inventory.InventoryRepository;
import dev.astesio.hotelbooking.shared.IdempotencyKeyReusedException;
import dev.astesio.hotelbooking.shared.NoAvailabilityException;
import dev.astesio.hotelbooking.shared.NotFoundException;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Unit test: no Spring, no database. Checks the decisions, not the SQL. */
@ExtendWith(MockitoExtension.class)
class BookingCreationTest {

    private static final String KEY = "key-1";

    @Mock BookingRepository bookings;
    @Mock RoomTypeRepository roomTypes;
    @Mock InventoryRepository inventory;

    private BookingCreation creation;
    private final RoomType roomType = mock(RoomType.class);
    private final LocalDate in = LocalDate.now().plusDays(5);
    private final CreateBookingRequest request = new CreateBookingRequest(7L, "Ana", in, in.plusDays(3));

    @BeforeEach
    void setUp() {
        creation = new BookingCreation(bookings, roomTypes, inventory);
    }

    @Test
    void createsPendingBookingWhenEveryNightIsHeld() {
        givenNewKeyAndRoomType();
        when(bookings.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(inventory.hold(7L, in, in.plusDays(3))).thenReturn(3);

        BookingResult result = creation.create(KEY, request);

        assertThat(result).isInstanceOf(BookingResult.Created.class);
        assertThat(result.booking().status()).isEqualTo(BookingStatus.PENDING);
        assertThat(result.booking().nights()).isEqualTo(3);
    }

    @Test
    void failsWhenOneNightIsSoldOut() {
        givenNewKeyAndRoomType();
        when(bookings.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(inventory.hold(7L, in, in.plusDays(3))).thenReturn(2); // one of the 3 nights had no room

        assertThatThrownBy(() -> creation.create(KEY, request)).isInstanceOf(NoAvailabilityException.class);
    }

    @Test
    void replaysTheOriginalBookingForTheSameKeyAndBody() {
        Booking existing = Booking.pending(KEY, request.fingerprint(), roomType, "Ana", request.stay());
        when(bookings.findByIdempotencyKey(KEY)).thenReturn(Optional.of(existing));

        BookingResult result = creation.create(KEY, request);

        assertThat(result).isInstanceOf(BookingResult.Replayed.class);
        verify(inventory, never()).hold(anyLong(), any(), any()); // no second room taken
        verify(bookings, never()).saveAndFlush(any());
    }

    @Test
    void rejectsTheSameKeyWithADifferentBody() {
        Booking existing = Booking.pending(KEY, "another-hash", roomType, "Ana", request.stay());
        when(bookings.findByIdempotencyKey(KEY)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> creation.create(KEY, request)).isInstanceOf(IdempotencyKeyReusedException.class);
    }

    @Test
    void failsForUnknownRoomType() {
        when(bookings.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());
        when(roomTypes.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> creation.create(KEY, request)).isInstanceOf(NotFoundException.class);
    }

    private void givenNewKeyAndRoomType() {
        when(bookings.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());
        when(roomTypes.findById(7L)).thenReturn(Optional.of(roomType));
        when(roomType.getId()).thenReturn(7L);
    }
}
