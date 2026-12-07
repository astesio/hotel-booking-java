package dev.astesio.hotelbooking.inventory;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

  /**
   * Takes one room on every night in [checkIn, checkOut). Returns how many nights were taken: the
   * caller compares it with the length of the stay and throws if a night was sold out, so the
   * rollback gives back the others. Must run inside a transaction.
   *
   * <p>Two steps: lock the nights in date order, then decrement. The decrement alone is enough to
   * prevent overselling, but it locks its rows in whatever order the query plan visits them. Two
   * overlapping stays could then each hold a night the other needs: a deadlock.
   */
  default int hold(Long roomTypeId, LocalDate checkIn, LocalDate checkOut) {
    lockNights(roomTypeId, checkIn, checkOut);
    return decrement(roomTypeId, checkIn, checkOut);
  }

  /** Gives the nights back (cancellation). Same lock order as {@link #hold}. */
  default int release(Long roomTypeId, LocalDate checkIn, LocalDate checkOut) {
    lockNights(roomTypeId, checkIn, checkOut);
    return increment(roomTypeId, checkIn, checkOut);
  }

  /** Everyone asks for the earliest night first, so transactions queue up instead of deadlocking. */
  @Query(value = """
      select id from inventory
       where room_type_id = :roomTypeId
         and stay_date >= :checkIn
         and stay_date < :checkOut
       order by stay_date
         for update
      """, nativeQuery = true)
  List<Long> lockNights(@Param("roomTypeId") Long roomTypeId,
                        @Param("checkIn") LocalDate checkIn,
                        @Param("checkOut") LocalDate checkOut);

  /**
   * Use {@link #hold} instead. A bulk JPQL update skips the persistence context and @Version, so it
   * must not be mixed with Inventory entities already loaded in the same transaction.
   */
  @Modifying
  @Query("""
      update Inventory i
         set i.available = i.available - 1
       where i.roomType.id = :roomTypeId
         and i.stayDate >= :checkIn
         and i.stayDate < :checkOut
         and i.available > 0
      """)
  int decrement(@Param("roomTypeId") Long roomTypeId,
                @Param("checkIn") LocalDate checkIn,
                @Param("checkOut") LocalDate checkOut);

  /** Use {@link #release} instead. */
  @Modifying
  @Query("""
      update Inventory i
         set i.available = i.available + 1
       where i.roomType.id = :roomTypeId
         and i.stayDate >= :checkIn
         and i.stayDate < :checkOut
         and i.available < i.total
      """)
  int increment(@Param("roomTypeId") Long roomTypeId,
                @Param("checkIn") LocalDate checkIn,
                @Param("checkOut") LocalDate checkOut);

  @Query("""
      select new dev.astesio.hotelbooking.inventory.RoomAvailability(
                 rt.id, rt.name, rt.capacity, min(i.available), count(i))
        from Inventory i
        join i.roomType rt
       where rt.hotel.id = :hotelId
         and i.stayDate >= :checkIn
         and i.stayDate < :checkOut
       group by rt.id, rt.name, rt.capacity
       order by rt.id
      """)
  List<RoomAvailability> availability(@Param("hotelId") Long hotelId,
                                      @Param("checkIn") LocalDate checkIn,
                                      @Param("checkOut") LocalDate checkOut);
}
