package dev.astesio.hotelbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.astesio.hotelbooking.IntegrationTest;
import dev.astesio.hotelbooking.shared.NoAvailabilityException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

class ConcurrencyIT extends IntegrationTest {

  private static final int REQUESTS = 20;

  @Autowired BookingService service;
  @Autowired BookingRepository bookings;
  @Autowired PlatformTransactionManager txManager;

  private final LocalDate in = LocalDate.now().plusDays(30);

  @Test
  void twentyGuestsRaceForTheLastRoomAndExactlyOneWins() throws Exception {
    long roomType = newRoomType(1, in, 2);

    List<Outcome> outcomes = race(REQUESTS, i -> () ->
        service.create(UUID.randomUUID().toString(),
            new CreateBookingRequest(roomType, "Guest " + i, in, in.plusDays(2))));

    assertThat(outcomes).filteredOn(o -> o.result() instanceof BookingResult.Created).hasSize(1);
    assertThat(outcomes).filteredOn(o -> o.error() instanceof NoAvailabilityException).hasSize(REQUESTS - 1);
    assertThat(available(roomType, in)).isZero();
    assertThat(available(roomType, in.plusDays(1))).isZero();
    assertThat(bookingCount(roomType)).isEqualTo(1);
  }

  @Test
  void sameKeySentTwentyTimesAtOnceCreatesOneBooking() throws Exception {
    long roomType = newRoomType(5, in, 1);
    String key = UUID.randomUUID().toString();
    var request = new CreateBookingRequest(roomType, "Ana", in, in.plusDays(1));

    List<Outcome> outcomes = race(REQUESTS, i -> () -> service.create(key, request));

    assertThat(outcomes).allSatisfy(o -> assertThat(o.error()).isNull());
    assertThat(outcomes).filteredOn(o -> o.result() instanceof BookingResult.Created).hasSize(1);
    assertThat(outcomes).extracting(o -> o.result().booking().id()).containsOnly(
        outcomes.getFirst().result().booking().id());
    assertThat(available(roomType, in)).isEqualTo(4);
    assertThat(bookingCount(roomType)).isEqualTo(1);
  }

  @Test
  void overlappingStaysNeverFailWithALockErrorOrOversell() throws Exception {
    long roomType = newRoomType(3, in, 7);

    // Stays of 1 to 4 nights starting on 4 different days, all fighting for the same week.
    List<Outcome> outcomes = race(60, i -> () -> {
      LocalDate checkIn = in.plusDays(i % 4);
      return service.create(UUID.randomUUID().toString(),
          new CreateBookingRequest(roomType, "Guest " + i, checkIn, checkIn.plusDays(1 + i / 4 % 4)));
    });

    assertThat(outcomes).allMatch(o -> o.error() == null || o.error() instanceof NoAvailabilityException);
    assertThat(outcomes).filteredOn(o -> o.result() instanceof BookingResult.Created).isNotEmpty();
    for (int day = 0; day < 7; day++) {
      LocalDate night = in.plusDays(day);
      int booked = jdbc.queryForObject(
          "select count(*) from booking where room_type_id = ? and check_in <= ? and check_out > ?",
          Integer.class, roomType, night, night);
      assertThat(available(roomType, night)).as("rooms left on %s", night).isEqualTo(3 - booked);
    }
  }

  @Test
  void staleCopyCannotOverwriteAConcurrentChange() {
    long roomType = newRoomType(1, in, 1);
    long id = service.create(UUID.randomUUID().toString(),
        new CreateBookingRequest(roomType, "Ana", in, in.plusDays(1))).booking().id();

    var outer = new TransactionTemplate(txManager);
    var inner = new TransactionTemplate(txManager);
    inner.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

    assertThatThrownBy(() -> outer.executeWithoutResult(tx -> {
      Booking stale = bookings.findById(id).orElseThrow();      // reads version 0
      inner.executeWithoutResult(other -> service.cancel(id));  // someone else cancels: version 1
      stale.confirm();                                          // still PENDING in our copy
      bookings.flush();                                         // UPDATE ... WHERE version = 0 -> 0 rows
    })).isInstanceOf(ObjectOptimisticLockingFailureException.class);

    assertThat(service.get(id).status()).isEqualTo(BookingStatus.CANCELLED);
  }

  /** Starts every task at the same instant (latch) on virtual threads and collects the outcomes. */
  private static List<Outcome> race(int n, java.util.function.IntFunction<Callable<BookingResult>> task)
      throws InterruptedException {
    var start = new CountDownLatch(1);
    List<Future<BookingResult>> futures = new ArrayList<>();
    try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int i = 0; i < n; i++) {
        Callable<BookingResult> call = task.apply(i);
        futures.add(pool.submit(() -> {
          start.await();
          return call.call();
        }));
      }
      start.countDown();
    } // close() waits for every task
    List<Outcome> outcomes = new ArrayList<>();
    for (Future<BookingResult> f : futures) {
      try {
        outcomes.add(new Outcome(f.get(), null));
      } catch (ExecutionException e) {
        outcomes.add(new Outcome(null, e.getCause()));
      }
    }
    return outcomes;
  }

  private record Outcome(BookingResult result, Throwable error) {
  }
}
