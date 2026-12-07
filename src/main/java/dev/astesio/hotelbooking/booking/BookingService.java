package dev.astesio.hotelbooking.booking;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.astesio.hotelbooking.inventory.InventoryRepository;
import dev.astesio.hotelbooking.outbox.OutboxEvent;
import dev.astesio.hotelbooking.outbox.OutboxRepository;
import dev.astesio.hotelbooking.shared.NotFoundException;
import java.time.Instant;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {

  private static final Logger log = LoggerFactory.getLogger(BookingService.class);
  private static final int MAX_ATTEMPTS = 3;

  private final BookingCreation creation;
  private final BookingRepository bookings;
  private final InventoryRepository inventory;
  private final OutboxRepository outbox;
  private final ObjectMapper json;

  BookingService(BookingCreation creation, BookingRepository bookings, InventoryRepository inventory,
                 OutboxRepository outbox, ObjectMapper json) {
    this.creation = creation;
    this.bookings = bookings;
    this.inventory = inventory;
    this.outbox = outbox;
    this.json = json;
  }

  /**
   * Deliberately not @Transactional: see {@link BookingCreation}.
   *
   * <p>Ordered locks make a deadlock here unlikely, but the database may still abort a transaction.
   * It was rolled back as a whole, so running it again is safe.
   */
  public BookingResult create(String idempotencyKey, CreateBookingRequest request) {
    for (int attempt = 1; ; attempt++) {
      try {
        return createOrReplay(idempotencyKey, request);
      } catch (PessimisticLockingFailureException e) {
        if (attempt == MAX_ATTEMPTS) {
          throw e; // the exception handler answers 503
        }
        log.warn("lock failure creating booking, attempt {} of {}", attempt, MAX_ATTEMPTS);
      }
    }
  }

  private BookingResult createOrReplay(String idempotencyKey, CreateBookingRequest request) {
    try {
      return creation.create(idempotencyKey, request);
    } catch (DataIntegrityViolationException e) {
      // A concurrent request with the same key won the unique constraint and committed.
      // Our transaction is already rolled back, so read the winner in a new one.
      return creation.replay(idempotencyKey, request.fingerprint()).orElseThrow(() -> e);
    }
  }

  @Transactional(readOnly = true)
  public BookingResponse get(Long id) {
    return BookingResponse.from(find(id));
  }

  @Transactional
  public BookingResponse confirm(Long id) {
    Booking booking = find(id);
    booking.confirm();
    // Same transaction as the status change: either both are saved or neither is.
    outbox.save(OutboxEvent.of("Booking", id.toString(), "BookingConfirmed",
        toJson(BookingEvent.of(booking))));
    return BookingResponse.from(booking);
  }

  @Transactional
  public BookingResponse cancel(Long id) {
    Booking booking = find(id);
    booking.cancel();
    inventory.release(booking.getRoomType().getId(), booking.getCheckIn(), booking.getCheckOut());
    outbox.save(OutboxEvent.of("Booking", id.toString(), "BookingCancelled",
        toJson(BookingEvent.of(booking))));
    return BookingResponse.from(booking);
  }

  private Booking find(Long id) {
    return bookings.findById(id)
        .orElseThrow(() -> new NotFoundException("booking %d not found".formatted(id)));
  }

  private String toJson(Object event) {
    try {
      return json.writeValueAsString(event);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("could not serialize event", e);
    }
  }

  record BookingEvent(Long bookingId, Long roomTypeId, String guestName, LocalDate checkIn, LocalDate checkOut,
                      BookingStatus status, Instant occurredAt) {

    static BookingEvent of(Booking booking) {
      return new BookingEvent(booking.getId(), booking.getRoomType().getId(), booking.getGuestName(),
          booking.getCheckIn(), booking.getCheckOut(), booking.getStatus(), Instant.now());
    }
  }
}
