package dev.astesio.hotelbooking.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.astesio.hotelbooking.IntegrationTest;
import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Forces the interleaving that deadlocks, instead of hoping that threads hit it by luck:
 *
 * <pre>
 * us:    lock night 1
 * stay:  take nights 1 and 2   -> blocks on night 1 (does it already hold night 2?)
 * us:    lock night 2          -> deadlock if it does, fine if it does not
 * </pre>
 *
 * <p>Night 2 is inserted before night 1 and index scans are off for the stay's transaction, so a
 * plain UPDATE visits (and locks) night 2 first.
 */
class DeadlockIT extends IntegrationTest {

  @Autowired InventoryRepository inventory;
  @Autowired PlatformTransactionManager txManager;

  private final LocalDate night1 = LocalDate.now().plusDays(50);
  private final LocalDate night2 = night1.plusDays(1);
  private final LocalDate checkOut = night1.plusDays(2);
  private long roomType;

  /**
   * An empty table makes the row order on disk predictable: in a used one, each pooled connection may
   * write to a different page. No other test needs the seeded inventory.
   */
  @BeforeEach
  void nightsStoredInReverseOrder() {
    roomType = newRoomType(5, night2, 1);
    jdbc.execute("truncate inventory");
    jdbc.update("insert into inventory (room_type_id, stay_date, total, available) values (?, ?, 5, 5), (?, ?, 5, 5)",
        roomType, night2, roomType, night1);
  }

  @Test
  void plainUpdateDeadlocks() {
    assertThatThrownBy(() -> crossLocksWith(() -> inventory.decrement(roomType, night1, checkOut)))
        .satisfiesAnyOf(
            // Postgres picks the victim: us, or the stay running in the other thread.
            e -> assertThat(e).isInstanceOf(PessimisticLockingFailureException.class),
            e -> assertThat(e).hasCauseInstanceOf(PessimisticLockingFailureException.class));
  }

  @Test
  void holdLocksInDateOrderAndDoesNotDeadlock() {
    assertThatCode(() -> crossLocksWith(() -> inventory.hold(roomType, night1, checkOut)))
        .doesNotThrowAnyException();

    assertThat(available(roomType, night1)).isEqualTo(4);
    assertThat(available(roomType, night2)).isEqualTo(4);
  }

  @Test
  void releaseLocksInDateOrderAndDoesNotDeadlock() {
    jdbc.update("update inventory set total = 6 where room_type_id = ?", roomType); // room to give back

    assertThatCode(() -> crossLocksWith(() -> inventory.release(roomType, night1, checkOut)))
        .doesNotThrowAnyException();

    assertThat(available(roomType, night1)).isEqualTo(6);
    assertThat(available(roomType, night2)).isEqualTo(6);
  }

  private void crossLocksWith(Runnable stay) throws Exception {
    CompletableFuture<Void> other = new TransactionTemplate(txManager).execute(tx -> {
      lock(night1);
      int ourPid = jdbc.queryForObject("select pg_backend_pid()", Integer.class);

      CompletableFuture<Void> running = CompletableFuture.runAsync(() ->
          new TransactionTemplate(txManager).executeWithoutResult(otherTx -> {
            jdbc.execute("set local enable_indexscan = off");
            stay.run();
          }));
      waitUntilSomeoneIsBlockedBy(ourPid);

      lock(night2);
      return running;
    });
    other.get(10, TimeUnit.SECONDS);
  }

  private void lock(LocalDate night) {
    jdbc.queryForList("select id from inventory where room_type_id = ? and stay_date = ? for update",
        roomType, night);
  }

  private void waitUntilSomeoneIsBlockedBy(int pid) {
    long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
    while (jdbc.queryForObject("select count(*) from pg_locks where not granted and ? = any(pg_blocking_pids(pid))",
        Integer.class, pid) == 0) {
      if (System.nanoTime() > deadline) {
        throw new IllegalStateException("the other transaction never blocked");
      }
      Thread.onSpinWait();
    }
  }
}
