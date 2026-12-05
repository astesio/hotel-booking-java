package dev.astesio.hotelbooking.inventory;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    /**
     * Takes one room on every night in [checkIn, checkOut) in a single atomic statement.
     *
     * <p>Postgres locks each row it updates, so two requests for the last room are serialized:
     * the second one re-reads "available > 0" after the first commits and matches no row.
     * The caller compares the returned count with the number of nights; if a night was sold out,
     * it throws and the transaction rolls back the nights that were taken.
     *
     * <p>A bulk JPQL update skips the persistence context and @Version, so it must not be mixed
     * with Inventory entities already loaded in the same transaction.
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
    int hold(@Param("roomTypeId") Long roomTypeId,
             @Param("checkIn") LocalDate checkIn,
             @Param("checkOut") LocalDate checkOut);

    /** Gives the nights back (cancellation). */
    @Modifying
    @Query("""
            update Inventory i
               set i.available = i.available + 1
             where i.roomType.id = :roomTypeId
               and i.stayDate >= :checkIn
               and i.stayDate < :checkOut
               and i.available < i.total
            """)
    int release(@Param("roomTypeId") Long roomTypeId,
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
