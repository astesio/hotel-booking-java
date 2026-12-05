package dev.astesio.hotelbooking.booking;

import dev.astesio.hotelbooking.shared.Stay;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

/** Request DTO as a record: immutable, equals/hashCode/toString for free, validated with @Valid. */
public record CreateBookingRequest(
        @NotNull @Positive Long roomTypeId,
        @NotBlank @Size(max = 120) String guestName,
        @NotNull @FutureOrPresent LocalDate checkIn,
        @NotNull LocalDate checkOut) {

    // Bean Validation treats "isXxx()" as a property, so this runs together with the field rules.
    @AssertTrue(message = "checkOut must be after checkIn, with at most " + Stay.MAX_NIGHTS + " nights")
    boolean isStayValid() {
        if (checkIn == null || checkOut == null) {
            return true; // @NotNull already reports it
        }
        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        return nights >= 1 && nights <= Stay.MAX_NIGHTS;
    }

    Stay stay() {
        return new Stay(checkIn, checkOut);
    }

    /** Same key + different body = client bug. The hash lets us detect it. */
    String fingerprint() {
        String canonical = String.join("|", roomTypeId.toString(), guestName.strip(), checkIn.toString(), checkOut.toString());
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in the JDK", e);
        }
    }
}
