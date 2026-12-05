package dev.astesio.hotelbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BookingStatusTest {

    @ParameterizedTest(name = "{0} -> {1} allowed: {2}")
    @CsvSource({
            "PENDING,   CONFIRMED, true",
            "PENDING,   CANCELLED, true",
            "PENDING,   PENDING,   false",
            "CONFIRMED, CANCELLED, true",
            "CONFIRMED, CONFIRMED, false",
            "CONFIRMED, PENDING,   false",
            "CANCELLED, CONFIRMED, false",
            "CANCELLED, PENDING,   false",
            "CANCELLED, CANCELLED, false",
    })
    void transitions(BookingStatus from, BookingStatus to, boolean allowed) {
        assertThat(from.canMoveTo(to)).isEqualTo(allowed);
    }
}
