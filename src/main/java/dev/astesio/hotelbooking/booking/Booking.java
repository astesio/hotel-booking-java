package dev.astesio.hotelbooking.booking;

import dev.astesio.hotelbooking.hotel.RoomType;
import dev.astesio.hotelbooking.shared.InvalidStatusTransitionException;
import dev.astesio.hotelbooking.shared.Stay;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A JPA entity is a mutable class, not a record: Hibernate needs a no-arg constructor,
 * settable fields and the ability to subclass it for lazy proxies.
 */
@Entity
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String idempotencyKey;

    private String requestHash;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_type_id")
    private RoomType roomType;

    private String guestName;

    private LocalDate checkIn;

    private LocalDate checkOut;

    @Enumerated(EnumType.STRING)
    private BookingStatus status;

    /**
     * Optimistic lock. Every UPDATE runs "... where id = ? and version = ?". If another transaction
     * changed the row first, 0 rows match and Hibernate throws OptimisticLockException.
     */
    @Version
    private Long version;

    private Instant createdAt;

    private Instant updatedAt;

    protected Booking() {
        // required by JPA
    }

    static Booking pending(String idempotencyKey, String requestHash, RoomType roomType, String guestName, Stay stay) {
        Booking booking = new Booking();
        booking.idempotencyKey = idempotencyKey;
        booking.requestHash = requestHash;
        booking.roomType = roomType;
        booking.guestName = guestName;
        booking.checkIn = stay.checkIn();
        booking.checkOut = stay.checkOut();
        booking.status = BookingStatus.PENDING;
        return booking;
    }

    void confirm() {
        moveTo(BookingStatus.CONFIRMED);
    }

    void cancel() {
        moveTo(BookingStatus.CANCELLED);
    }

    private void moveTo(BookingStatus next) {
        if (!status.canMoveTo(next)) {
            throw new InvalidStatusTransitionException(
                    "booking %d is %s and cannot become %s".formatted(id, status, next));
        }
        status = next;
    }

    boolean matchesRequest(String hash) {
        return requestHash.equals(hash);
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public RoomType getRoomType() {
        return roomType;
    }

    public String getGuestName() {
        return guestName;
    }

    public LocalDate getCheckIn() {
        return checkIn;
    }

    public LocalDate getCheckOut() {
        return checkOut;
    }

    public Stay getStay() {
        return new Stay(checkIn, checkOut);
    }

    public BookingStatus getStatus() {
        return status;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
