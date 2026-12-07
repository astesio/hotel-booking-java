package dev.astesio.hotelbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.CannotAcquireLockException;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

  private static final String KEY = "key-1";

  @Mock BookingCreation creation;

  private final LocalDate in = LocalDate.now().plusDays(5);
  private final CreateBookingRequest request = new CreateBookingRequest(7L, "Ana", in, in.plusDays(1));

  @Test
  void retriesAfterADeadlock() {
    var created = new BookingResult.Created(null);
    when(creation.create(KEY, request)).thenThrow(new CannotAcquireLockException("deadlock")).thenReturn(created);

    assertThat(service().create(KEY, request)).isSameAs(created);
  }

  @Test
  void givesUpAfterThreeAttempts() {
    when(creation.create(KEY, request)).thenThrow(new CannotAcquireLockException("deadlock"));

    assertThatThrownBy(() -> service().create(KEY, request)).isInstanceOf(CannotAcquireLockException.class);
    verify(creation, times(3)).create(KEY, request);
  }

  private BookingService service() {
    return new BookingService(creation, null, null, null, null);
  }
}
