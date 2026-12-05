package dev.astesio.hotelbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CreateBookingRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
    private final LocalDate in = LocalDate.now().plusDays(10);

    @Test
    void validRequestHasNoViolations() {
        assertThat(validator.validate(new CreateBookingRequest(1L, "Ana", in, in.plusDays(2)))).isEmpty();
    }

    @Test
    void checkOutBeforeCheckInIsRejected() {
        Set<ConstraintViolation<CreateBookingRequest>> violations =
                validator.validate(new CreateBookingRequest(1L, "Ana", in, in.minusDays(1)));
        assertThat(violations).extracting(v -> v.getPropertyPath().toString()).containsExactly("stayValid");
    }

    @Test
    void stayLongerThanThirtyNightsIsRejected() {
        assertThat(validator.validate(new CreateBookingRequest(1L, "Ana", in, in.plusDays(31)))).hasSize(1);
    }

    @Test
    void pastCheckInAndBlankGuestAreRejected() {
        var past = LocalDate.now().minusDays(1);
        assertThat(validator.validate(new CreateBookingRequest(1L, " ", past, past.plusDays(1))))
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("guestName", "checkIn");
    }

    @Test
    void fingerprintIgnoresSurroundingSpacesAndChangesWithTheStay() {
        var request = new CreateBookingRequest(1L, "Ana", in, in.plusDays(2));
        assertThat(new CreateBookingRequest(1L, " Ana ", in, in.plusDays(2)).fingerprint())
                .isEqualTo(request.fingerprint());
        assertThat(new CreateBookingRequest(1L, "Ana", in, in.plusDays(3)).fingerprint())
                .isNotEqualTo(request.fingerprint());
    }
}
