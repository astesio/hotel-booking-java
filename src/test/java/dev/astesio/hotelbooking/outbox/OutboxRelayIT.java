package dev.astesio.hotelbooking.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import dev.astesio.hotelbooking.IntegrationTest;
import dev.astesio.hotelbooking.booking.BookingService;
import dev.astesio.hotelbooking.booking.CreateBookingRequest;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class OutboxRelayIT extends IntegrationTest {

    @Autowired BookingService bookings;
    @Autowired OutboxRelay relay;
    @Autowired OutboxRepository outbox;

    @Test
    void relayMarksEventsAsPublished() {
        LocalDate in = LocalDate.now().plusDays(40);
        long roomType = newRoomType(1, in, 1);
        long id = bookings.create(UUID.randomUUID().toString(),
                new CreateBookingRequest(roomType, "Ana", in, in.plusDays(1))).booking().id();
        bookings.confirm(id);
        bookings.cancel(id);

        relay.publishPending(); // the scheduled run may get there first; SKIP LOCKED makes both safe

        assertThat(outbox.findByAggregateIdOrderById(String.valueOf(id)))
                .extracting(OutboxEvent::getEventType)
                .containsExactly("BookingConfirmed", "BookingCancelled");
        assertThat(outbox.findByAggregateIdOrderById(String.valueOf(id)))
                .allSatisfy(e -> assertThat(e.getPublishedAt()).isNotNull());
    }
}
